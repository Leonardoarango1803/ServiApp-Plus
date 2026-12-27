package pe.gestion.tiendaweb.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.Predicate;
import pe.gestion.compartido.api.Pagina;
import pe.gestion.compartido.api.CobrosEnLinea;
import pe.gestion.compartido.api.PromocionesVenta;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.EsperaBloqueos;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.inventario.InventarioApi;
import pe.gestion.inventario.InventarioApi.FaltanteReserva;
import pe.gestion.inventario.InventarioApi.LineaSalida;
import pe.gestion.tiendaweb.datos.Pedidos;
import pe.gestion.tiendaweb.datos.Pedidos.Estado;
import pe.gestion.tiendaweb.datos.Pedidos.Linea;
import pe.gestion.tiendaweb.datos.Pedidos.PedidoWeb;
import pe.gestion.tiendaweb.datos.Pedidos.TelefonoBloqueado;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.EventoRepositorio;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.LineaRepositorio;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.PedidoRepositorio;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.RechazoRepositorio;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.TelefonoBloqueadoRepositorio;
import pe.gestion.tiendaweb.datos.Tienda;
import pe.gestion.ventas.VentasApi;

/**
 * Gestión de los pedidos web por la tienda ({@code TIENDA_WEB:PEDIDOS}): bandeja, detalle, ajuste, confirmación con
 * reserva y cupón, listo, entrega como venta y cancelación. Cada cambio toma el pedido con bloqueo de fila.
 */
@Service
public class GestionPedidosServicio {

    public record PedidoResumen(UUID id, String numero, String canal, String estado, OffsetDateTime registradoEn,
                                String cliente, String telefono, String entrega, UUID sedeId, String zona,
                                BigDecimal total, boolean conReserva, boolean reservaVencida, String aviso) {}

    public record LineaDetalle(UUID id, UUID productoId, String codigo, String nombre, BigDecimal cantidad,
                               BigDecimal precioUnitario, BigDecimal descuento, BigDecimal subtotal, String promocion,
                               BigDecimal disponibleActual) {}

    public record EventoVista(String tipo, String detalle, UUID usuarioId, OffsetDateTime fecha) {}

    /** El cobro en línea del pedido: lo cobrado, lo reembolsado y el neto que entra a la venta. */
    public record PagoDetalle(UUID cobroId, String estado, BigDecimal monto, BigDecimal reembolsado, BigDecimal neto,
                              boolean prueba) {}

    public record PedidoDetalle(UUID id, String numero, String canal, String estado, String cliente, String telefono,
                                String entrega, UUID sedeId, String sede, UUID almacenId, UUID zonaId, String zona,
                                String direccion, String referencia, String medioPago, String nota,
                                BigDecimal subtotal, BigDecimal descuento, String cupon, BigDecimal descuentoCupon,
                                BigDecimal costoEnvio, BigDecimal total, String modoReserva, boolean conReserva,
                                OffsetDateTime reservaVenceEn, boolean reservaVencida, String aviso,
                                String avisoError, UUID ventaId, String ventaEstado, String motivoCancelacion,
                                OffsetDateTime registradoEn, OffsetDateTime confirmadoEn, OffsetDateTime listoEn,
                                OffsetDateTime entregadoEn, OffsetDateTime canceladoEn, OffsetDateTime vencidoEn,
                                List<LineaDetalle> lineas, List<EventoVista> historial, boolean pagoEnLinea,
                                OffsetDateTime pagadoEn, PagoDetalle pago) {}

    public record LineaAjuste(UUID lineaId, BigDecimal cantidad) {}

    public record Confirmado(PedidoDetalle pedido, List<FaltanteReserva> faltantes) {}

    public record TelefonoVista(String telefono, String motivo, OffsetDateTime creadoEn) {}

    public record RechazoResumen(String motivo, long cantidad) {}

