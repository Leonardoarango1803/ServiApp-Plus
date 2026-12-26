package pe.gestion.auth.servicio;

import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.util.HtmlUtils;

import pe.gestion.auth.AdministradoresApi;
import pe.gestion.auth.CuentasApi;
import pe.gestion.auth.RolesApi;
import pe.gestion.auth.control.MembresiaRepositorio;
import pe.gestion.auth.datos.Rol;
import pe.gestion.auth.datos.RolRepositorio;
import pe.gestion.compartido.api.CorreoPlataforma;
import pe.gestion.compartido.api.EmpresaActual;
import pe.gestion.compartido.api.VerificadorLimites;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.Cambios;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.UsuarioActual;

/**
 * Gestión de los usuarios de la empresa actual por su administrador. Invitar deja la membresía PENDIENTE y envía al
 * correo un enlace de un solo uso; solo quien lo recibe puede aceptarla y elegir su clave.
 */
@Service
public class UsuariosEmpresaServicio {

    private static final Logger log = LoggerFactory.getLogger(UsuariosEmpresaServicio.class);
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm 'UTC'");

    public static final String ACTIVO = "ACTIVO";
    public static final String INACTIVO = "INACTIVO";
    public static final String PENDIENTE = "PENDIENTE";

    public record UsuarioEmpresa(UUID id, String correo, String nombre, boolean activo, String estado,
                                 List<String> roles) {}

    private final CuentasApi cuentas;
    private final RolesApi rolesApi;
    private final AdministradoresApi administradores;
    private final TransactionTemplate txEmpresa;
    private final RolRepositorio roles;
    private final MembresiaRepositorio membresias;
    private final VerificadorLimites limites;
    private final ObjectProvider<CorreoPlataforma> correo;
    private final ObjectProvider<EmpresaActual> empresaActual;
    private final Duration vigencia;
    private final String urlAceptacion;
    private final ObjectProvider<RegistroAuditoria> auditoria;

    UsuariosEmpresaServicio(CuentasApi cuentas, RolesApi rolesApi, AdministradoresApi administradores,
                            PlatformTransactionManager transactionManager, RolRepositorio roles,
                            MembresiaRepositorio membresias, VerificadorLimites limites,
                            ObjectProvider<CorreoPlataforma> correo, ObjectProvider<EmpresaActual> empresaActual,
                            @Value("${app.auth.invitaciones.vigencia:72h}") Duration vigencia,
                            @Value("${app.auth.invitaciones.url-aceptacion:}") String urlAceptacion,
                            ObjectProvider<RegistroAuditoria> auditoria) {
        this.cuentas = cuentas;
        this.rolesApi = rolesApi;
        this.administradores = administradores;
        this.txEmpresa = new TransactionTemplate(transactionManager);
        this.roles = roles;
        this.membresias = membresias;
        this.limites = limites;
        this.correo = correo;
        this.empresaActual = empresaActual;
        this.vigencia = vigencia;
        this.urlAceptacion = urlAceptacion;
        this.auditoria = auditoria;
    }

    /** Deja la acción en la auditoría de la empresa (recurso USUARIO, módulo CONFIGURACION). */
    private void auditar(String codigo, UUID usuarioId, Cambios cambios, String correo) {
        auditoria.ifAvailable(a -> a.accion(Accion.de(Modulos.CONFIGURACION, codigo, "USUARIO", usuarioId)
                .cambios(cambios).detalle("correo", correo)));
    }

    public List<UsuarioEmpresa> listar() {
        UUID empresa = ContextoEmpresa.requerida();
        return membresias.findByEmpresaId(empresa).stream()
                .map(m -> {
                    CuentasApi.Cuenta c = cuentas.cuenta(m.getUsuarioId()).orElseThrow();
                    List<String> nombres = roles.rolesDeUsuario(m.getUsuarioId()).stream().map(Rol::getNombre).toList();
                    String estado = m.isPendiente() ? PENDIENTE : m.isActivo() ? ACTIVO : INACTIVO;
                    // Pendiente: el nombre que escribió quien invita, no el de una cuenta que ya existía.
                    String nombre = m.isPendiente()
                            ? cuentas.nombreInvitado(c.id(), empresa).orElse(c.correo())
                            : c.nombre();
                    return new UsuarioEmpresa(c.id(), c.correo(), nombre, m.isActivo(), estado, nombres);
                })
                .toList();
    }

