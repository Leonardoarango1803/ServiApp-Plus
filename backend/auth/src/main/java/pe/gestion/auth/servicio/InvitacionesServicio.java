package pe.gestion.auth.servicio;

import java.time.OffsetDateTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import pe.gestion.auth.CuentasApi;
import pe.gestion.auth.EmpresaDirectorio;
import pe.gestion.auth.EmpresaDirectorio.EmpresaResumen;
import pe.gestion.auth.MiembroIncorporado;
import pe.gestion.auth.RolesApi;
import pe.gestion.compartido.contexto.ContextoEmpresa;

/** Lo que hace con su invitación quien abre el enlace enviado al correo, sin iniciar sesión: verla y aceptarla. */
@Service
public class InvitacionesServicio {

    private static final Logger log = LoggerFactory.getLogger(InvitacionesServicio.class);

    /** {@code nombre} es el que escribió quien invitó, y puede faltar. {@code roles} va vacío si no se pudieron leer. */
    public record InvitacionVista(String empresa, String nombre, String correo, List<String> roles,
                                  OffsetDateTime vence, boolean requiereClave) {}

    private final CuentasApi cuentas;
    private final RolesApi roles;
    private final EmpresaDirectorio directorio;
    private final ApplicationEventPublisher eventos;

    InvitacionesServicio(CuentasApi cuentas, RolesApi roles, EmpresaDirectorio directorio,
                         ApplicationEventPublisher eventos) {
        this.cuentas = cuentas;
        this.roles = roles;
        this.directorio = directorio;
        this.eventos = eventos;
    }

    public InvitacionVista ver(String token) {
        CuentasApi.InvitacionVigente i = cuentas.verInvitacion(token);
        String empresa = directorio.buscar(i.empresaId()).map(EmpresaResumen::razonSocial).orElse("tu empresa");
        return new InvitacionVista(empresa, i.nombre(), i.correo(), rolesDe(i), i.expira(), i.requiereClave());
    }

    /** Están en la base de la empresa. Si no responde, la invitación se muestra sin ellos y se puede aceptar igual. */
    private List<String> rolesDe(CuentasApi.InvitacionVigente i) {
        try {
            return ContextoEmpresa.ejecutarComo(i.empresaId(), () -> roles.nombresDeRoles(i.usuarioId()));
        } catch (RuntimeException e) {
            log.warn("No se pudieron leer los roles de la invitación en la empresa {}", i.empresaId(), e);
            return List.of();
        }
    }

    /** Acepta la invitación y avisa que el usuario quedó como miembro (por ejemplo, para asignarle la sede principal). */
    public CuentasApi.InvitacionAceptada aceptar(String token, String claveNueva) {
        CuentasApi.InvitacionAceptada a = cuentas.aceptarInvitacion(token, claveNueva);
        eventos.publishEvent(new MiembroIncorporado(a.empresaId(), a.usuarioId()));
        return a;
    }
}
