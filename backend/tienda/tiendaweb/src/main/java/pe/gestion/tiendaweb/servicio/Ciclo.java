package pe.gestion.tiendaweb.servicio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import pe.gestion.compartido.api.ListasValores;
import pe.gestion.compartido.api.PromocionesVenta;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.inventario.InventarioApi;
import pe.gestion.tiendaweb.datos.Pedidos;
import pe.gestion.tiendaweb.datos.Pedidos.Estado;
import pe.gestion.tiendaweb.datos.Pedidos.Evento;
import pe.gestion.tiendaweb.datos.Pedidos.Linea;
import pe.gestion.tiendaweb.datos.Pedidos.PedidoWeb;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.EventoRepositorio;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.LineaRepositorio;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.PedidoRepositorio;
import pe.gestion.tiendaweb.proteccion.Rechazos;

/** Lo que comparten el cliente, la tienda y el proceso periódico: vista pública, historial y cierre del pedido. */
@Component
public class Ciclo {

    public static final String EV_REGISTRADO = "REGISTRADO";
    public static final String EV_AJUSTE = "AJUSTE";
    public static final String EV_CONFIRMADO = "CONFIRMADO";
    public static final String EV_LISTO = "LISTO";
    public static final String EV_ENTREGADO = "ENTREGADO";
    public static final String EV_CANCELADO = "CANCELADO";
    public static final String EV_VENCIDO = "VENCIDO";
    public static final String EV_RESERVA_VENCIDA = "RESERVA_VENCIDA";
    public static final String EV_RESERVA_RENOVADA = "RESERVA_RENOVADA";
    public static final String EV_CUPON_QUITADO = "CUPON_QUITADO";
    public static final String EV_AVISO = "AVISO";
    public static final String EV_PAGADO = "PAGADO";
    public static final String EV_PAGO_EXPIRADO = "PAGO_EXPIRADO";
    public static final String EV_PAGO_EN_REVISION = "PAGO_EN_REVISION";
    public static final String EV_REEMBOLSO = "REEMBOLSO";

    /**
     * El pago en línea del pedido como lo ve el cliente: el estado del cobro, si es de prueba y, mientras espera el
     * pago, la dirección de pago y hasta cuándo vale.
     */
    public record PagoPedidoPublico(String estado, boolean prueba, String urlPago, OffsetDateTime venceEn,
                                    BigDecimal reembolsado) {}

    public record LineaPublica(String codigo, String nombre, BigDecimal cantidad, BigDecimal precioUnitario,
                               BigDecimal descuento, BigDecimal subtotal, String promocion) {}

    public record AjustePublico(OffsetDateTime fecha, String detalle) {}

    /** El pedido como lo ve el cliente: sin el teléfono completo ni datos de la tienda. */
    public record PedidoPublico(String numero, String canal, String estado, OffsetDateTime registradoEn,
                                OffsetDateTime confirmadoEn, OffsetDateTime listoEn, OffsetDateTime entregadoEn,
                                OffsetDateTime canceladoEn, OffsetDateTime vencidoEn, String cliente, String telefono,
                                String entrega, String sede, String zona, String direccion, String referencia,
                                String medioPago, String nota, List<LineaPublica> lineas, BigDecimal subtotal,
                                BigDecimal descuento, String cupon, BigDecimal descuentoCupon, BigDecimal costoEnvio,
                                BigDecimal total, String motivoCancelacion, List<AjustePublico> ajustes,
                                OffsetDateTime pagadoEn, PagoPedidoPublico pago) {}

    private final PedidoRepositorio pedidos;
    private final LineaRepositorio lineas;
    private final EventoRepositorio eventos;
    private final InventarioApi inventario;
    private final ObjectProvider<PromocionesVenta> promociones;
    private final SedeConsulta sedes;
    private final ListasValores listas;
    private final PagosTienda pagos;

    Ciclo(PedidoRepositorio pedidos, LineaRepositorio lineas, EventoRepositorio eventos, InventarioApi inventario,
          ObjectProvider<PromocionesVenta> promociones, SedeConsulta sedes, ListasValores listas, PagosTienda pagos) {
        this.pagos = pagos;
        this.pedidos = pedidos;
        this.lineas = lineas;
        this.eventos = eventos;
        this.inventario = inventario;
        this.promociones = promociones;
        this.sedes = sedes;
        this.listas = listas;
    }

    /** Referencia del pedido en la reserva de stock y en el uso del cupón. */
    public static String referencia(PedidoWeb p) {
        return "PEDIDO-WEB:" + p.id;
    }

    public void evento(PedidoWeb p, String tipo, String detalle) {
        eventos.save(new Evento(p.id, tipo, detalle == null || detalle.length() <= 500 ? detalle
                : detalle.substring(0, 500), UsuarioActual.id().orElse(null)));
    }

