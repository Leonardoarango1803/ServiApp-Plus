package pe.gestion.compartido.api;

import java.math.BigDecimal;

/** Aviso a la tienda por WhatsApp cuando entra un pedido web. Lo implementa notificaciones. */
public interface AvisoPedidos {

    /** El envío de WhatsApp de la plataforma y la plantilla de pedidos están configurados. */
    boolean configurado();

    /** Envía el aviso al número de la tienda; lanza una excepción con el detalle si falla. */
    void avisarPedido(String telefonoTienda, String numeroPedido, String cliente, BigDecimal total);
}
