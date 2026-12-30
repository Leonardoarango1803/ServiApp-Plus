package pe.gestion.auth.servicio;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import pe.gestion.auth.CuentasApi;
import pe.gestion.auth.EmpresaDirectorio;
import pe.gestion.auth.EmpresaDirectorio.EmpresaResumen;
import pe.gestion.auth.RolesApi;
import pe.gestion.auth.control.Membresia;
import pe.gestion.auth.control.MembresiaRepositorio;
import pe.gestion.auth.control.TokenRenovacion;
import pe.gestion.auth.control.TokenRenovacionRepositorio;
import pe.gestion.auth.control.Usuario;
import pe.gestion.auth.control.UsuarioRepositorio;
import pe.gestion.auth.seguridad.PropiedadesSeguridad;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.ConfiguracionPersistencia;

/** Inicio de sesión, selección de empresa, renovación y cierre de sesión. */
@Service
public class AutenticacionServicio {

    private static final org.slf4j.Logger log = LoggerFactory.getLogger(AutenticacionServicio.class);

    public record Sesion(String tokenAcceso, String tokenRenovacion, long expiraEnSegundos, UUID empresaId,
                         Set<String> permisos, List<EmpresaResumen> empresas) {}

    private final UsuarioRepositorio usuarios;
    private final MembresiaRepositorio membresias;
    private final TokenRenovacionRepositorio tokens;
    private final EmpresaDirectorio directorio;
    private final RolesApi roles;
    private final EmisorTokens emisor;
    private final PasswordEncoder encoder;
    private final PropiedadesSeguridad.Auth propiedades;
    private final String hashFicticio;
    private final RegistroIntentos intentos;
    private final ObjectProvider<RegistroAuditoria> auditoria;
    private final TransactionTemplate txControl;
    private final SesionesPersona sesiones;

    AutenticacionServicio(UsuarioRepositorio usuarios, MembresiaRepositorio membresias, TokenRenovacionRepositorio tokens,
                          EmpresaDirectorio directorio, RolesApi roles, EmisorTokens emisor, PasswordEncoder encoder,
                          PropiedadesSeguridad.Auth propiedades, RegistroIntentos intentos,
                          ObjectProvider<RegistroAuditoria> auditoria, SesionesPersona sesiones,
                          @Qualifier(ConfiguracionPersistencia.TX_CONTROL) PlatformTransactionManager controlTx) {
        this.txControl = new TransactionTemplate(controlTx);
        this.auditoria = auditoria;
        this.sesiones = sesiones;
        this.usuarios = usuarios;
        this.membresias = membresias;
        this.tokens = tokens;
        this.directorio = directorio;
        this.roles = roles;
        this.emisor = emisor;
        this.encoder = encoder;
        this.propiedades = propiedades;
        this.hashFicticio = encoder.encode("clave-ficticia-para-tiempo-constante");
        this.intentos = intentos;
    }

    private static ErrorNegocio credencialesInvalidas() {
        return ErrorNegocio.noAutorizado("Credenciales inválidas");
    }

    @Transactional(transactionManager = ConfiguracionPersistencia.TX_CONTROL, noRollbackFor = ErrorNegocio.class)
    public Sesion iniciarSesion(String correo, String clave) {
        Usuario usuario = comprobar(correo, clave);
        intentos.registrarExito(usuario.getId());
        if (usuario.accesoPendiente()) {
            exigirAccesoVigente(usuario);
            throw ErrorNegocio.accesoDenegado("CLAVE_POR_CAMBIAR", "Cree su contraseña para poder entrar");
        }
        return emitir(usuario, null, Set.of(), 0, UUID.randomUUID());
    }

    private static void exigirAccesoVigente(Usuario usuario) {
        if (usuario.accesoVencido(OffsetDateTime.now(ZoneOffset.UTC))) {
            throw ErrorNegocio.accesoDenegado("CLAVE_TEMPORAL_VENCIDA",
                    "La clave temporal venció; pida otra a quien se la entregó");
        }
    }

    /**
     * Cambia una clave temporal vigente por la contraseña que elige la persona y la deja dentro. Con cualquier otra
     * clave, aunque sea la de la cuenta, responde lo mismo que una equivocada.
     */
    @Transactional(transactionManager = ConfiguracionPersistencia.TX_CONTROL, noRollbackFor = ErrorNegocio.class)
    public Sesion crearClaveInicial(String correo, String claveTemporal, String clave) {
        // Antes de mirar la cuenta: así una contraseña no válida no dice si la temporal es correcta.
        CuentasApi.validarClave(clave);
        if (clave.equals(claveTemporal)) {
            throw ErrorNegocio.validacion("clave", "Elija una contraseña distinta de la clave temporal");
        }
        Usuario usuario = comprobar(correo, claveTemporal);
        if (!usuario.accesoPendiente()) {
            throw credencialesInvalidas();
        }
        exigirAccesoVigente(usuario);
        usuario.establecerClave(encoder.encode(clave));
        sesiones.cerrarTodas(usuario.getId());
        return emitir(usuario, null, Set.of(), 0, UUID.randomUUID());
    }

