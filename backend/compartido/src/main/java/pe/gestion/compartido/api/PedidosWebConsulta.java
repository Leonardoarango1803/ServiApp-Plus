package pe.gestion.compartido.api;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/** Pedidos web de la empresa actual para otros módulos (mesa de ayuda). Lo implementa la tienda web. */
public interface PedidosWebConsulta {

    /** {@code numero} con formato {@code WEB-000123}. */
    record PedidoResumen(String numero, String estado, BigDecimal total, String clienteNombre, String telefono,
                         OffsetDateTime registradoEn) {}

    /** Últimos pedidos del teléfono (E.164), los más recientes primero. */
    List<PedidoResumen> porTelefono(String telefono, int limite);

    /** El pedido con ese número ({@code WEB-000123}), si existe. */
    Optional<PedidoResumen> porNumero(String numero);
}