    private final PedidoRepositorio pedidos;
    private final LineaRepositorio lineas;
    private final EventoRepositorio eventos;
    private final TelefonoBloqueadoRepositorio bloqueados;
    private final RechazoRepositorio rechazos;
    private final Ciclo ciclo;
    private final CalculoServicio calculo;
    private final InventarioApi inventario;
    private final VentasApi ventas;
    private final SedeConsulta sedes;
    private final ObjectProvider<PromocionesVenta> promociones;
    private final PagosTienda pagos;
    private final TransactionTemplate tx;

    @PersistenceContext
    private EntityManager em;

    GestionPedidosServicio(PedidoRepositorio pedidos, LineaRepositorio lineas, EventoRepositorio eventos,
                           TelefonoBloqueadoRepositorio bloqueados, RechazoRepositorio rechazos, Ciclo ciclo,
                           CalculoServicio calculo, InventarioApi inventario, VentasApi ventas, SedeConsulta sedes,
                           ObjectProvider<PromocionesVenta> promociones, PagosTienda pagos,
                           PlatformTransactionManager transacciones) {
        this.tx = new TransactionTemplate(transacciones);
        this.pagos = pagos;
        this.pedidos = pedidos;
        this.lineas = lineas;
        this.eventos = eventos;
        this.bloqueados = bloqueados;
        this.rechazos = rechazos;
        this.ciclo = ciclo;
        this.calculo = calculo;
        this.inventario = inventario;
        this.ventas = ventas;
        this.sedes = sedes;
        this.promociones = promociones;
    }

    // ---------- Bandeja ----------

    private static PedidoResumen resumen(PedidoWeb p) {
        return new PedidoResumen(p.id, p.numeroTexto(), p.canal, p.estado, p.registradoEn, p.clienteNombre,
                p.clienteTelefono, p.entregaTipo, p.sedeId, p.zonaNombre, p.total, p.conReserva, p.reservaVencida,
                p.aviso);
    }

