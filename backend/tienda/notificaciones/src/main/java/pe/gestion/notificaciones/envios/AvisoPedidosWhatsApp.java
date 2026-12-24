package pe.gestion.notificaciones.envios;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import pe.gestion.compartido.api.AvisoPedidos;

/** Aviso de pedidos web con la plantilla {@code WHATSAPP_PLANTILLA_PEDIDO}: número, cliente y total. */
@Component
class AvisoPedidosWhatsApp implements AvisoPedidos {

    private final ClienteWhatsApp whatsapp;
    private final String plantilla;

    AvisoPedidosWhatsApp(ClienteWhatsApp whatsapp, @Value("${app.tienda-web.plantilla-pedido:}") String plantilla) {
        this.whatsapp = whatsapp;
        this.plantilla = plantilla;
    }

    @Override
    public boolean configurado() {
        return whatsapp.configurado() && plantilla != null && !plantilla.isBlank();
    }

    @Override
    public void avisarPedido(String telefonoTienda, String numeroPedido, String cliente, BigDecimal total) {
        if (!configurado()) throw new IllegalStateException("El aviso de pedidos por WhatsApp no está configurado");
        whatsapp.enviarPlantilla(plantilla, telefonoTienda,
                List.of(numeroPedido, cliente, "S/ " + total.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString()));
    }
}
