package pe.gestion.tiendaweb.servicio;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import pe.gestion.compartido.api.CobrosEnLinea;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.inventario.InventarioApi;
import pe.gestion.inventario.InventarioApi.FaltanteReserva;
import pe.gestion.inventario.InventarioApi.LineaSalida;
import pe.gestion.tiendaweb.datos.Pedidos.Estado;
import pe.gestion.tiendaweb.datos.Pedidos.Linea;
import pe.gestion.tiendaweb.datos.Pedidos.PedidoWeb;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.LineaRepositorio;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.PedidoRepositorio;

/**
 * Lleva al pedido web el estado de su cobro en línea. Escucha {@link CobrosEnLinea.CobroCambiado} en la misma
 * transacción que cambia el cobro: el cobro aprobado y el pedido pagado se guardan juntos. Solo toca el pedido ante
 * un pago aprobado, un cobro expirado o uno en revisión; un reembolso no lo toca (lo hace quien cancela).
 */
@Component
public class PagosPedidos {

    private static final String PREFIJO = "PEDIDO-WEB:";

    private final PedidoRepositorio pedidos;
    private final LineaRepositorio lineas;
    private final InventarioApi inventario;
    private final CalculoServicio calculo;
    private final Ciclo ciclo;
    private final ApplicationEventPublisher eventos;

    PagosPedidos(PedidoRepositorio pedidos, LineaRepositorio lineas, InventarioApi inventario,
                 CalculoServicio calculo, Ciclo ciclo, ApplicationEventPublisher eventos) {
        this.pedidos = pedidos;
        this.lineas = lineas;
        this.inventario = inventario;
        this.calculo = calculo;
        this.ciclo = ciclo;
        this.eventos = eventos;
    }

    @EventListener
    void alCambiarCobro(CobrosEnLinea.CobroCambiado e) {
        if (e.referencia() == null || !e.referencia().startsWith(PREFIJO)) return;
        if (!CobrosEnLinea.APROBADO.equals(e.estado()) && !CobrosEnLinea.EXPIRADO.equals(e.estado())
                && !CobrosEnLinea.EN_REVISION.equals(e.estado())) return;
        UUID id;
        try {
            id = UUID.fromString(e.referencia().substring(PREFIJO.length()));
        } catch (IllegalArgumentException ex) {
            return;
        }
        if (pedidos.findById(id).isEmpty()) return;
        aplicar(ciclo.bloquear(id), e.estado(), OffsetDateTime.now());
    }

    /** Aplica al pedido (ya bloqueado) el estado de su cobro; devuelve true si cambió. */
    boolean aplicar(PedidoWeb p, String estadoCobro, OffsetDateTime ahora) {
        if (!p.pagoEnLinea) return false;
        Estado actual = p.estado();
        if (CobrosEnLinea.APROBADO.equals(estadoCobro)
                && (actual == Estado.ESPERANDO_PAGO || actual == Estado.EXPIRADO)) {
            pagado(p, actual, ahora);
            return true;
        }
        if (CobrosEnLinea.EXPIRADO.equals(estadoCobro) && actual == Estado.ESPERANDO_PAGO) {
            ciclo.liberar(p);
            p.estado = Estado.EXPIRADO.name();
            p.vencidoEn = ahora;
            ciclo.evento(p, Ciclo.EV_PAGO_EXPIRADO, "El cobro venció sin un pago aprobado; se liberó la reserva");
            return true;
        }
        if (CobrosEnLinea.EN_REVISION.equals(estadoCobro) && actual == Estado.ESPERANDO_PAGO) {
            ciclo.evento(p, Ciclo.EV_PAGO_EN_REVISION,
                    "La pasarela informó un monto distinto: el pago queda en revisión y el pedido no se da por pagado");
            return true;
        }
        return false;
    }

    /**
     * Pago aprobado: la reserva pasa al plazo de la tienda. Si el pedido ya había expirado se vuelve a reservar, y si
     * el stock no alcanza queda {@code PAGADO_SIN_STOCK}. La tienda recibe el aviso como un pedido nuevo.
     */
    private void pagado(PedidoWeb p, Estado anterior, OffsetDateTime ahora) {
        String ref = Ciclo.referencia(p);
        List<Linea> ls = lineas.findByPedidoIdOrderByOrdenAsc(p.id);
        List<LineaSalida> salida = ls.stream().map(l -> new LineaSalida(l.productoId, l.cantidad)).toList();
        // Se libera la reserva propia antes de medir: así el disponible no la cuenta dos veces.
        inventario.liberarReserva(ref);
        List<FaltanteReserva> faltan = inventario.faltantesReserva(p.almacenId, salida);
        String detalle;
        if (faltan.isEmpty()) {
            p.reservaVenceEn = ahora.plusHours(calculo.tienda().horasReserva);
            inventario.reservar(ref, p.almacenId, salida, p.reservaVenceEn);
            p.conReserva = true;
            p.reservaVencida = false;
            p.estado = Estado.PAGADO.name();
            detalle = anterior == Estado.EXPIRADO ? "Pago aprobado después de expirar; se volvió a reservar el stock"
                    : "Pago aprobado; la reserva se extendió";
            if (anterior == Estado.EXPIRADO && !ciclo.consumirCupo(p, ls)) {
                detalle += ". El cupo de la oferta ya no alcanza; el pedido conserva sus precios";
            }
        } else {
            p.conReserva = false;
            p.reservaVenceEn = null;
            p.estado = Estado.PAGADO_SIN_STOCK.name();
            detalle = "Pago aprobado después de expirar, sin stock para " + faltan.size()
                    + " productos: entrégalo cuando haya stock o cancélalo con reembolso";
        }
        p.pagadoEn = ahora;
        ciclo.evento(p, Ciclo.EV_PAGADO, detalle);
        ContextoEmpresa.actual().ifPresent(empresa ->
                eventos.publishEvent(new PedidosPublicosServicio.PedidoRegistrado(empresa, p.id)));
    }
}