    @Transactional(readOnly = true)
    public Pagina<PedidoResumen> listar(String estado, String canal, LocalDate desde, LocalDate hasta, String entrega,
                                        UUID sedeId, String q, int pagina, int tamano) {
        if (estado != null) {
            try {
                Estado.valueOf(estado);
            } catch (IllegalArgumentException e) {
                throw ErrorNegocio.validacion("estado", "Estado desconocido: " + estado);
            }
        }
        if (tamano < 1 || tamano > 100) throw ErrorNegocio.validacion("tamano", "El tamaño es de 1 a 100");
        java.util.Optional<java.util.Set<UUID>> visibles = sedes.paraConsulta(sedeId);
        Specification<PedidoWeb> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            visibles.ifPresent(v -> ps.add(root.get("sedeId").in(v)));
            if (estado != null) ps.add(cb.equal(root.get("estado"), estado));
            if (canal != null) ps.add(cb.equal(root.get("canal"), canal));
            if (entrega != null) ps.add(cb.equal(root.get("entregaTipo"), entrega));
            if (desde != null) {
                ps.add(cb.greaterThanOrEqualTo(root.get("registradoEn"), desde.atStartOfDay(Fechas.ZONA).toOffsetDateTime()));
            }
            if (hasta != null) {
                ps.add(cb.lessThan(root.get("registradoEn"),
                        hasta.plusDays(1).atStartOfDay(Fechas.ZONA).toOffsetDateTime()));
            }
            if (q != null && !q.isBlank()) {
                String t = q.trim();
                List<Predicate> o = new ArrayList<>();
                long n = Pedidos.numero(t);
                if (n < 0 && t.matches("\\d{1,12}")) n = Long.parseLong(t);
                if (n >= 0) o.add(cb.equal(root.get("numero"), n));
                o.add(cb.like(cb.lower(root.get("clienteNombre")), "%" + t.toLowerCase().replace("%", "") + "%"));
                String digitos = t.replaceAll("[^0-9]", "");
                if (digitos.length() >= 3) o.add(cb.like(root.get("clienteTelefono"), "%" + digitos + "%"));
                ps.add(cb.or(o.toArray(Predicate[]::new)));
            }
            return cb.and(ps.toArray(Predicate[]::new));
        };
        return Pagina.de(pedidos.findAll(spec, PageRequest.of(Math.max(0, pagina), tamano,
                Sort.by("registradoEn").ascending().and(Sort.by("numero")))), GestionPedidosServicio::resumen);
    }

    @Transactional(readOnly = true)
    public long cantidadPendientes() {
        java.util.Optional<java.util.Set<UUID>> visibles = sedes.paraConsulta(null);
        if (visibles.isEmpty()) return pedidos.countByEstado(Estado.PENDIENTE.name());
        if (visibles.get().isEmpty()) return 0;
        return pedidos.countByEstadoAndSedeIdIn(Estado.PENDIENTE.name(), visibles.get());
    }

    /** Un pedido solo lo ve o lo cambia quien tiene acceso a su sede; si no, 403 sin datos del pedido. */
    private PedidoWeb delUsuario(PedidoWeb p) {
        if (!sedes.tieneAcceso(p.sedeId)) {
            throw ErrorNegocio.accesoDenegado("SEDE_NO_PERMITIDA", "No tiene acceso a esa sede");
        }
        return p;
    }

    @Transactional(readOnly = true)
    public PedidoDetalle detalle(UUID id) {
        return detalle(delUsuario(pedidos.findById(id)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Pedido no encontrado"))));
    }

    private PedidoDetalle detalle(PedidoWeb p) {
        List<Linea> ls = lineas.findByPedidoIdOrderByOrdenAsc(p.id);
        Map<UUID, BigDecimal> disp = ls.isEmpty() ? Map.of()
                : inventario.disponibles(p.almacenId, ls.stream().map(l -> l.productoId).distinct().toList());
        List<LineaDetalle> lds = ls.stream().map(l -> new LineaDetalle(l.id, l.productoId, l.codigo, l.nombre,
                l.cantidad.stripTrailingZeros(), l.precioUnitario, l.descuento, l.subtotal, l.promocion,
                disp.get(l.productoId))).toList();
        List<EventoVista> hist = eventos.findByPedidoIdOrderByFechaAsc(p.id).stream()
                .map(e -> new EventoVista(e.tipo, e.detalle, e.usuarioId, e.fecha)).toList();
        String ventaEstado = p.ventaId == null ? null : ventas.estadoVenta(p.ventaId).orElse(null);
        return new PedidoDetalle(p.id, p.numeroTexto(), p.canal, p.estado, p.clienteNombre, p.clienteTelefono,
                p.entregaTipo, p.sedeId, sedes.nombre(p.sedeId), p.almacenId, p.zonaId, p.zonaNombre, p.direccion,
                p.referencia, p.medioPago, p.nota, p.subtotal, p.descuento, p.cupon, p.descuentoCupon, p.costoEnvio,
                p.total, p.modoReserva, p.conReserva, p.reservaVenceEn, p.reservaVencida, p.aviso, p.avisoError,
                p.ventaId, ventaEstado, p.motivoCancelacion, p.registradoEn, p.confirmadoEn, p.listoEn, p.entregadoEn,
                p.canceladoEn, p.vencidoEn, lds, hist, p.pagoEnLinea, p.pagadoEn, pago(p).orElse(null));
    }

    private java.util.Optional<PagoDetalle> pago(PedidoWeb p) {
        if (!p.pagoEnLinea) return java.util.Optional.empty();
        return pagos.opcional().flatMap(c -> c.cobro(Ciclo.referencia(p))).map(c -> new PagoDetalle(c.cobroId(),
                c.estado(), c.monto(), c.reembolsado(), c.neto(), c.prueba()));
    }

    // ---------- Cambios ----------

    private static String motivo(String m, String campo) {
        if (m == null || m.isBlank()) throw ErrorNegocio.validacion(campo, "Indica el motivo");
        String t = m.trim();
        if (t.length() > 300) throw ErrorNegocio.validacion(campo, "Máximo 300 caracteres");
        return t;
    }

    private static List<LineaSalida> salida(List<Linea> ls) {
        return ls.stream().map(l -> new LineaSalida(l.productoId, l.cantidad)).toList();
    }

    /** Igual que el cálculo del carrito: precio base y promociones del motor, para que el cupón vea lo mismo. */
    private static List<PromocionesVenta.Linea> entradas(List<Linea> ls) {
        return ls.stream().map(l -> new PromocionesVenta.Linea(l.productoId, l.cantidad, l.precioBase,
                null, null, null)).toList();
    }

    /** Vuelve a evaluar el cupón sobre las líneas del pedido; nulo si no hay módulo de precios. */
    private PromocionesVenta.CuponResultado evaluarCupon(PedidoWeb p, List<Linea> ls, OffsetDateTime momento) {
        PromocionesVenta m = promociones.getIfAvailable();
        if (m == null || !m.disponible()) return null;
        return m.calcular(p.sedeId, momento, entradas(ls), p.cupon, p.canal).cupon();
    }

    private void quitarCupon(PedidoWeb p, String detalle) {
        p.cuponId = null;
        p.cupon = null;
        p.descuentoCupon = BigDecimal.ZERO.setScale(2);
        ciclo.evento(p, Ciclo.EV_CUPON_QUITADO, detalle);
    }

    /** Baja cantidades o quita líneas de un pedido PENDIENTE, con los precios del pedido. */
    @Transactional
    public PedidoDetalle ajustar(UUID id, List<LineaAjuste> ajustes, String motivo) {
        String mot = motivo(motivo, "motivo");
        PedidoWeb p = delUsuario(ciclo.bloquear(id));
        if (p.estado() != Estado.PENDIENTE) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "PEDIDO_NO_AJUSTABLE", "Solo se ajusta un pedido PENDIENTE");
        }
        if (ajustes == null || ajustes.isEmpty()) throw ErrorNegocio.validacion("lineas", "Indica qué líneas ajustar");
        List<Linea> ls = new ArrayList<>(lineas.findByPedidoIdOrderByOrdenAsc(p.id));
        Map<UUID, Linea> porId = new HashMap<>();
        ls.forEach(l -> porId.put(l.id, l));
        List<String> cambios = new ArrayList<>();
        for (LineaAjuste a : ajustes) {
            Linea l = porId.get(a.lineaId());
            if (l == null) throw ErrorNegocio.validacion("lineas.lineaId", "La línea no es del pedido");
            if (a.cantidad() == null || a.cantidad().signum() < 0 || a.cantidad().compareTo(l.cantidad) >= 0) {
                throw ErrorNegocio.validacion("lineas.cantidad",
                        "Solo se puede bajar la cantidad (0 quita la línea); no subirla");
            }
            if (a.cantidad().signum() == 0) {
                cambios.add("Se quitó " + l.cantidad.stripTrailingZeros().toPlainString() + " x " + l.nombre);
                ls.remove(l);
                lineas.delete(l);
            } else {
                cambios.add(l.nombre + ": " + l.cantidad.stripTrailingZeros().toPlainString() + " → "
                        + a.cantidad().stripTrailingZeros().toPlainString());
                l.descuento = CalculoServicio.dinero(l.descuento.multiply(a.cantidad())
                        .divide(l.cantidad, 6, RoundingMode.HALF_UP));
                l.cantidad = a.cantidad();
                l.subtotal = CalculoServicio.dinero(l.cantidad.multiply(l.precioUnitario)).subtract(l.descuento);
            }
        }
        if (ls.isEmpty()) {
            throw ErrorNegocio.regla("PEDIDO_SIN_LINEAS", "El pedido debe conservar al menos una línea; cancélalo si no hay nada");
        }
        if (p.cuponId != null) {
            PromocionesVenta.CuponResultado c = evaluarCupon(p, ls, p.registradoEn);
            if (c == null || !c.valido()) {
                quitarCupon(p, "El cupón " + p.cupon + " dejó de aplicarse por el ajuste");
            } else {
                p.descuentoCupon = CalculoServicio.dinero(c.descuento());
            }
        }
        ciclo.totales(p, ls);
        if (p.conReserva) {
            inventario.reservar(Ciclo.referencia(p), p.almacenId, salida(ls), p.reservaVenceEn);
        }
        // El cupo de las ofertas baja con las cantidades: se libera y se vuelve a consumir con lo que queda.
        PromocionesVenta motor = promociones.getIfAvailable();
        if (motor != null) {
            motor.liberarCupo(Ciclo.referencia(p));
            motor.consumirCupo(Ciclo.referencia(p), PromocionesVenta.CUPO_PEDIDO, Ciclo.resultadoDe(ls));
        }
        ciclo.evento(p, Ciclo.EV_AJUSTE, String.join("; ", cambios) + ". Motivo: " + mot);
        return detalle(p);
    }

    /**
     * Confirma un pedido PENDIENTE: vuelve a validar el cupón y reserva su uso, y aparta el stock según el modo de
     * reserva del pedido. Con SIN_RESERVA solo informa las líneas que no alcanzan.
     */
    @Transactional
    public Confirmado confirmar(UUID id, boolean quitarCupon) {
        PedidoWeb p = delUsuario(ciclo.bloquear(id));
        p.estado().exigirPasoA(Estado.CONFIRMADO, "PEDIDO_NO_CONFIRMABLE");
        Tienda.TiendaWeb t = calculo.tienda();
        OffsetDateTime ahora = OffsetDateTime.now();
        List<Linea> ls = lineas.findByPedidoIdOrderByOrdenAsc(p.id);
        if (p.cuponId != null) {
            if (quitarCupon) {
                quitarCupon(p, "La tienda quitó el cupón " + p.cupon + " al confirmar");
                ciclo.totales(p, ls);
            } else {
                PromocionesVenta.CuponResultado c = evaluarCupon(p, ls, ahora);
                if (c == null) {
                    throw ErrorNegocio.regla(PromocionesVenta.CUPON_NO_VALIDO, "El cupón ya no está disponible")
                            .con("cupon", p.cupon).con("motivo", "NO_DISPONIBLE");
                }
                if (!c.valido()) throw PromocionesVenta.cuponNoValido(c);
                promociones.getObject().reservarUso(Ciclo.referencia(p), new PromocionesVenta.CuponResultado(
                        c.cuponId(), c.codigo(), true, null, null, p.descuentoCupon), p.sedeId, ahora);
                p.cuponReservado = true;
            }
        }
        List<FaltanteReserva> faltantes = List.of();
        if (Tienda.SIN_RESERVA.equals(p.modoReserva)) {
            faltantes = inventario.faltantesReserva(p.almacenId, salida(ls));
        } else {
            p.reservaVenceEn = ahora.plusHours(t.horasReserva);
            inventario.reservar(Ciclo.referencia(p), p.almacenId, salida(ls), p.reservaVenceEn);
            p.conReserva = true;
            p.reservaVencida = false;
        }
        p.estado = Estado.CONFIRMADO.name();
        p.confirmadoEn = ahora;
        ciclo.evento(p, Ciclo.EV_CONFIRMADO, faltantes.isEmpty() ? null
                : faltantes.size() + " líneas sin stock suficiente al confirmar");
        return new Confirmado(detalle(p), faltantes);
    }

    /**
     * Renueva la reserva vencida (o por vencer) de un pedido confirmado o pagado con el stock disponible ahora. Un
     * pedido {@code PAGADO_SIN_STOCK} que ya alcanza vuelve a {@code PAGADO} con su reserva.
     */
    @Transactional
    public PedidoDetalle renovarReserva(UUID id) {
        PedidoWeb p = delUsuario(ciclo.bloquear(id));
        if (!p.estado().enCurso() || Tienda.SIN_RESERVA.equals(p.modoReserva) && !p.pagoEnLinea) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "RESERVA_NO_RENOVABLE",
                    "Solo se renueva la reserva de un pedido confirmado de una tienda que reserva, o de uno pagado");
        }
        sinReembolsoPendiente(p);
        boolean sinStock = p.estado() == Estado.PAGADO_SIN_STOCK;
        p.reservaVenceEn = OffsetDateTime.now().plusHours(calculo.tienda().horasReserva);
        List<Linea> ls = lineas.findByPedidoIdOrderByOrdenAsc(p.id);
        inventario.reservar(Ciclo.referencia(p), p.almacenId, salida(ls), p.reservaVenceEn);
        // Con la reserva vencida se liberó el cupo de las ofertas: se vuelve a tomar si alcanza.
        boolean sinCupo = p.reservaVencida && !ciclo.consumirCupo(p, ls);
        p.conReserva = true;
        p.reservaVencida = false;
        if (sinStock) p.estado = Estado.PAGADO.name();
        ciclo.evento(p, Ciclo.EV_RESERVA_RENOVADA, sinCupo
                ? "El cupo de la oferta ya no alcanza; el pedido conserva sus precios" : null);
        return detalle(p);
    }

    @Transactional
    public PedidoDetalle cambiarEstado(UUID id, String estado) {
        if (!Estado.LISTO.name().equals(estado)) {
            throw ErrorNegocio.validacion("estado", "Aquí solo se marca LISTO; confirmar, entregar y cancelar tienen su ruta");
        }
        PedidoWeb p = delUsuario(ciclo.bloquear(id));
        p.estado().exigirPasoA(Estado.LISTO, "TRANSICION_NO_PERMITIDA");
        p.estado = Estado.LISTO.name();
        p.listoEn = OffsetDateTime.now();
        ciclo.evento(p, Ciclo.EV_LISTO, null);
        return detalle(p);
    }

    /**
     * Entrega un pedido CONFIRMADO o LISTO registrando su venta en la misma transacción. Si la venta se rechaza,
     * todo se revierte y el pedido sigue en su estado con su reserva.
     */
    @Transactional
    public PedidoDetalle entregar(UUID id, List<VentasApi.PagoPedido> pagos, UUID cajaId) {
        return entregar(id, pagos, cajaId, null, null);
    }

    /**
     * Entrega con el comprobante pedido (BOLETA, FACTURA, NINGUNO o nulo) y, opcional, el cliente al que se emite: la
     * venta queda con ese cliente.
     */
    @Transactional
    public PedidoDetalle entregar(UUID id, List<VentasApi.PagoPedido> pagos, UUID cajaId, String comprobante,
                                  VentasApi.ClienteDocumento cliente) {
        PedidoWeb p = delUsuario(ciclo.bloquear(id));
        if (!p.estado().enCurso()) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "PEDIDO_NO_ENTREGABLE",
                    "Solo se entrega un pedido CONFIRMADO, LISTO o pagado; está " + p.estado);
        }
        sinReembolsoPendiente(p);
        List<Linea> ls = lineas.findByPedidoIdOrderByOrdenAsc(p.id);
        List<VentasApi.PagoPedido> ps = p.pagoEnLinea ? pagosEnLinea(p, pagos)
                : pagos == null || pagos.isEmpty() ? List.of(new VentasApi.PagoPedido(p.medioPago, p.total)) : pagos;
        VentasApi.VentaPedido v = ventas.registrarDePedido(new VentasApi.PedidoVenta(Ciclo.referencia(p), p.numero,
                p.sedeId, p.almacenId, ls.stream().map(l -> new VentasApi.LineaPedido(l.productoId, l.cantidad,
                l.precioBase, l.precioUnitario, l.descuento, l.origen, l.promocionId, l.promocion)).toList(),
                p.cuponId, p.cupon, p.descuentoCupon, p.costoEnvio, ps, cajaId, p.canal, comprobante, cliente));
        p.estado = Estado.ENTREGADO.name();
        p.ventaId = v.ventaId();
        p.entregadoEn = OffsetDateTime.now();
        p.conReserva = false;
        p.cuponReservado = false;
        ciclo.evento(p, Ciclo.EV_ENTREGADO, "Venta " + v.numero());
        return detalle(p);
    }

    /**
     * Pagos de la entrega de un pedido pagado en línea: el neto cobrado va fijo con el medio de pago en línea y la
     * referencia del cobro; los pagos que indica la tienda solo cubren el saldo, si queda.
     */
    private List<VentasApi.PagoPedido> pagosEnLinea(PedidoWeb p, List<VentasApi.PagoPedido> pagos) {
        CobrosEnLinea.CobroInfo cobro = cobros().cobro(Ciclo.referencia(p))
                .filter(c -> CobrosEnLinea.APROBADO.equals(c.estado())
                        || CobrosEnLinea.REEMBOLSADO_PARCIAL.equals(c.estado()))
                .orElse(null);
        List<VentasApi.PagoPedido> resto = pagos == null ? List.of() : pagos;
        if (resto.stream().anyMatch(x -> PagosTienda.PAGO_EN_LINEA.equals(x.medioPago()))) {
            throw ErrorNegocio.validacion("pagos", "El pago en línea del pedido ya va en la venta; indica solo el saldo");
        }
        List<VentasApi.PagoPedido> ps = new ArrayList<>();
        BigDecimal neto = cobro == null ? BigDecimal.ZERO : cobro.neto();
        if (neto.signum() > 0) {
            ps.add(new VentasApi.PagoPedido(PagosTienda.PAGO_EN_LINEA, neto, cobro.cobroId().toString()));
        }
        if (neto.compareTo(p.total) < 0 && resto.isEmpty()) {
            throw ErrorNegocio.validacion("pagos", "Queda un saldo de "
                    + p.total.subtract(neto).toPlainString() + ": indica con qué se paga");
        }
        ps.addAll(resto);
        return ps;
    }

    private CobrosEnLinea cobros() {
        return pagos.cobros();
    }

    /**
     * Cancela el pedido. Uno pagado en línea exige {@code PAGOS_EN_LINEA:REEMBOLSAR} y reembolsa lo que queda del
     * cobro (por la pasarela o como reembolso manual con la {@code referencia} de la devolución); si el reembolso
     * falla o no se confirma, el pedido no se cancela. La pasarela se llama entre dos transacciones, con el reembolso
     * ya anotado: mientras siga pendiente, el pedido no se entrega ni se vuelve a cancelar.
     */
    public PedidoDetalle cancelar(UUID id, String motivo, String referencia) {
        String m = motivo(motivo, "motivo");
        record Inicio(CobrosEnLinea.Reembolsado reembolso, PedidoDetalle detalle) {}
        Inicio inicio = tx.execute(s -> {
            PedidoWeb p = delUsuario(ciclo.bloquear(id));
            CobrosEnLinea.Reembolsado r = iniciarReembolso(p, m, referencia);
            return r != null && r.pendiente() ? new Inicio(r, null) : new Inicio(r, cancelado(p, m, r));
        });
        if (inicio.detalle() != null) {
            return inicio.detalle();
        }
        UUID reembolsoId = inicio.reembolso().reembolsoId();
        CobrosEnLinea.RespuestaReembolso respuesta = cobros().pedirReembolso(reembolsoId);
        return tx.execute(s -> {
            EsperaBloqueos.sinLimite(em);
            PedidoWeb p = delUsuario(ciclo.bloquear(id));
            return cancelado(p, m, cobros().cerrarReembolso(reembolsoId, respuesta));
        });
    }

    /** El reembolso de lo que queda del cobro de un pedido pagado; nulo si no hay nada que devolver. */
    private CobrosEnLinea.Reembolsado iniciarReembolso(PedidoWeb p, String motivo, String referencia) {
        // Antes de tocar el cobro: el de un pedido sin pagar puede estar cambiando, y quien lo cambia espera el pedido.
        // Un pedido pagado que ya se marcó LISTO también se devuelve: su dinero sigue cobrado.
        if (!p.pagoEnLinea || !p.estado().enCurso()) {
            return null;
        }
        sinReembolsoPendiente(p);
        if (!UsuarioActual.permisos().contains(REEMBOLSAR)) {
            throw ErrorNegocio.accesoDenegado("PERMISO_DENEGADO",
                    "Cancelar un pedido pagado reembolsa su cobro: requiere " + REEMBOLSAR);
        }
        CobrosEnLinea.CobroInfo cobro = cobros().cobro(Ciclo.referencia(p))
                .orElseThrow(() -> ErrorNegocio.regla("COBRO_NO_ENCONTRADO", "El pedido no tiene su cobro en línea"));
        return cobro.neto().signum() > 0
                ? cobros().iniciarReembolso(Ciclo.referencia(p), null, motivo, referencia) : null;
    }

    private PedidoDetalle cancelado(PedidoWeb p, String motivo, CobrosEnLinea.Reembolsado r) {
        if (r != null) {
            ciclo.evento(p, Ciclo.EV_REEMBOLSO, "Reembolso " + r.tipo() + " de " + r.monto().toPlainString()
                    + "; el cobro quedó " + r.estadoCobro());
        }
        ciclo.cancelar(p, motivo);
        return detalle(p);
    }

    /** 409 si el cobro del pedido tiene una devolución sin confirmar: el dinero pudo volver al cliente. */
    private void sinReembolsoPendiente(PedidoWeb p) {
        if (p.pagoEnLinea) {
            pagos.opcional().ifPresent(c -> c.exigirSinReembolsoPendiente(Ciclo.referencia(p)));
        }
    }

    private static final String REEMBOLSAR = "PAGOS_EN_LINEA:REEMBOLSAR";

    // ---------- Teléfonos bloqueados y rechazos ----------

    @Transactional(readOnly = true)
    public List<TelefonoVista> bloqueados() {
        return bloqueados.findAllByOrderByCreadoEnDesc().stream()
                .map(b -> new TelefonoVista(b.telefono, b.motivo, b.creadoEn)).toList();
    }

    @Transactional
    public TelefonoVista bloquear(String telefono, String motivo) {
        String tel = telefono == null ? null : telefono.trim();
        if (tel == null || !ConfiguracionServicio.WHATSAPP.matcher(tel).matches()) {
            throw ErrorNegocio.validacion("telefono", "El teléfono es +51 seguido de 9 dígitos que empieza con 9");
        }
        String m = motivo(motivo, "motivo");
        TelefonoBloqueado b = bloqueados.findById(tel).orElseGet(TelefonoBloqueado::new);
        b.telefono = tel;
        b.motivo = m;
        b.creadoPor = UsuarioActual.id().orElse(null);
        b.creadoEn = OffsetDateTime.now();
        bloqueados.save(b);
        return new TelefonoVista(b.telefono, b.motivo, b.creadoEn);
    }

    @Transactional
    public void desbloquear(String telefono) {
        if (!bloqueados.existsById(telefono)) throw ErrorNegocio.noEncontrado("El teléfono no está bloqueado");
        bloqueados.deleteById(telefono);
    }

    @Transactional(readOnly = true)
    public List<RechazoResumen> rechazos() {
        return rechazos.resumen(OffsetDateTime.now().minusHours(24)).stream()
                .map(f -> new RechazoResumen((String) f[0], ((Number) f[1]).longValue())).toList();
    }
}
