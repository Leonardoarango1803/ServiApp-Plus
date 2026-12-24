package pe.gestion.tiendaweb.servicio;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.FuenteVencimientos;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.tiendaweb.datos.Pedidos.PedidoWeb;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.PedidoRepositorio;

/**
 * Pedidos web en la bandeja de pendientes: los PENDIENTE, los pagados sin stock, los confirmados o pagados con la
 * reserva vencida y los confirmados o pagados con más de 2 días sin entregar. La fecha es la de registro, la de
 * confirmación o la de pago.
 */
@Component
@Order(80)
class FuentePedidosWeb implements FuenteVencimientos {

    private final PedidoRepositorio pedidos;

    FuentePedidosWeb(PedidoRepositorio pedidos) {
        this.pedidos = pedidos;
    }

    @Override public String fuente() { return PEDIDO_WEB; }
    @Override public String modulo() { return Modulos.TIENDA_WEB; }
    @Override public Set<String> permisos() { return Set.of("TIENDA_WEB:PEDIDOS"); }

    @Override
    @Transactional(readOnly = true)
    public List<Vencimiento> pendientes(LocalDate hasta) {
        return pedidos.porAtender(OffsetDateTime.now().minusDays(2)).stream()
                .map(p -> new Vencimiento(p.id, titulo(p), p.clienteNombre, p.total, fecha(p), p.sedeId))
                .toList();
    }

    private static String titulo(PedidoWeb p) {
        return switch (p.estado()) {
            case PENDIENTE -> "Pedido web " + p.numeroTexto() + " por confirmar";
            case PAGADO_SIN_STOCK -> "Pedido web " + p.numeroTexto() + " pagado sin stock: entrégalo o cancélalo con reembolso";
            case PAGADO -> p.reservaVencida ? "Pedido web " + p.numeroTexto() + " pagado con la reserva vencida"
                    : "Pedido web " + p.numeroTexto() + " pagado sin entregar";
            default -> p.reservaVencida ? "Pedido web " + p.numeroTexto() + " con la reserva vencida"
                    : "Pedido web " + p.numeroTexto() + " confirmado sin entregar";
        };
    }

    private static LocalDate fecha(PedidoWeb p) {
        OffsetDateTime f = p.confirmadoEn != null ? p.confirmadoEn : p.pagadoEn != null ? p.pagadoEn : p.registradoEn;
        return f.atZoneSameInstant(Fechas.ZONA).toLocalDate();
    }
}
