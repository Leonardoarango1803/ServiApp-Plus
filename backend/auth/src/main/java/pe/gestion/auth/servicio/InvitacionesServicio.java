package pe.gestion.auth.servicio;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import pe.gestion.auth.CuentasApi;
import pe.gestion.auth.MiembroIncorporado;

/** Aceptación pública de invitaciones desde el enlace enviado al correo. */
@Service
public class InvitacionesServicio {

    private final CuentasApi cuentas;
    private final ApplicationEventPublisher eventos;

    InvitacionesServicio(CuentasApi cuentas, ApplicationEventPublisher eventos) {
        this.cuentas = cuentas;
        this.eventos = eventos;
    }

    /** Acepta la invitación y avisa que el usuario quedó como miembro (por ejemplo, para asignarle la sede principal). */
    public CuentasApi.InvitacionAceptada aceptar(String token, String claveNueva) {
        CuentasApi.InvitacionAceptada a = cuentas.aceptarInvitacion(token, claveNueva);
        eventos.publishEvent(new MiembroIncorporado(a.empresaId(), a.usuarioId()));
        return a;
    }
}
