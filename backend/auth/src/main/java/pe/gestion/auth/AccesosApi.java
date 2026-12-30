package pe.gestion.auth;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import pe.gestion.auth.control.EnlaceContrasena;
import pe.gestion.auth.control.EnlaceContrasenaRepositorio;
import pe.gestion.auth.control.Usuario;
import pe.gestion.auth.control.UsuarioRepositorio;
import pe.gestion.auth.seguridad.PropiedadesSeguridad;
import pe.gestion.auth.servicio.EmisorTokens;
import pe.gestion.auth.servicio.GeneradorClave;
import pe.gestion.auth.servicio.SesionesPersona;
import pe.gestion.compartido.api.CorreoPlataforma;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.TransaccionControl;
import pe.gestion.compartido.seguridad.UsuarioActual;

/**
 * Primer acceso de las cuentas que crea el equipo de la plataforma: un enlace por correo o una clave temporal en
 * pantalla. Ninguno abre una sesión: solo sirven para que la persona cree su propia contraseña.
 * <p>
 * Emitir va dentro de la transacción de control y {@link #entregar} después de confirmarla.
 */
@Service
public class AccesosApi {

    private static final Logger log = LoggerFactory.getLogger(AccesosApi.class);
    static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm 'UTC'");

    public static final String PENDIENTE = "PENDIENTE";
    public static final String VENCIDO = "VENCIDO";
    public static final String CREADO = "CREADO";

    /** Cómo recibe la persona su primer acceso. */
    public enum Entrega {
        CORREO, PANTALLA;

        /** Ver la clave tiene que ser una decisión: si no se dice nada, va por correo. */
        public static Entrega oPorDefecto(Entrega e) {
            return e == null ? CORREO : e;
        }
    }

    /** Acceso recién emitido. {@code secreto} es la clave temporal o el token del enlace: solo existe aquí. */
    public record Emitido(UUID usuarioId, String correo, String nombre, Entrega entrega, OffsetDateTime vence,
                          String secreto) {
        @Override
        public String toString() {
            return "Emitido[usuarioId=" + usuarioId + ", entrega=" + entrega + ", vence=" + vence + "]";
        }
    }

    /** Lo que ve quien entrega el acceso: la clave solo con PANTALLA y si el correo salió solo con CORREO. */
    public record Entregado(Entrega entrega, OffsetDateTime vence, String claveTemporal, Boolean correoEnviado) {
        @Override
        public String toString() {
            return "Entregado[entrega=" + entrega + ", vence=" + vence + ", correoEnviado=" + correoEnviado + "]";
        }
    }

    /** Si la persona ya creó su contraseña (PENDIENTE, VENCIDO o CREADO). Nunca lleva la clave ni el enlace. */
    public record Estado(String estado, Entrega entrega, OffsetDateTime vence) {}

    /** Cuenta que acaba de crear su contraseña; {@code recuperada} si el enlace era de recuperación. */
    record ContrasenaCreada(UUID usuarioId, String correo, String saludo, boolean recuperada) {}

    /** Cuenta que administrará una empresa; {@code acceso} es nulo si ya existía. */
    public record Administrador(UUID usuarioId, Emitido acceso) {}

    private final UsuarioRepositorio usuarios;
    private final EnlaceContrasenaRepositorio enlaces;
    private final SesionesPersona sesiones;
    private final PasswordEncoder encoder;
    private final PropiedadesSeguridad.Contrasena propiedades;
    private final ObjectProvider<CorreoPlataforma> correo;
    private final ApplicationEventPublisher eventos;

    AccesosApi(UsuarioRepositorio usuarios, EnlaceContrasenaRepositorio enlaces, SesionesPersona sesiones,
               PasswordEncoder encoder, PropiedadesSeguridad.Contrasena propiedades,
               ObjectProvider<CorreoPlataforma> correo, ApplicationEventPublisher eventos) {
        this.eventos = eventos;
        this.usuarios = usuarios;
        this.enlaces = enlaces;
        this.sesiones = sesiones;
        this.encoder = encoder;
        this.propiedades = propiedades;
        this.correo = correo;
    }

    private static OffsetDateTime ahora() {
        return OffsetDateTime.now(ZoneOffset.UTC);
    }

    // ---------- Emitir ----------

    /** Crea una cuenta sin contraseña propia y emite su primer acceso. */
    @TransaccionControl
    public Emitido crearCuenta(String correoCuenta, String nombre, Entrega entrega) {
        return emitir(usuarios.save(Usuario.dePlataforma(correoCuenta, nombre)), entrega);
    }