    private CorreoPlataforma correoConfigurado() {
        CorreoPlataforma c = correo.getIfAvailable();
        if (c == null || !c.configurado() || urlAceptacion == null || urlAceptacion.isBlank()) {
            throw ErrorNegocio.regla("CORREO_NO_CONFIGURADO",
                    "La plataforma no tiene correo saliente configurado; no se pueden enviar invitaciones");
        }
        return c;
    }

    public UsuarioEmpresa invitar(String correoInvitado, String nombre, Set<UUID> rolIds) {
        UUID empresa = ContextoEmpresa.requerida();
        CorreoPlataforma c = correoConfigurado();
        // Todo con el rol Administrador bloqueado, para que otra invitación a la misma persona no cambie sus roles en
        // medio. Lo que se puede rechazar se comprueba antes de crear la cuenta.
        CuentasApi.InvitacionEmitida inv = txEmpresa.execute(tx -> {
            rolesApi.exigirExistentes(rolIds);
            boolean yaInvitada = administradores.comprobarInvitacion(correoInvitado, rolIds)
                    .filter(id -> cuentas.pendiente(id, empresa)).isPresent();
            // El límite se cuenta dentro de la transacción que crea la invitación, bajo su bloqueo.
            CuentasApi.InvitacionEmitida nueva = cuentas.invitar(correoInvitado, nombre, empresa,
                    UsuarioActual.requerido(), vigencia, this::verificarLimiteUsuarios);
            try {
                rolesApi.asignarRoles(nueva.usuarioId(), rolIds);
            } catch (RuntimeException e) {
                // Si ya estaba invitada, conserva su membresía pendiente y los roles que tenía.
                if (!yaInvitada) {
                    cuentas.cancelarInvitacion(nueva.usuarioId(), empresa);
                }
                throw e;
            }
            return nueva;
        });
        enviar(c, inv);
        UsuarioEmpresa u = usuario(inv.usuarioId());
        auditar("USUARIOS.INVITACION_ENVIADA", u.id(), Cambios.nuevos().de("roles", List.of(), u.roles()), u.correo());
        return u;
    }

    public UsuarioEmpresa reenviarInvitacion(UUID usuarioId) {
        UUID empresa = ContextoEmpresa.requerida();
        CorreoPlataforma c = correoConfigurado();
        // El enlace nuevo anula el anterior y vuelve a dar plazo a una invitación vencida.
        CuentasApi.InvitacionEmitida inv = txEmpresa.execute(tx -> {
            administradores.comprobarAcceso(usuarioId);
            return cuentas.reenviarInvitacion(usuarioId, empresa, UsuarioActual.requerido(), vigencia);
        });
        enviar(c, inv);
        auditar("USUARIOS.INVITACION_REENVIADA", usuarioId, Cambios.nuevos(), inv.correo());
        return usuario(usuarioId);
    }

    public void cancelarInvitacion(UUID usuarioId) {
        UUID empresa = ContextoEmpresa.requerida();
        List<String> antes = txEmpresa.execute(tx -> {
            administradores.tomarTurno();
            // Una persona activa no tiene invitación: su rechazo lo da cancelarInvitacion.
            if (cuentas.pendiente(usuarioId, empresa)) {
                administradores.comprobarCambioDeRoles(usuarioId, Set.of());
            }
            cuentas.cancelarInvitacion(usuarioId, empresa);
            List<String> nombres = rolesApi.nombresDeRoles(usuarioId);
            rolesApi.asignarRoles(usuarioId, Set.of());
            return nombres;
        });
        auditar("USUARIOS.INVITACION_CANCELADA", usuarioId, Cambios.nuevos().de("roles", antes, List.of()), null);
    }

    private UsuarioEmpresa usuario(UUID usuarioId) {
        return listar().stream().filter(u -> u.id().equals(usuarioId)).findFirst().orElseThrow();
    }

