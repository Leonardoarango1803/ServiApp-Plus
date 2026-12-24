package pe.gestion.notificaciones.envios;

import java.util.List;

/** Envío de un mensaje de plantilla por WhatsApp. En producción lo hace {@link ClienteWhatsAppCloud}. */
public interface ClienteWhatsApp {

    boolean configurado();

    /** Número de WhatsApp Business de la plataforma, para mostrar enmascarado. */
    String numero();

    void enviarPlantilla(String telefono, List<String> parametros);

    /** Envía una plantilla distinta de la de recordatorios, como la del aviso de pedidos de la tienda web. */
    void enviarPlantilla(String plantilla, String telefono, List<String> parametros);
}
