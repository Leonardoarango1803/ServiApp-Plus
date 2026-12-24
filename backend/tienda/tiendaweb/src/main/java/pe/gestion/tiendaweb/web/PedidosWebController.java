package pe.gestion.tiendaweb.web;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.compartido.api.Pagina;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.tiendaweb.servicio.GestionPedidosServicio;
import pe.gestion.tiendaweb.servicio.GestionPedidosServicio.Confirmado;
import pe.gestion.tiendaweb.servicio.GestionPedidosServicio.LineaAjuste;
import pe.gestion.tiendaweb.servicio.GestionPedidosServicio.PedidoDetalle;
import pe.gestion.tiendaweb.servicio.GestionPedidosServicio.PedidoResumen;
import pe.gestion.ventas.VentasApi;

/** Pedidos de la tienda web (módulo TIENDA_WEB, permiso TIENDA_WEB:PEDIDOS). */
@RestController
@RequestMapping("/api/v1/pedidos-web")
@RequiereModulo(Modulos.TIENDA_WEB)
@PreAuthorize("hasAuthority('TIENDA_WEB:PEDIDOS')")
@Tag(name = "Pedidos web")
class PedidosWebController {

    record AjusteSolicitud(List<LineaAjuste> lineas, String motivo) {}

    record ConfirmacionSolicitud(Boolean quitarCupon) {}

    record EstadoSolicitud(String estado) {}

    /**
     * Entrega: pagos del saldo, caja, comprobante pedido (BOLETA, FACTURA o NINGUNO; sin él, el de la forma de emisión)
     * y, opcional, el cliente al que se emite (por ejemplo, la empresa con RUC a la que se factura).
     */
    record EntregaSolicitud(List<VentasApi.PagoPedido> pagos, UUID cajaId, String comprobante,
                            VentasApi.ClienteDocumento cliente) {}

    /** {@code referencia}: la de la devolución, cuando un pedido pagado se reembolsa a mano. */
    record CancelacionSolicitud(String motivo, String referencia) {}

    private final GestionPedidosServicio pedidos;

    PedidosWebController(GestionPedidosServicio pedidos) {
        this.pedidos = pedidos;
    }

    @GetMapping
    @Operation(summary = "Bandeja en orden de llegada; filtra por estado, canal, fechas, entrega y sede; busca por número, nombre o teléfono")
    public Pagina<PedidoResumen> listar(@RequestParam(required = false) String estado,
                                        @RequestParam(required = false) String canal,
                                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                        @RequestParam(required = false) String entrega,
                                        @RequestParam(required = false) UUID sedeId,
                                        @RequestParam(required = false) String q,
                                        @RequestParam(defaultValue = "0") int pagina,
                                        @RequestParam(defaultValue = "50") int tamano) {
        return pedidos.listar(estado, canal, desde, hasta, entrega, sedeId, q, pagina, tamano);
    }

    @GetMapping("/cantidad-pendientes")
    @Operation(summary = "Cantidad de pedidos PENDIENTE")
    public Map<String, Long> cantidadPendientes() {
        return Map.of("cantidad", pedidos.cantidadPendientes());
    }

    @GetMapping("/{pedidoId}")
    @Operation(summary = "Detalle con líneas, disponibilidad actual, historial, aviso y venta")
    public PedidoDetalle detalle(@PathVariable UUID pedidoId) {
        return pedidos.detalle(pedidoId);
    }

    @PostMapping("/{pedidoId}/ajuste")
    @Operation(summary = "Baja cantidades o quita líneas de un pedido PENDIENTE, con motivo")
    public PedidoDetalle ajustar(@PathVariable UUID pedidoId, @RequestBody AjusteSolicitud s) {
        return pedidos.ajustar(pedidoId, s.lineas(), s.motivo());
    }

    @PostMapping("/{pedidoId}/confirmacion")
    @Operation(summary = "Confirma el pedido: valida el cupón (quitarCupon lo quita) y reserva según el modo de la tienda")
    public Confirmado confirmar(@PathVariable UUID pedidoId,
                                @RequestBody(required = false) ConfirmacionSolicitud s) {
        return pedidos.confirmar(pedidoId, s != null && Boolean.TRUE.equals(s.quitarCupon()));
    }

    @PostMapping("/{pedidoId}/renovacion-reserva")
    @Operation(summary = "Renueva la reserva de un pedido confirmado con el stock disponible ahora")
    public PedidoDetalle renovarReserva(@PathVariable UUID pedidoId) {
        return pedidos.renovarReserva(pedidoId);
    }

    @PatchMapping("/{pedidoId}/estado")
    @Operation(summary = "Marca LISTO un pedido confirmado (listo para recoger o en camino)")
    public PedidoDetalle cambiarEstado(@PathVariable UUID pedidoId, @RequestBody EstadoSolicitud s) {
        return pedidos.cambiarEstado(pedidoId, s.estado());
    }

    @PostMapping("/{pedidoId}/entrega")
    @PreAuthorize("hasAuthority('TIENDA_WEB:PEDIDOS') and hasAuthority('VENTAS:CREAR')")
    @Operation(summary = "Entrega el pedido registrando su venta; por defecto se paga con el medio del pedido por el "
            + "total. Un pedido pagado en línea lleva fijo el neto cobrado; los pagos indicados cubren solo el saldo. "
            + "Acepta el comprobante pedido y el cliente al que se emite")
    public PedidoDetalle entregar(@PathVariable UUID pedidoId, @RequestBody(required = false) EntregaSolicitud s) {
        return pedidos.entregar(pedidoId, s == null ? null : s.pagos(), s == null ? null : s.cajaId(),
                s == null ? null : s.comprobante(), s == null ? null : s.cliente());
    }

    @PostMapping("/{pedidoId}/cancelacion")
    @Operation(summary = "Cancela un pedido PENDIENTE, CONFIRMADO, LISTO o pagado con un motivo; libera reserva y "
            + "cupón. Uno pagado en línea exige PAGOS_EN_LINEA:REEMBOLSAR y reembolsa su cobro")
    public PedidoDetalle cancelar(@PathVariable UUID pedidoId, @RequestBody CancelacionSolicitud s) {
        return pedidos.cancelar(pedidoId, s.motivo(), s.referencia());
    }
}
