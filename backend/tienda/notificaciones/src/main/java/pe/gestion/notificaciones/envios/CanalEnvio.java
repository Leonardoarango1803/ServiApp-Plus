package pe.gestion.notificaciones.envios;

import java.time.LocalDate;
import java.util.List;

import pe.gestion.notificaciones.avisos.AvisosServicio.AvisoVista;

/** Un canal de salida de los resúmenes de la plataforma (correo o WhatsApp). */
public interface CanalEnvio {

    String CORREO = "CORREO";
    String WHATSAPP = "WHATSAPP";

    /** A quién se envía: nombre y el destino del canal (correo o teléfono +51). */
    record Destino(String nombre, String direccion) {}

    /** Resumen diario de una empresa para un usuario. */
    record Resumen(String empresa, LocalDate fecha, List<AvisoVista> avisos) {

        public long vencidos() {
            return avisos.stream().filter(AvisoVista::vencido).count();
        }

        public long porVencer() {
            return avisos.size() - vencidos();
        }
    }

    String canal();

    /** Si la plataforma tiene las credenciales del canal. */
    boolean configurado();

    /** Remitente o número de la plataforma, enmascarado para mostrar. */
    String origen();

    /** Envía el resumen; cualquier error deja una excepción con un mensaje acotado. */
    void enviar(Destino destino, Resumen resumen);
}