    /** La cuenta activa de ese correo y esa clave, con su turno tomado; si no, cuenta el fallo y lanza el mismo 401. */
    private Usuario comprobar(String correo, String clave) {
        Usuario usuario = usuarios.buscarPorCorreo(correo).orElse(null);
        if (usuario == null) {
            encoder.matches(clave, hashFicticio); // mismo tiempo de respuesta exista o no el correo
            throw credencialesInvalidas();
        }
        if (intentos.bloqueada(usuario)) {
            // La misma respuesta que un correo sin cuenta: un 423 revelaría qué correos existen.
            encoder.matches(clave, hashFicticio);
            throw credencialesInvalidas();
        }
        if (!encoder.matches(clave, usuario.getHashClave())) {
            intentos.registrarFallo(usuario.getId());
            throw credencialesInvalidas();
        }
        if (!usuario.isActivo()) {
            throw credencialesInvalidas();
        }
        // La clave se compara sin el turno, porque tarda a propósito. Ya con él se mira si algo cambió mientras tanto.
        String comprobado = usuario.getHashClave();
        return sesiones.tomarTurno(usuario.getId())
                .filter(u -> comprobado.equals(u.getHashClave()) && u.isActivo() && !intentos.bloqueada(u))
                .orElseThrow(AutenticacionServicio::credencialesInvalidas);
    }

    /**
     * Los permisos se leen entre las dos transacciones de control y no dentro de una: la gestión de usuarios retiene
     * una conexión de la empresa mientras pide una de control, y hacerlo aquí al revés las dejaría esperándose. Por lo
     * mismo la auditoría se guarda con la transacción ya cerrada: tras el commit la conexión de control sigue tomada.
     * <p>
     * Exige también el token de renovación de la persona, lo gasta y sigue en la misma familia: con el de acceso solo
     * no se abre otra sesión, y cerrar esta la cierra entera.
     */
    public Sesion seleccionarEmpresa(UUID usuarioId, UUID empresaId, String tokenRenovacion) {
        // La versión se lee antes que los permisos: si cambian en medio, el token sale con la versión vieja y se
        // rechaza, nunca con permisos viejos y la versión nueva.
        int version = txControl.execute(tx -> membresiaSeleccionable(usuarioId, empresaId).getVersion());
        Set<String> permisos = permisosEn(usuarioId, empresaId);
        Sesion sesion = confirmando(() -> {
            sesiones.tomarTurno(usuarioId);
            // Pudo perder el acceso mientras se leían los permisos.
            membresiaSeleccionable(usuarioId, empresaId);
            UUID familia = gastar(tokenRenovacion, usuarioId).getFamilia();
            return emitir(usuarios.findById(usuarioId).orElseThrow(), empresaId, permisos, version, familia);
        });
        // La sesión confirmada queda en la auditoría de la empresa (las renovaciones no se registran).
        auditoria.ifAvailable(a -> a.sesionIniciada(empresaId, usuarioId));
        return sesion;
    }

    private Membresia membresiaSeleccionable(UUID usuarioId, UUID empresaId) {
        usuarios.findById(usuarioId).filter(Usuario::isActivo)
                .orElseThrow(() -> ErrorNegocio.noAutorizado("Usuario no válido"));
        Membresia membresia = membresias.findById(new Membresia.Clave(usuarioId, empresaId))
                .filter(Membresia::isActivo).orElse(null);
        if (membresia == null) {
            throw ErrorNegocio.accesoDenegado("EMPRESA_AJENA", "No tiene acceso a la empresa indicada");
        }
        EmpresaResumen empresa = directorio.buscar(empresaId)
                .orElseThrow(() -> ErrorNegocio.accesoDenegado("EMPRESA_AJENA", "No tiene acceso a la empresa indicada"));
        if (!empresa.seleccionable()) {
            throw ErrorNegocio.conflicto("La empresa no está disponible (estado " + empresa.estado() + ")")
                    .con("estadoEmpresa", empresa.estado());
        }
        return membresia;
    }

    /** Lo que llevará el token renovado: la versión de la membresía, leída antes que los permisos. */
    private record Acceso(int version, Set<String> permisos) {}

    private record Resultado(Sesion sesion, ErrorNegocio error) {}

    /** Un rechazo también se confirma: puede haber revocado las sesiones de la familia. */
    private Sesion confirmando(Supplier<Sesion> emision) {
        Resultado r = txControl.execute(tx -> {
            try {
                return new Resultado(emision.get(), null);
            } catch (ErrorNegocio e) {
                return new Resultado(null, e);
            }
        });
        if (r.error() != null) {
            throw r.error();
        }
        return r.sesion();
    }

    /** Los permisos se leen fuera de la transacción de control (ver seleccionarEmpresa). */
    public Sesion renovar(String tokenRenovacion) {
        Acceso acceso = accesoVigente(tokenRenovacion);
        return confirmando(() -> renovar(tokenRenovacion, acceso));
    }

