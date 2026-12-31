package pe.gestion.auth;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.LongConsumer;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import pe.gestion.auth.control.Invitacion;
import pe.gestion.auth.control.InvitacionRepositorio;
import pe.gestion.auth.control.Membresia;
import pe.gestion.auth.control.MembresiaRepositorio;
import pe.gestion.auth.control.TokenRenovacionRepositorio;
import pe.gestion.auth.control.Usuario;
import pe.gestion.auth.control.UsuarioRepositorio;
import pe.gestion.auth.seguridad.EstadoMembresias;
import pe.gestion.auth.seguridad.EstadoOperadores;
import pe.gestion.auth.servicio.EmisorTokens;
import pe.gestion.auth.servicio.RegistroIntentos;
import pe.gestion.auth.servicio.SesionesPersona;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.persistencia.TransaccionControl;

/** API pública de cuentas de usuario y su pertenencia a empresas (base de control). */
@Service
public class CuentasApi {

    public record Cuenta(UUID id, String correo, String nombre, boolean activo) {}

    /** Una cuenta de operador de la plataforma. */
    public record Operador(UUID id, String correo, String nombre, String rol, boolean activo,
                           AccesosApi.Estado acceso) {}

    /** Un operador recién creado; {@code acceso} es nulo si la cuenta ya existía. */
    public record OperadorCreado(Operador operador, AccesosApi.Emitido acceso) {}

    public static final Set<String> ROLES_OPERADOR =
            Set.of(UsuarioActual.ROL_ADMIN, UsuarioActual.ROL_SOPORTE, UsuarioActual.ROL_VENTAS);

    private final UsuarioRepositorio usuarios;
    private final MembresiaRepositorio membresias;
    private final PasswordEncoder encoder;
    private final TokenRenovacionRepositorio tokens;
    private final EmisorTokens emisor;
    private final RegistroIntentos intentos;
    private final InvitacionRepositorio invitaciones;
    private final ApplicationEventPublisher eventos;
    private final EstadoOperadores estadoOperadores;
    private final EstadoMembresias estadoMembresias;
    private final SesionesPersona sesiones;
    private final AccesosApi accesos;

    public CuentasApi(UsuarioRepositorio usuarios, MembresiaRepositorio membresias, PasswordEncoder encoder,
                      TokenRenovacionRepositorio tokens, EmisorTokens emisor, RegistroIntentos intentos,
                      InvitacionRepositorio invitaciones, ApplicationEventPublisher eventos,
                      EstadoOperadores estadoOperadores, EstadoMembresias estadoMembresias,
                      SesionesPersona sesiones, AccesosApi accesos) {
        this.accesos = accesos;
        this.sesiones = sesiones;
        this.usuarios = usuarios;
        this.membresias = membresias;
        this.encoder = encoder;
        this.tokens = tokens;
        this.emisor = emisor;
        this.intentos = intentos;
        this.invitaciones = invitaciones;
        this.eventos = eventos;
        this.estadoOperadores = estadoOperadores;
        this.estadoMembresias = estadoMembresias;
    }

    public static void validarClave(String clave) {
        if (clave == null || clave.length() < 8) {
            throw ErrorNegocio.validacion("clave", "La clave debe tener al menos 8 caracteres");
        }
        // Lo que admite BCrypt; más allá falla en vez de guardarla.
        if (clave.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw ErrorNegocio.validacion("clave", "La clave es demasiado larga; use hasta 72 caracteres, menos si lleva "
                    + "tildes o símbolos");
        }
    }

    /**
     * Devuelve el usuario con ese correo o lo crea.
     *
     * @param exigirClave si el usuario ya existe, exige que la clave coincida (registro público)
     */
    @TransaccionControl
    public UUID obtenerOCrear(String correo, String nombre, String clave, boolean exigirClave) {
        Optional<Usuario> existente = usuarios.buscarPorCorreo(correo);
        if (existente.isPresent()) {
            if (exigirClave && (clave == null || !encoder.matches(clave, existente.get().getHashClave()))) {
                throw ErrorNegocio.conflicto("El correo ya tiene una cuenta; use la clave de esa cuenta");
            }
            if (exigirClave) {
                exigirContrasenaPropia(existente.get());
            }
            return existente.get().getId();
        }
        validarClave(clave);
        return usuarios.save(new Usuario(correo, nombre, encoder.encode(clave))).getId();
    }

