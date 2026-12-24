package pe.gestion.notificaciones.envios;

import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.notificaciones.datos.PreferenciaNotificacion;
import pe.gestion.notificaciones.datos.RepositoriosNotificaciones.PreferenciaRepositorio;

/** Canales del resumen diario elegidos por cada usuario en la empresa. Los dos empiezan desactivados. */
@Service
public class PreferenciasServicio {

    private static final Pattern TELEFONO = Pattern.compile("^\\+519\\d{8}$");

    public record PreferenciasDatos(Boolean correo, Boolean whatsapp, String telefono, Boolean acepto) {}

    public record PreferenciasVista(boolean correo, boolean whatsapp, String telefono, OffsetDateTime consentimientoEn,
                                    OffsetDateTime actualizadoEn) {}

    private final PreferenciaRepositorio preferencias;

    PreferenciasServicio(PreferenciaRepositorio preferencias) {
        this.preferencias = preferencias;
    }

    @Transactional(readOnly = true)
    public PreferenciasVista consultar(UUID usuario) {
        return preferencias.findById(usuario).map(PreferenciasServicio::vista)
                .orElse(new PreferenciasVista(false, false, null, null, null));
    }

    @Transactional
    public PreferenciasVista actualizar(UUID usuario, PreferenciasDatos d) {
        if (d == null) throw ErrorNegocio.validacion("preferencias", "Indique las preferencias");
        PreferenciaNotificacion p = preferencias.findById(usuario).orElseGet(() -> {
            PreferenciaNotificacion n = new PreferenciaNotificacion();
            n.setUsuarioId(usuario);
            return n;
        });
        String telefono = d.telefono() == null ? p.getTelefono() : d.telefono().replace(" ", "").trim();
        if (d.telefono() != null && !TELEFONO.matcher(telefono).matches()) {
            throw ErrorNegocio.validacion("telefono", "El teléfono es un móvil peruano: +51 y 9 dígitos que empiezan en 9");
        }
        if (Boolean.TRUE.equals(d.whatsapp())) {
            if (telefono == null) {
                throw ErrorNegocio.validacion("telefono", "Indique el teléfono para recibir el resumen por WhatsApp");
            }
            boolean cambia = !p.isWhatsappActivo() || !telefono.equals(p.getTelefono());
            if (cambia && !Boolean.TRUE.equals(d.acepto())) {
                throw ErrorNegocio.validacion("acepto",
                        "Acepte recibir mensajes de WhatsApp de la plataforma para activar este canal");
            }
            if (cambia) p.setConsentimientoEn(OffsetDateTime.now());
            p.setWhatsappActivo(true);
        } else if (Boolean.FALSE.equals(d.whatsapp())) {
            p.setWhatsappActivo(false);
        }
        p.setTelefono(telefono);
        if (d.correo() != null) p.setCorreoActivo(d.correo());
        p.setActualizadoEn(OffsetDateTime.now());
        return vista(preferencias.save(p));
    }

    private static PreferenciasVista vista(PreferenciaNotificacion p) {
        return new PreferenciasVista(p.isCorreoActivo(), p.isWhatsappActivo(), p.getTelefono(),
                p.getConsentimientoEn(), p.getActualizadoEn());
    }
}