    /** Versión y permisos en la empresa del token; sin permisos si el token no sirve, que se rechaza después. */
    private Acceso accesoVigente(String tokenRenovacion) {
        Membresia m = txControl.execute(tx -> tokens.findByHash(EmisorTokens.hash(tokenRenovacion))
                .filter(t -> !t.isUsado() && !t.isRevocado() && t.getEmpresaId() != null)
                .filter(t -> t.getExpiraEn().isAfter(OffsetDateTime.now()))
                .flatMap(t -> membresias.findById(new Membresia.Clave(t.getUsuarioId(), t.getEmpresaId())))
                .filter(Membresia::isActivo).orElse(null));
        return m == null ? new Acceso(0, Set.of())
                : new Acceso(m.getVersion(), permisosEn(m.getUsuarioId(), m.getEmpresaId()));
    }

    /** Usa el token una sola vez, con el turno de su dueña ya tomado. */
    private TokenRenovacion gastar(String tokenRenovacion, UUID usuarioId) {
        String hash = EmisorTokens.hash(tokenRenovacion);
        if (!tokens.usuarioDe(hash).filter(usuarioId::equals).isPresent()) {
            throw ErrorNegocio.noAutorizado("La sesión ya no es válida");
        }
        // Una renovación y un cierre con el mismo token van uno después del otro: el token se lee ya con la familia
        // bloqueada, y así el segundo ve lo que hizo el primero.
        bloquearFamilia(tokens.familiaDe(hash).orElseThrow());
        TokenRenovacion actual = tokens.findByHash(hash).orElseThrow();
        if (actual.isUsado() || actual.isRevocado()) {
            tokens.revocarFamilia(actual.getFamilia());
            throw new ErrorNegocio(HttpStatus.UNAUTHORIZED, "TOKEN_REUTILIZADO",
                    "El token de renovación ya fue usado; se cerraron las sesiones asociadas");
        }
        if (actual.getExpiraEn().isBefore(OffsetDateTime.now())) {
            throw ErrorNegocio.noAutorizado("Token de renovación vencido");
        }
        actual.marcarUsado();
        return actual;
    }

    private Sesion renovar(String tokenRenovacion, Acceso acceso) {
        UUID usuarioId = tokens.usuarioDe(EmisorTokens.hash(tokenRenovacion))
                .orElseThrow(() -> ErrorNegocio.noAutorizado("Token de renovación inválido"));
        Usuario usuario = sesiones.tomarTurno(usuarioId).filter(Usuario::isActivo).orElse(null);
        TokenRenovacion actual = gastar(tokenRenovacion, usuarioId);
        UUID empresaId = actual.getEmpresaId();
        Membresia membresia = empresaId == null ? null
                : membresias.findById(new Membresia.Clave(actual.getUsuarioId(), empresaId))
                        .filter(Membresia::isActivo).orElse(null);
        if (usuario == null || (empresaId != null && membresia == null)) {
            tokens.revocarFamilia(actual.getFamilia());
            throw ErrorNegocio.noAutorizado("La sesión ya no es válida");
        }
        return emitir(usuario, empresaId, acceso.permisos(), acceso.version(), actual.getFamilia());
    }

    @Transactional(transactionManager = ConfiguracionPersistencia.TX_CONTROL)
    public void cerrarSesion(String tokenRenovacion) {
        tokens.familiaDe(EmisorTokens.hash(tokenRenovacion)).ifPresent(familia -> {
            // Espera a una renovación en curso, para revocar también el token que entregue.
            bloquearFamilia(familia);
            tokens.revocarFamilia(familia);
        });
    }

    private void bloquearFamilia(UUID familia) {
        tokens.bloquearFamilia(familia.toString());
    }

    private Set<String> permisosEn(UUID usuarioId, UUID empresaId) {
        try {
            return ContextoEmpresa.ejecutarComo(empresaId, () -> roles.permisosDe(usuarioId));
        } catch (ErrorNegocio e) {
            throw e;
        } catch (RuntimeException e) {
            log.warn("No se pudieron cargar los permisos en la empresa {}", empresaId, e);
            throw ErrorNegocio.noDisponible("EMPRESA_NO_DISPONIBLE",
                    "La base de datos de la empresa no está disponible en este momento");
        }
    }

    private Sesion emitir(Usuario usuario, UUID empresaId, Set<String> permisos, int version, UUID familia) {
        String acceso = emisor.acceso(usuario, empresaId, permisos, version);
        String renovacion = EmisorTokens.tokenAleatorio();
        tokens.save(new TokenRenovacion(usuario.getId(), empresaId, EmisorTokens.hash(renovacion), familia,
                emisor.expiracionRenovacion().atOffset(ZoneOffset.UTC)));
        List<EmpresaResumen> empresas = membresias.findByUsuarioIdAndActivoTrue(usuario.getId()).stream()
                .map(m -> directorio.buscar(m.getEmpresaId()))
                .flatMap(java.util.Optional::stream)
                .toList();
        return new Sesion(acceso, renovacion, emisor.segundosAcceso(), empresaId, permisos, empresas);
    }
}