    /**
     * Antes de registrar una empresa con el correo de una cuenta existente: aplica el mismo bloqueo por intentos que el
     * inicio de sesión. Corre en su propia transacción, que no se revierte ante el error, para que el fallo quede
     * contado aunque el registro no se haga. Sin cuenta con ese correo no hace nada.
     */
    @TransaccionControl(noRollbackFor = ErrorNegocio.class)
    public void comprobarClaveDeRegistro(String correo, String clave) {
        Optional<Usuario> existente = usuarios.buscarPorCorreo(correo);
        if (existente.isEmpty()) {
            return;
        }
        Usuario u = existente.get();
        intentos.exigirNoBloqueada(u);
        if (clave == null || !encoder.matches(clave, u.getHashClave())) {
            intentos.registrarFallo(u.getId());
            throw ErrorNegocio.conflicto("El correo ya tiene una cuenta; use la clave de esa cuenta");
        }
        // Como al entrar: se compara sin el turno y ya con él se mira si algo cambió mientras tanto.
        String comprobado = u.getHashClave();
        Usuario vigente = sesiones.tomarTurno(u.getId())
                .filter(x -> comprobado.equals(x.getHashClave()) && x.isActivo())
                .orElseThrow(() -> ErrorNegocio.conflicto("El correo ya tiene una cuenta; use la clave de esa cuenta"));
        intentos.exigirNoBloqueada(vigente);
        intentos.registrarExito(vigente.getId());
        exigirContrasenaPropia(vigente);
    }