    /** Envía el enlace ya confirmado en la base; si el correo falla, la invitación sigue pendiente y se puede reenviar. */
    private void enviar(CorreoPlataforma c, CuentasApi.InvitacionEmitida inv) {
        String empresa = nombreEmpresa();
        String enlace = urlAceptacion + (urlAceptacion.contains("?") ? "&" : "?") + "token=" + inv.token();
        String vence = FECHA.format(inv.expira());
        String asunto = "Invitación para unirte a " + empresa;
        String texto = "Hola " + inv.nombre() + ",\n\n"
                + "Te invitaron a trabajar con " + empresa + ". Para aceptar, abre este enlace antes del " + vence
                + ":\n\n" + enlace + "\n\n"
                + "Si no esperabas esta invitación, ignora este correo.\n";
        String html = "<p>Hola " + HtmlUtils.htmlEscape(inv.nombre()) + ",</p>"
                + "<p>Te invitaron a trabajar con " + HtmlUtils.htmlEscape(empresa) + ". Para aceptar, abre este "
                + "enlace antes del " + vence + ":</p>"
                + "<p><a href=\"" + HtmlUtils.htmlEscape(enlace) + "\">Aceptar la invitación</a></p>"
                + "<p>Si no esperabas esta invitación, ignora este correo.</p>";
        try {
            c.enviar(inv.correo(), asunto, texto, html);
        } catch (RuntimeException e) {
            log.warn("No se pudo enviar la invitación del usuario {}: {}", inv.usuarioId(), e.getMessage());
        }
    }

    private String nombreEmpresa() {
        EmpresaActual e = empresaActual.getIfAvailable();
        try {
            return e == null ? "tu empresa" : e.datos().razonSocial();
        } catch (RuntimeException ex) {
            return "tu empresa";
        }
    }

    public void cambiarEstado(UUID usuarioId, boolean activo) {
        UUID empresa = ContextoEmpresa.requerida();
        boolean actual = cuentas.membresia(usuarioId, empresa)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("El usuario no pertenece a la empresa"));
        if (activo && !actual) {
            if (cuentas.pendiente(usuarioId, empresa)) {
                throw new ErrorNegocio(org.springframework.http.HttpStatus.CONFLICT, "INVITACION_NO_ACEPTADA",
                        "El usuario todavía no aceptó la invitación");
            }
            txEmpresa.executeWithoutResult(tx -> {
                administradores.comprobarAcceso(usuarioId);
                cuentas.vincular(usuarioId, empresa, this::verificarLimiteUsuarios);
            });
            auditar("USUARIOS.USUARIO_ACTIVADO", usuarioId, Cambios.nuevos().de("activo", false, true), null);
        } else if (!activo) {
            // Desactivar no cierra la invitación: si se permitiera, el invitado la aceptaría después y quedaría activo.
            if (cuentas.pendiente(usuarioId, empresa)) {
                throw new ErrorNegocio(org.springframework.http.HttpStatus.CONFLICT, "INVITACION_PENDIENTE",
                        "El usuario tiene una invitación pendiente: cancele la invitación para quitarle el acceso");
            }
            // La membresía se confirma en la base de control con el rol Administrador todavía bloqueado.
            txEmpresa.executeWithoutResult(tx -> {
                administradores.comprobarDesactivacion(usuarioId);
                cuentas.desactivarMembresia(usuarioId, empresa);
            });
            if (actual) {
                auditar("USUARIOS.USUARIO_DESACTIVADO", usuarioId, Cambios.nuevos().de("activo", true, false), null);
            }
        }
    }

    /** Compara con el límite del plan las membresías que {@link CuentasApi} contó bajo su bloqueo. */
    private void verificarLimiteUsuarios(long ocupados) {
        limites.verificar(VerificadorLimites.USUARIOS, () -> ocupados);
    }

    public void cambiarRoles(UUID usuarioId, Set<UUID> rolIds) {
        UUID empresa = ContextoEmpresa.requerida();
        // Los roles se confirman en la base de la empresa y recién después sube la versión: los tokens vigentes del
        // usuario dejan de servir y la renovación trae los permisos nuevos.
        List<String> antes = txEmpresa.execute(tx -> {
            administradores.tomarTurno();
            cuentas.membresia(usuarioId, empresa)
                    .orElseThrow(() -> ErrorNegocio.noEncontrado("El usuario no pertenece a la empresa"));
            administradores.comprobarCambioDeRoles(usuarioId, rolIds);
            List<String> nombres = rolesApi.nombresDeRoles(usuarioId);
            rolesApi.asignarRoles(usuarioId, rolIds);
            return nombres;
        });
        cuentas.subirVersion(usuarioId, empresa);
        auditar("USUARIOS.ROLES_CAMBIADOS", usuarioId,
                Cambios.nuevos().de("roles", antes, rolesApi.nombresDeRoles(usuarioId)), null);
    }
}