    /** Toma el pedido con bloqueo de fila; 404 si no existe. */
    public PedidoWeb bloquear(UUID id) {
        return pedidos.bloquear(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Pedido no encontrado"));
    }

    /**
     * Resultado de promociones con los precios congelados de las líneas de un pedido, para su cupo: cada línea con
     * promoción la lleva en todas sus unidades (las líneas partidas ya se guardaron por separado).
     */
    public static PromocionesVenta.Resultado resultado(List<CalculoServicio.LineaCalculada> lineas) {
        return new PromocionesVenta.Resultado(lineas.stream().filter(CalculoServicio.LineaCalculada::valida)
                .map(l -> new PromocionesVenta.LineaResultado(l.descuento(), l.promocionId(), l.promocion(), l.origen(),
                        l.promocionId() == null ? null : l.cantidad())).toList(), null);
    }

    /** Lo mismo con las líneas guardadas del pedido. */
    public static PromocionesVenta.Resultado resultadoDe(List<Linea> lineas) {
        return new PromocionesVenta.Resultado(lineas.stream()
                .map(l -> new PromocionesVenta.LineaResultado(l.descuento, l.promocionId, l.promocion, l.origen,
                        l.promocionId == null ? null : l.cantidad)).toList(), null);
    }

    /** Libera solo el cupo de las ofertas del pedido: su reserva expiró. */
    public void liberarCupo(PedidoWeb p) {
        PromocionesVenta m = promociones.getIfAvailable();
        if (m != null) m.liberarCupo(referencia(p));
    }

    /**
     * Vuelve a consumir el cupo de las ofertas con las líneas guardadas del pedido, al renovar su reserva. Devuelve
     * false si el cupo ya no alcanza: el pedido conserva sus precios.
     */
    public boolean consumirCupo(PedidoWeb p, List<Linea> lineas) {
        PromocionesVenta m = promociones.getIfAvailable();
        return m == null || m.consumirCupo(referencia(p), PromocionesVenta.CUPO_PEDIDO, resultadoDe(lineas));
    }

    /** Libera la reserva de stock, el uso del cupón y el cupo de las ofertas del pedido. */
    public void liberar(PedidoWeb p) {
        inventario.liberarReserva(referencia(p));
        PromocionesVenta m = promociones.getIfAvailable();
        if (m != null) m.liberarCupo(referencia(p));
        if (m != null && p.cuponReservado) m.liberarPedido(referencia(p));
        p.cuponReservado = false;
        p.conReserva = false;
    }

    /** Cancela un pedido PENDIENTE, CONFIRMADO o LISTO; 409 {@code PEDIDO_NO_CANCELABLE} en otro estado. */
    public void cancelar(PedidoWeb p, String motivo) {
        if (!p.estado().puedePasarA(Estado.CANCELADO)) {
            throw new ErrorNegocio(org.springframework.http.HttpStatus.CONFLICT, "PEDIDO_NO_CANCELABLE",
                    "El pedido está " + p.estado + " y ya no se puede cancelar");
        }
        liberar(p);
        p.estado = Estado.CANCELADO.name();
        p.motivoCancelacion = motivo;
        p.canceladoEn = OffsetDateTime.now();
        evento(p, EV_CANCELADO, motivo);
    }

    public PedidoPublico publico(PedidoWeb p) {
        List<LineaPublica> ls = lineas.findByPedidoIdOrderByOrdenAsc(p.id).stream()
                .map(l -> new LineaPublica(l.codigo, l.nombre, l.cantidad.stripTrailingZeros(), l.precioUnitario,
                        l.descuento, l.subtotal, l.promocion)).toList();
        List<AjustePublico> ajustes = eventos.findByPedidoIdOrderByFechaAsc(p.id).stream()
                .filter(e -> EV_AJUSTE.equals(e.tipo) || EV_CUPON_QUITADO.equals(e.tipo))
                .map(e -> new AjustePublico(e.fecha, e.detalle)).toList();
        return new PedidoPublico(p.numeroTexto(), p.canal, p.estado, p.registradoEn, p.confirmadoEn, p.listoEn,
                p.entregadoEn, p.canceladoEn, p.vencidoEn, p.clienteNombre, Rechazos.enmascarar(p.clienteTelefono),
                p.entregaTipo, sedes.nombre(p.sedeId), p.zonaNombre, p.direccion, p.referencia, nombreMedio(p.medioPago),
                p.nota, ls, p.subtotal, p.descuento, p.cupon, p.descuentoCupon, p.costoEnvio, p.total,
                p.motivoCancelacion, ajustes, p.pagadoEn, pagoPublico(p));
    }

    private PagoPedidoPublico pagoPublico(PedidoWeb p) {
        if (!p.pagoEnLinea) return null;
        return pagos.opcional().flatMap(c -> c.cobro(referencia(p)))
                .map(c -> new PagoPedidoPublico(c.estado(), c.prueba(),
                        p.estado() == Estado.ESPERANDO_PAGO ? c.urlPago() : null,
                        p.estado() == Estado.ESPERANDO_PAGO ? c.venceEn() : null, c.reembolsado()))
                .orElse(null);
    }

    public String nombreMedio(String medio) {
        return listas.item(ListasValores.MEDIO_PAGO, medio).map(ListasValores.Item::nombre).orElse(medio);
    }

    /** Recalcula los totales con los precios congelados de sus líneas. */
    public void totales(PedidoWeb p, List<Linea> ls) {
        BigDecimal subtotal = BigDecimal.ZERO.setScale(2);
        BigDecimal descuento = BigDecimal.ZERO.setScale(2);
        for (Linea l : ls) {
            subtotal = subtotal.add(CalculoServicio.dinero(l.cantidad.multiply(l.precioUnitario)));
            descuento = descuento.add(l.descuento);
        }
        p.subtotal = subtotal;
        p.descuento = descuento;
        p.total = subtotal.subtract(descuento).subtract(p.descuentoCupon).add(p.costoEnvio);
    }

    static boolean esPedidoActivo(PedidoWeb p) {
        return p.estado().puedePasarA(Estado.CANCELADO);
    }

    static String texto(long numero) {
        return Pedidos.texto(numero);
    }
}