    /** Una clave temporal no sirve para registrar una empresa: primero la persona crea su contraseña. */
    private static void exigirContrasenaPropia(Usuario u) {
        if (u.accesoPendiente()) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "CLAVE_POR_CAMBIAR",
                    "Primero cree su contraseña con la clave temporal que recibió");
        }
    }

    /**
     * Activa la membresía sin revisar el límite de usuarios del plan (por ejemplo, la del administrador de una empresa
     * nueva). Una invitación pendiente solo se activa al aceptarla desde el enlace enviado al correo.
     */
    @TransaccionControl
    public void vincular(UUID usuarioId, UUID empresaId) {
        vincular(usuarioId, empresaId, null);
    }

    /**
     * Activa la membresía. Antes de crearla o reactivarla, con el bloqueo del límite de usuarios de la empresa tomado,
     * pasa a {@code verificarLimite} las membresías activas y pendientes; si lanza un error, no se activa nada.
     * Con {@code verificarLimite} nulo no se revisa el límite.
     */
    @TransaccionControl
    public void vincular(UUID usuarioId, UUID empresaId, LongConsumer verificarLimite) {
        if (verificarLimite != null) {
            bloquearLimiteUsuarios(empresaId);
        }
        membresias.findById(new Membresia.Clave(usuarioId, empresaId)).ifPresentOrElse(m -> {
            if (m.isPendiente()) {
                throw new ErrorNegocio(HttpStatus.CONFLICT, "INVITACION_NO_ACEPTADA",
                        "El usuario todavía no aceptó la invitación");
            }
            if (!m.isActivo()) {
                verificarCupo(empresaId, verificarLimite);
                // Reactivar sube la versión: un token emitido antes de la desactivación no vuelve a servir.
                m.setActivo(true);
                membresias.subirVersion(List.of(usuarioId), empresaId);
                estadoMembresias.invalidarTrasCommit(usuarioId, empresaId);
            }
        }, () -> {
            verificarCupo(empresaId, verificarLimite);
            membresias.save(new Membresia(usuarioId, empresaId));
        });
    }

    /**
     * Toma, hasta el fin de la transacción de control, el bloqueo del límite de usuarios de la empresa: dos altas
     * simultáneas esperan su turno y la segunda cuenta la membresía que dejó la primera.
     */
    private void bloquearLimiteUsuarios(UUID empresaId) {
        membresias.bloquear("LIMITE:USUARIOS:" + empresaId);
    }

    /** Pasa al verificador las membresías que ocupan un lugar del plan: las activas y las invitaciones pendientes. */
    private void verificarCupo(UUID empresaId, LongConsumer verificarLimite) {
        if (verificarLimite != null) {
            verificarLimite.accept(membresias.countByEmpresaIdAndActivoTrue(empresaId)
                    + membresias.countByEmpresaIdAndPendienteTrue(empresaId));
        }
    }

    // ---------- Invitaciones ----------

    /** Invitación emitida: el token en claro solo existe aquí, para enviarlo al correo invitado. */
    public record InvitacionEmitida(UUID usuarioId, String correo, String nombre, String token,
                                    OffsetDateTime expira) {}

    /** Resultado de aceptar una invitación. */
    /** {@code claveCreada}: la clave enviada quedó guardada. Si el correo ya estaba verificado, se ignora. */
    public record InvitacionAceptada(UUID usuarioId, UUID empresaId, boolean claveCreada) {}

    private static ErrorNegocio invitacionNoVigente() {
        return new ErrorNegocio(HttpStatus.GONE, "INVITACION_NO_VIGENTE",
                "La invitación venció, ya se usó o fue anulada");
    }

    /**
     * Invita un correo a la empresa: crea la cuenta si no existe (sin clave utilizable y con el correo sin verificar),
     * deja la membresía PENDIENTE y emite un enlace nuevo, anulando los anteriores. Nadie fija la clave de otro.
     * Antes de crear la membresía, con el bloqueo del límite de usuarios tomado, pasa a {@code verificarLimite} las
     * membresías activas y pendientes de la empresa; si lanza un error, no se crea nada.
     */
    @TransaccionControl
    public InvitacionEmitida invitar(String correo, String nombre, UUID empresaId, UUID invitadoPor,
                                     Duration vigencia, LongConsumer verificarLimite) {
        bloquearLimiteUsuarios(empresaId);
        Usuario u = usuarios.buscarPorCorreo(correo).orElseGet(() ->
                usuarios.save(new Usuario(correo, nombre, encoder.encode(EmisorTokens.tokenAleatorio()))));
        Membresia.Clave clave = new Membresia.Clave(u.getId(), empresaId);
        Optional<Membresia> actual = membresias.findById(clave);
        if (actual.isPresent() && actual.get().isActivo()) {
            throw ErrorNegocio.conflicto("El usuario ya pertenece a la empresa");
        }
        if (actual.isPresent() && !actual.get().isPendiente()) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "USUARIO_INACTIVO",
                    "El usuario está desactivado en la empresa; actívelo con el cambio de estado");
        }
        if (actual.isEmpty()) {
            verificarCupo(empresaId, verificarLimite);
            Membresia m = new Membresia(u.getId(), empresaId);
            m.marcarPendiente();
            membresias.save(m);
        }
        return emitir(u, empresaId, invitadoPor, vigencia, nombre);
    }

    /** Emite un enlace nuevo para una invitación pendiente; el anterior deja de servir. */
    @TransaccionControl
    public InvitacionEmitida reenviarInvitacion(UUID usuarioId, UUID empresaId, UUID invitadoPor, Duration vigencia) {
        exigirPendiente(usuarioId, empresaId);
        Usuario u = usuarios.findById(usuarioId).orElseThrow(() -> ErrorNegocio.noEncontrado("Usuario no encontrado"));
        return emitir(u, empresaId, invitadoPor, vigencia, nombreInvitado(usuarioId, empresaId).orElse(null));
    }

    /** Anula la invitación pendiente y quita al usuario de la empresa. */
    @TransaccionControl
    public void cancelarInvitacion(UUID usuarioId, UUID empresaId) {
        Membresia m = exigirPendiente(usuarioId, empresaId);
        anularAbiertas(usuarioId, empresaId);
        membresias.delete(m);
    }

    @TransaccionControl(readOnly = true)
    public boolean pendiente(UUID usuarioId, UUID empresaId) {
        return membresias.findById(new Membresia.Clave(usuarioId, empresaId)).map(Membresia::isPendiente).orElse(false);
    }

    @TransaccionControl(readOnly = true)
    public long contarMembresiasPendientes(UUID empresaId) {
        return membresias.countByEmpresaIdAndPendienteTrue(empresaId);
    }

    /** Invitación vigente, para mostrarla a quien tiene su enlace. */
    public record InvitacionVigente(UUID usuarioId, UUID empresaId, String correo, String nombre,
                                    OffsetDateTime expira, boolean requiereClave) {}

    /**
     * Lo que se puede ver de una invitación antes de aceptarla, con las mismas condiciones que
     * {@link #aceptarInvitacion}. No la gasta. El nombre es el que escribió quien invitó, nunca el de la cuenta.
     */
    @TransaccionControl(readOnly = true)
    public InvitacionVigente verInvitacion(String token) {
        if (token == null || token.isBlank()) {
            throw invitacionNoVigente();
        }
        Invitacion inv = invitaciones.findByHashToken(EmisorTokens.hash(token.trim()))
                .filter(i -> i.vigente(OffsetDateTime.now(ZoneOffset.UTC)))
                .filter(i -> pendiente(i.getUsuarioId(), i.getEmpresaId()))
                .orElseThrow(CuentasApi::invitacionNoVigente);
        Usuario u = usuarios.findById(inv.getUsuarioId()).orElseThrow(CuentasApi::invitacionNoVigente);
        String nombre = inv.getNombre() == null || inv.getNombre().isBlank() ? null : inv.getNombre();
        return new InvitacionVigente(u.getId(), inv.getEmpresaId(), u.getCorreo(), nombre, inv.getExpiraEn(),
                !u.isCorreoVerificado());
    }

    /**
     * Acepta una invitación vigente. Si el correo de la cuenta nunca se verificó, exige una clave nueva: la anterior pudo
     * fijarla otra persona, así que se reemplaza, se cierran todas las sesiones y el correo queda verificado.
     */
    @TransaccionControl
    public InvitacionAceptada aceptarInvitacion(String token, String claveNueva) {
        OffsetDateTime ahora = OffsetDateTime.now(ZoneOffset.UTC);
        if (token == null || token.isBlank()) {
            throw invitacionNoVigente();
        }
        Invitacion inv = invitaciones.buscarParaAceptar(EmisorTokens.hash(token.trim()))
                .filter(i -> i.vigente(ahora)).orElseThrow(CuentasApi::invitacionNoVigente);
        Membresia m = membresias.findById(new Membresia.Clave(inv.getUsuarioId(), inv.getEmpresaId()))
                .filter(Membresia::isPendiente).orElseThrow(CuentasApi::invitacionNoVigente);
        Usuario u = sesiones.tomarTurno(inv.getUsuarioId()).orElseThrow(CuentasApi::invitacionNoVigente);
        boolean creaClave = !u.isCorreoVerificado();
        if (creaClave) {
            if (claveNueva == null || claveNueva.isBlank()) {
                throw ErrorNegocio.validacion("clave", "Elija una clave nueva para su cuenta");
            }
            validarClave(claveNueva);
            u.establecerClaveVerificada(encoder.encode(claveNueva));
            accesos.anularEnlaces(u.getId());
            sesiones.cerrarTodas(u.getId());
        }
        m.aceptar();
        inv.usar(ahora);
        return new InvitacionAceptada(u.getId(), inv.getEmpresaId(), creaClave);
    }

    private Membresia exigirPendiente(UUID usuarioId, UUID empresaId) {
        return membresias.findById(new Membresia.Clave(usuarioId, empresaId)).filter(Membresia::isPendiente)
                .orElseThrow(() -> new ErrorNegocio(HttpStatus.CONFLICT, "INVITACION_NO_PENDIENTE",
                        "El usuario no tiene una invitación pendiente en la empresa"));
    }

    private void anularAbiertas(UUID usuarioId, UUID empresaId) {
        OffsetDateTime ahora = OffsetDateTime.now(ZoneOffset.UTC);
        invitaciones.abiertas(usuarioId, empresaId).forEach(i -> i.anular(ahora));
    }

    /**
     * Emite el enlace guardando el nombre que escribió quien invita: la empresa ve ese nombre mientras la invitación
     * está pendiente, sin conocer el que la persona guardó en una cuenta que ya existía.
     */
    private InvitacionEmitida emitir(Usuario u, UUID empresaId, UUID invitadoPor, Duration vigencia, String nombre) {
        anularAbiertas(u.getId(), empresaId);
        String token = EmisorTokens.tokenAleatorio();
        OffsetDateTime expira = OffsetDateTime.now(ZoneOffset.UTC).plus(vigencia);
        invitaciones.save(new Invitacion(u.getId(), empresaId, EmisorTokens.hash(token), expira, invitadoPor, nombre));
        String saludo = nombre == null || nombre.isBlank() ? u.getNombre() : nombre;
        return new InvitacionEmitida(u.getId(), u.getCorreo(), saludo, token, expira);
    }

    /** Nombre que escribió quien invitó por última vez a la cuenta en la empresa. */
    @TransaccionControl(readOnly = true)
    public Optional<String> nombreInvitado(UUID usuarioId, UUID empresaId) {
        return invitaciones.findFirstByUsuarioIdAndEmpresaIdOrderByCreadaEnDesc(usuarioId, empresaId)
                .map(Invitacion::getNombre)
                .filter(n -> !n.isBlank());
    }

    /**
     * Desactiva la membresía: sube su versión, para que los tokens de acceso vigentes dejen de servir en la siguiente
     * solicitud, y revoca los tokens de renovación del usuario en esa empresa. Las demás empresas no se tocan.
     */
    @TransaccionControl
    public void desactivarMembresia(UUID usuarioId, UUID empresaId) {
        // El turno va primero: una renovación en curso termina antes, y su token también se revoca.
        sesiones.tomarTurno(usuarioId);
        membresias.findById(new Membresia.Clave(usuarioId, empresaId)).ifPresent(m -> m.setActivo(false));
        membresias.subirVersion(List.of(usuarioId), empresaId);
        sesiones.cerrarEnEmpresa(usuarioId, empresaId);
        estadoMembresias.invalidarTrasCommit(usuarioId, empresaId);
    }

    /**
     * Quita el acceso de quien deja la empresa. Si aún no aceptó su invitación, la cancela: desactivarla no cerraría el
     * enlace, y al aceptarlo quedaría activo. Devuelve si ya no pertenece a la empresa y hay que quitarle los roles; también
     * si la invitación se canceló antes, en un intento que falló a medias.
     */
    @TransaccionControl
    public boolean quitarAcceso(UUID usuarioId, UUID empresaId) {
        if (pendiente(usuarioId, empresaId)) {
            cancelarInvitacion(usuarioId, empresaId);
            return true;
        }
        if (membresia(usuarioId, empresaId).isEmpty()) {
            return true;
        }
        desactivarMembresia(usuarioId, empresaId);
        return false;
    }

    /** Sube la versión de la membresía tras un cambio de permisos: los tokens vigentes deben renovarse. */
    @TransaccionControl
    public void subirVersion(UUID usuarioId, UUID empresaId) {
        subirVersiones(List.of(usuarioId), empresaId);
    }

    /** Sube la versión de las membresías de varios usuarios en la empresa (por ejemplo, al editar un rol). */
    @TransaccionControl
    public void subirVersiones(java.util.Collection<UUID> usuariosIds, UUID empresaId) {
        if (usuariosIds.isEmpty()) {
            return;
        }
        membresias.subirVersion(usuariosIds, empresaId);
        usuariosIds.forEach(u -> estadoMembresias.invalidarTrasCommit(u, empresaId));
    }

    @TransaccionControl(readOnly = true)
    public Optional<Boolean> membresia(UUID usuarioId, UUID empresaId) {
        return membresias.findById(new Membresia.Clave(usuarioId, empresaId)).map(Membresia::isActivo);
    }

    /** Usuarios con membresía en la empresa (activa o no), con su estado en ella. */
    public record Miembro(UUID id, String correo, String nombre, boolean activo) {}

    /** Usuarios con membresía activa en la empresa; las invitaciones pendientes no cuentan. */
    @TransaccionControl(readOnly = true)
    public List<UUID> usuariosActivos(UUID empresaId) {
        return membresias.usuariosActivos(empresaId);
    }

    /** Cuenta que ya tiene ese correo, si existe. */
    @TransaccionControl(readOnly = true)
    public Optional<UUID> usuarioConCorreo(String correo) {
        return usuarios.buscarPorCorreo(correo).map(Usuario::getId);
    }

    @TransaccionControl(readOnly = true)
    public List<Miembro> miembros(UUID empresaId) {
        return membresias.findByEmpresaId(empresaId).stream()
                .map(m -> usuarios.findById(m.getUsuarioId())
                        .map(u -> new Miembro(u.getId(), u.getCorreo(),
                                m.isPendiente() ? nombreInvitado(u.getId(), empresaId).orElse(u.getCorreo())
                                        : u.getNombre(),
                                m.isActivo() && u.isActivo())))
                .flatMap(Optional::stream)
                .sorted(java.util.Comparator.comparing(Miembro::correo))
                .toList();
    }

    /**
     * Quita a todos los usuarios el acceso a una empresa eliminada: borra sus membresías y revoca sus sesiones en ella.
     * Las cuentas se conservan, con su acceso a las demás empresas.
     */
    @TransaccionControl
    public void quitarEmpresa(UUID empresaId) {
        tokens.revocarDeEmpresa(empresaId);
        membresias.deleteAll(membresias.findByEmpresaId(empresaId));
    }

    @TransaccionControl(readOnly = true)
    public long contarMembresiasActivas(UUID empresaId) {
        return membresias.countByEmpresaIdAndActivoTrue(empresaId);
    }

    @TransaccionControl(readOnly = true)
    public Optional<Cuenta> cuenta(UUID usuarioId) {
        return usuarios.findById(usuarioId).map(u -> new Cuenta(u.getId(), u.getCorreo(), u.getNombre(), u.isActivo()));
    }

    /** Crea (o promueve) la cuenta de operador de la plataforma. */
    @TransaccionControl
    public void asegurarOperador(String correo, String clave) {
        Usuario u = usuarios.buscarPorCorreo(correo).flatMap(x -> sesiones.tomarTurno(x.getId()))
                .orElseGet(() -> usuarios.save(new Usuario(correo, "Operador de plataforma", encoder.encode(clave))));
        if (u.accesoPendiente() || (!u.isOperador() && !u.isCorreoVerificado())) {
            // Quien creó la cuenta pudo elegir su clave: el operador inicial entra solo con la clave configurada.
            u.establecerClaveVerificada(encoder.encode(clave));
            accesos.anularEnlaces(u.getId());
            sesiones.cerrarTodas(u.getId());
        }
        u.setOperador(true);
        u.setRolOperador(UsuarioActual.ROL_ADMIN);
        estadoOperadores.invalidarTrasCommit(u.getId());
    }

    // ---------- Operadores ----------

    private static String rolValido(String rol) {
        if (rol == null || !ROLES_OPERADOR.contains(rol)) {
            throw ErrorNegocio.validacion("rol", "El rol debe ser ADMIN, SOPORTE o VENTAS");
        }
        return rol;
    }

    /** La cuenta del operador, con su turno tomado para cambiarla. */
    private Usuario operador(UUID id) {
        return sesiones.tomarTurno(id).filter(u -> u.getRolOperador() != null)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Operador no encontrado"));
    }

    private static Operador vista(Usuario u, Set<UUID> conEnlace) {
        return new Operador(u.getId(), u.getCorreo(), u.getNombre(), u.getRolOperador(), u.isOperador(),
                AccesosApi.estado(u, conEnlace));
    }

    private Operador vista(Usuario u) {
        return vista(u, accesos.conEnlace(List.of(u)));
    }

    /**
     * Falla si el usuario es el único administrador activo y deja de serlo. Los administradores se bloquean antes que el
     * turno del usuario (ver administradoresActivos).
     */
    private void exigirOtroAdministrador(Usuario u, List<Usuario> administradores) {
        if (!u.isOperador() || !UsuarioActual.ROL_ADMIN.equals(u.getRolOperador())) {
            return;
        }
        boolean hayOtro = administradores.stream().anyMatch(a -> !a.getId().equals(u.getId()));
        if (!hayOtro) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "ULTIMO_ADMINISTRADOR",
                    "Debe quedar al menos un operador administrador activo");
        }
    }

    @TransaccionControl(readOnly = true)
    public List<Operador> operadores() {
        List<Usuario> lista = usuarios.operadores();
        Set<UUID> conEnlace = accesos.conEnlace(lista);
        return lista.stream().map(u -> vista(u, conEnlace)).toList();
    }

    @TransaccionControl(readOnly = true)
    public Optional<Operador> buscarOperador(UUID id) {
        return usuarios.findById(id).filter(u -> u.getRolOperador() != null).map(this::vista);
    }

    /**
     * Crea un operador o da el rol a una cuenta que ya existe (por ejemplo, usuaria de una empresa). Solo la cuenta
     * nueva recibe un acceso, que se entrega después de confirmar.
     */
    @TransaccionControl
    public OperadorCreado crearOperador(String correo, String nombre, String rol, AccesosApi.Entrega entrega) {
        rolValido(rol);
        Optional<Usuario> existente = usuarios.buscarPorCorreo(correo).flatMap(x -> sesiones.tomarTurno(x.getId()));
        Usuario u;
        AccesosApi.Emitido acceso = null;
        if (existente.isPresent()) {
            u = existente.get();
            if (u.getRolOperador() != null) {
                throw new ErrorNegocio(HttpStatus.CONFLICT, "OPERADOR_DUPLICADO", "Ya existe un operador con ese correo");
            }
            if (!u.isCorreoVerificado()) {
                // Quien creó la cuenta pudo elegir su clave: solo se promueve una cuenta cuyo dueño probó el correo.
                throw new ErrorNegocio(HttpStatus.CONFLICT, "CORREO_NO_VERIFICADO",
                        "La cuenta de ese correo no tiene el correo verificado: no puede promoverse a operador");
            }
            // Conserva su clave; sus sesiones anteriores no llevan el rol de operador y se cierran.
            sesiones.cerrarTodas(u.getId());
        } else {
            acceso = accesos.crearCuenta(correo, nombre, entrega);
            u = usuarios.findById(acceso.usuarioId()).orElseThrow();
        }
        u.setOperador(true);
        u.setRolOperador(rol);
        estadoOperadores.invalidarTrasCommit(u.getId());
        return new OperadorCreado(vista(u), acceso);
    }

    /** Emite otro acceso para un operador activo que no haya creado su contraseña. */
    @TransaccionControl
    public AccesosApi.Emitido renovarAccesoOperador(UUID id, AccesosApi.Entrega entrega) {
        exigirOperadorActivo(id);
        return accesos.renovar(id, entrega);
    }

    /** Falla si no es un operador activo; toma su turno. */
    @TransaccionControl
    public void exigirOperadorActivo(UUID id) {
        if (!operador(id).isOperador()) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "OPERADOR_INACTIVO", "El operador no está activo");
        }
    }

    @TransaccionControl
    public Operador cambiarRol(UUID id, String rol) {
        rolValido(rol);
        List<Usuario> administradores = usuarios.administradoresActivos();
        Usuario u = operador(id);
        if (!rol.equals(u.getRolOperador())) {
            exigirOtroAdministrador(u, administradores);
            u.setRolOperador(rol);
            sesiones.cerrarTodas(id);
            estadoOperadores.invalidarTrasCommit(id);
            eventos.publishEvent(new OperadorRevocado(id, OperadorRevocado.CAMBIO_DE_ROL));
        }
        return vista(u);
    }

    @TransaccionControl
    public Operador desactivarOperador(UUID id) {
        List<Usuario> administradores = usuarios.administradoresActivos();
        Usuario u = operador(id);
        exigirOtroAdministrador(u, administradores);
        u.setOperador(false);
        sesiones.cerrarTodas(id);
        estadoOperadores.invalidarTrasCommit(id);
        eventos.publishEvent(new OperadorRevocado(id, OperadorRevocado.DESACTIVADO));
        return vista(u);
    }

    @TransaccionControl
    public Operador activarOperador(UUID id) {
        Usuario u = operador(id);
        u.setOperador(true);
        estadoOperadores.invalidarTrasCommit(id);
        return vista(u);
    }

    /** Emite el token de un acceso de soporte para un operador activo. */
    @TransaccionControl(readOnly = true)
    public String tokenSoporte(UUID operadorId, UUID empresaId, Set<String> permisos, UUID accesoId, String modo,
                               Instant expira) {
        Usuario u = usuarios.findById(operadorId).filter(Usuario::isOperador).filter(Usuario::isActivo)
                .orElseThrow(() -> ErrorNegocio.accesoDenegado("OPERADOR_INACTIVO", "El operador no está activo"));
        return emisor.soporte(u, empresaId, permisos, accesoId, modo, expira);
    }
}