    /**
     * Cuenta que administrará una empresa registrada por el equipo. Si ya existe, no recibe otro acceso; y no se usa
     * una del registro público sin verificar, porque pudo crearla otra persona con ese correo.
     */
    @TransaccionControl
    public Administrador administrador(String correoCuenta, String nombre, Entrega entrega) {
        Optional<Usuario> existente = usuarios.buscarPorCorreo(correoCuenta);
        if (existente.isEmpty()) {
            Emitido acceso = crearCuenta(correoCuenta, nombre, entrega);
            return new Administrador(acceso.usuarioId(), acceso);
        }
        Usuario u = existente.get();
        if (!u.isActivo()) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "CUENTA_INACTIVA", "La cuenta de ese correo está desactivada");
        }
        if (!u.isCorreoVerificado() && !u.isCreadaPorPlataforma()) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "CORREO_NO_VERIFICADO",
                    "La cuenta de ese correo no tiene el correo verificado: su dueño puede registrar la empresa desde "
                            + "el formulario público");
        }
        return new Administrador(u.getId(), null);
    }

    /** Emite otro acceso y anula el anterior, solo mientras la persona no haya creado su contraseña. */
    @TransaccionControl
    public Emitido renovar(UUID usuarioId, Entrega entrega) {
        Usuario u = sesiones.tomarTurno(usuarioId)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Cuenta no encontrada"));
        if (!u.accesoPendiente()) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "CLAVE_YA_CREADA",
                    "Esta persona ya creó su contraseña: no se le puede generar otro acceso");
        }
        return emitir(u, entrega);
    }

    private Emitido emitir(Usuario u, Entrega entrega) {
        if (entrega == Entrega.CORREO) {
            correoConfigurado();
        }
        OffsetDateTime vence = ahora().plus(propiedades.vigencia());
        anularEnlaces(u.getId());
        String secreto;
        if (entrega == Entrega.CORREO) {
            secreto = EmisorTokens.tokenAleatorio();
            enlaces.save(new EnlaceContrasena(u.getId(), EmisorTokens.hash(secreto), vence));
            // Nadie conoce esta clave: la cuenta solo se abre con el enlace.
            u.dejarPendiente(encoder.encode(EmisorTokens.tokenAleatorio()), vence);
        } else {
            secreto = GeneradorClave.nueva();
            u.dejarPendiente(encoder.encode(secreto), vence);
        }
        return new Emitido(u.getId(), u.getCorreo(), u.getNombre(), entrega, vence, secreto);
    }

    /** Deja sin efecto los enlaces abiertos de la cuenta, con su turno tomado o recién creada. */
    void anularEnlaces(UUID usuarioId) {
        OffsetDateTime ahora = ahora();
        enlaces.abiertos(usuarioId).forEach(e -> e.anular(ahora));
    }

    // ---------- Entregar ----------

    private CorreoPlataforma correoConfigurado() {
        return correoConfigurado("La plataforma no tiene correo saliente configurado; elija la entrega en pantalla");
    }

    CorreoPlataforma correoConfigurado(String siFalta) {
        CorreoPlataforma c = correo.getIfAvailable();
        if (c == null || !c.configurado() || propiedades.urlEnlace().isBlank()) {
            throw ErrorNegocio.regla("CORREO_NO_CONFIGURADO", siFalta);
        }
        return c;
    }

    /**
     * Entrega un acceso ya confirmado en la base: envía el enlace o devuelve la clave, una sola vez. Si el correo
     * falla, la cuenta queda igual y se puede generar otro acceso. Con {@code acceso} nulo no hay nada que entregar.
     */
    public Entregado entregar(Emitido acceso) {
        if (acceso == null) {
            return null;
        }
        log.info("Acceso para crear la contraseña de la cuenta {} emitido por {}, entrega {}", acceso.usuarioId(),
                UsuarioActual.id().orElse(null), acceso.entrega());
        if (acceso.entrega() == Entrega.PANTALLA) {
            return new Entregado(acceso.entrega(), acceso.vence(), acceso.secreto(), null);
        }
        boolean enviado = false;
        try {
            enviar(correoConfigurado(), acceso);
            enviado = true;
        } catch (RuntimeException e) {
            log.warn("No se pudo enviar el enlace para crear la contraseña a la cuenta {}", acceso.usuarioId(), e);
        }
        return new Entregado(acceso.entrega(), acceso.vence(), null, enviado);
    }

    /** Dirección de la página que recibe el token. */
    String enlace(String token) {
        String url = propiedades.urlEnlace();
        return url + (url.contains("?") ? "&" : "?") + "token=" + token;
    }

    private void enviar(CorreoPlataforma c, Emitido acceso) {
        String enlace = enlace(acceso.secreto());
        String vence = FECHA.format(acceso.vence());
        String texto = "Hola " + acceso.nombre() + ",\n\n"
                + "Ya tienes una cuenta con este correo. Para crear tu contraseña, abre este enlace antes del " + vence
                + ":\n\n" + enlace + "\n\n"
                + "Sirve una sola vez. Si no esperabas este correo, ignóralo.\n";
        String html = "<p>Hola " + HtmlUtils.htmlEscape(acceso.nombre()) + ",</p>"
                + "<p>Ya tienes una cuenta con este correo. Para crear tu contraseña, abre este enlace antes del "
                + vence + ":</p><p><a href=\"" + HtmlUtils.htmlEscape(enlace) + "\">Crear mi contraseña</a></p>"
                + "<p>Sirve una sola vez. Si no esperabas este correo, ignóralo.</p>";
        c.enviar(acceso.correo(), "Crea tu contraseña", texto, html);
    }

    // ---------- Crear la contraseña ----------

    private static ErrorNegocio enlaceNoVigente() {
        return new ErrorNegocio(HttpStatus.GONE, "ENLACE_NO_VIGENTE", "El enlace venció, ya se usó o fue anulado");
    }

    /**
     * Guarda la contraseña que elige quien abrió el enlace, anula los demás enlaces, cierra las sesiones de la cuenta y
     * deja el correo verificado. No abre una sesión.
     */
    @TransaccionControl
    ContrasenaCreada crearContrasena(String token, String clave) {
        if (token == null || token.isBlank()) {
            throw enlaceNoVigente();
        }
        String hash = EmisorTokens.hash(token.trim());
        // Cuenta y después enlace, como al emitir otro: el enlace se lee ya con el turno tomado.
        Usuario u = enlaces.usuarioDe(hash).flatMap(sesiones::tomarTurno).filter(Usuario::isActivo)
                .orElseThrow(AccesosApi::enlaceNoVigente);
        OffsetDateTime ahora = ahora();
        EnlaceContrasena enlace = enlaces.findByHashToken(hash).filter(e -> e.vigente(ahora))
                .orElseThrow(AccesosApi::enlaceNoVigente);
        CuentasApi.validarClave(clave);
        enlace.usar(ahora);
        enlaces.abiertos(u.getId()).stream().filter(e -> !e.getId().equals(enlace.getId()))
                .forEach(e -> e.anular(ahora));
        String saludo = saludo(u);
        u.establecerClaveVerificada(encoder.encode(clave));
        sesiones.cerrarTodas(u.getId());
        if (u.getRolOperador() != null) {
            // Los accesos de soporte duran horas y no dependen de la sesión.
            eventos.publishEvent(new OperadorRevocado(u.getId(), OperadorRevocado.CONTRASENA_RECUPERADA));
        }
        return new ContrasenaCreada(u.getId(), u.getCorreo(), saludo, !enlace.esDePrimerAcceso());
    }

    /**
     * Cómo empieza un correo a esa cuenta. El nombre de una cuenta del registro público sin verificar lo pudo escribir
     * cualquiera: no va en un correo de la plataforma.
     */
    static String saludo(Usuario u) {
        return u.isCorreoVerificado() || u.isCreadaPorPlataforma() ? "Hola " + u.getNombre() + "," : "Hola,";
    }

    // ---------- Consultar ----------

    @TransaccionControl(readOnly = true)
    public Optional<Estado> estado(UUID usuarioId) {
        return usuarios.findById(usuarioId).map(u -> estado(u, conEnlace(List.of(u))));
    }

    Set<UUID> conEnlace(Collection<Usuario> cuentas) {
        List<UUID> pendientes = cuentas.stream().filter(Usuario::accesoPendiente).map(Usuario::getId).toList();
        return pendientes.isEmpty() ? Set.of() : enlaces.conEnlaceAbierto(pendientes);
    }

    static Estado estado(Usuario u, Set<UUID> conEnlace) {
        if (!u.accesoPendiente()) {
            return new Estado(CREADO, null, null);
        }
        return new Estado(u.accesoVencido(ahora()) ? VENCIDO : PENDIENTE,
                conEnlace.contains(u.getId()) ? Entrega.CORREO : Entrega.PANTALLA, u.getAccesoPendienteHasta());
    }
}
