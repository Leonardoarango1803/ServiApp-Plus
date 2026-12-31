package pe.gestion.ventas.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import pe.gestion.almacenes.AlmacenesApi;
import pe.gestion.almacenes.AlmacenesApi.AlmacenInfo;
import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.catalogo.CatalogoApi.ProductoInfo;
import pe.gestion.compartido.api.CargosPersonal;
import pe.gestion.compartido.api.ComprobantesVenta;
import pe.gestion.compartido.api.Parametros;
import pe.gestion.compartido.api.PromocionesVenta;
import pe.gestion.compartido.api.MovimientosCuentas;
import pe.gestion.compartido.api.RegistroCaja;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.Cambios;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.inventario.InventarioApi;
import pe.gestion.inventario.InventarioApi.LineaSalida;
import pe.gestion.ventas.datos.Cliente;
import pe.gestion.ventas.datos.RepositoriosVentas.ClienteRepositorio;
import pe.gestion.ventas.datos.RepositoriosVentas.LineaVentaRepositorio;
import pe.gestion.ventas.datos.RepositoriosVentas.PagoVentaRepositorio;
import pe.gestion.ventas.datos.RepositoriosVentas.VentaRepositorio;
import pe.gestion.ventas.datos.Venta;
import pe.gestion.ventas.datos.VentaDetalle;
import pe.gestion.ventas.VentasApi;

/** Ventas detalladas: correlativo por sede, pagos mixtos, a cuenta, descuento de stock y anulación. */
@Service
public class VentasServicio {

    public record Linea(UUID productoId, BigDecimal cantidad, BigDecimal precioUnitario, BigDecimal descuento) {}

    public record Pago(String medioPago, BigDecimal monto, String referencia) {

        public Pago(String medioPago, BigDecimal monto) {
            this(medioPago, monto, null);
        }
    }

    /**
     * Venta detallada. {@code comprobante} es el comprobante pedido: BOLETA, FACTURA, NINGUNO o nulo (el de la forma de
     * emisión de la empresa).
     */
    public record Solicitud(UUID sedeId, UUID almacenId, UUID clienteId, ClientesServicio.Datos cliente,
                            List<Linea> lineas, List<Pago> pagos, UUID cajaId, UUID empleadoId,
                            boolean aplicarDescuentoPersonal, String cupon, String comprobante) {

        public Solicitud(UUID sedeId, UUID almacenId, UUID clienteId, ClientesServicio.Datos cliente,
                         List<Linea> lineas, List<Pago> pagos, UUID cajaId, UUID empleadoId,
                         boolean aplicarDescuentoPersonal, String cupon) {
            this(sedeId, almacenId, clienteId, cliente, lineas, pagos, cajaId, empleadoId, aplicarDescuentoPersonal,
                    cupon, null);
        }

        public Solicitud(UUID sedeId, UUID almacenId, UUID clienteId, ClientesServicio.Datos cliente,
                         List<Linea> lineas, List<Pago> pagos, UUID cajaId, UUID empleadoId,
                         boolean aplicarDescuentoPersonal) {
            this(sedeId, almacenId, clienteId, cliente, lineas, pagos, cajaId, empleadoId, aplicarDescuentoPersonal,
                    null);
        }
    }

    /** Comprobantes que se pueden pedir en una venta. */
    public static final List<String> COMPROBANTES = List.of(ComprobantesVenta.BOLETA, ComprobantesVenta.FACTURA,
            ComprobantesVenta.NINGUNO);

    /** Línea del cálculo previo: precio base del catálogo, la promoción aplicada y el origen del descuento. */
    public record LineaCalculo(UUID productoId, String productoCodigo, String productoNombre, BigDecimal cantidad,
                               BigDecimal precioBase, BigDecimal precioUnitario, BigDecimal descuento,
                               BigDecimal subtotal, String origenDescuento, UUID promocionId, String promocion) {}

    /** Bajar el precio de una línea a mano, con un descuento o con un precio menor al vigente. */
    private static final String PERMISO_DESCONTAR = "VENTAS:DESCONTAR";

    /** Resultado del cupón en el cálculo previo: si no es válido, el motivo y el descuento 0. */
    public record CuponCalculo(String codigo, boolean aplicado, String motivo, BigDecimal falta, BigDecimal descuento) {}

    /** {@code superaProximoPago} solo viene cuando es verdadero: lo cargado al sueldo pasa del próximo pago estimado. */
    public record Calculo(UUID sedeId, List<LineaCalculo> lineas, BigDecimal subtotal, BigDecimal descuento,
                          CuponCalculo cupon, BigDecimal descuentoCupon, BigDecimal total,
                          Boolean superaProximoPago) {}

    private record LineaCalculada(ProductoInfo producto, BigDecimal cantidad, BigDecimal precioBase,
                                  BigDecimal precioUnitario, BigDecimal descuento, BigDecimal subtotal, String origen,
                                  UUID promocionId, String promocion) {}

    private record Calculado(List<LineaCalculada> lineas, BigDecimal subtotal, BigDecimal descuento,
                             PromocionesVenta.CuponResultado cupon, BigDecimal descuentoCupon, BigDecimal total,
                             PromocionesVenta motor, List<PromocionesVenta.Linea> entradas,
                             PromocionesVenta.Resultado promociones) {}

    /** Línea de la venta; {@code id} es el que se indica al devolverla y {@code cantidadDevuelta} lo ya devuelto. */
    public record LineaVista(UUID productoId, String productoCodigo, String productoNombre, BigDecimal cantidad,
                             BigDecimal precioUnitario, BigDecimal descuento, BigDecimal subtotal,
                             String origenDescuento, UUID promocionId, String promocion, UUID id,
                             BigDecimal cantidadDevuelta) {}

    /** {@code superaProximoPago} solo viene al registrar la venta y cuando es verdadero. */
    public record VentaVista(UUID id, UUID sedeId, long numero, OffsetDateTime fechaHora, UUID clienteId,
                             UUID almacenId, BigDecimal subtotal, BigDecimal descuento, BigDecimal total, String estado,
                             String motivoAnulacion, UUID anuladaPor, OffsetDateTime anuladaEn, UUID movimientoId,
                             List<LineaVista> lineas, List<Pago> pagos, UUID empleadoId, boolean descuentoPersonal,
                             UUID cargoId, UUID cuponId, String cupon, BigDecimal descuentoCupon,
                             BigDecimal cargoEnvio, String origen, Long pedidoWebNumero, String canal,
                             String aviso, List<DevolucionesServicio.DevolucionVista> devoluciones,
                             Boolean superaProximoPago) {}

    /** Aviso al anular la venta de un pedido pagado en línea: el cobro no se reembolsa solo. */
    public static final String AVISO_REEMBOLSO_PENDIENTE =
            "La venta se pagó en línea: el cobro sigue aprobado y el reembolso se hace aparte, en los pagos en línea";

    public record Resultado(VentaVista venta, boolean repetida) {}

    @PersistenceContext
    private EntityManager em;

    private final VentaRepositorio ventas;
    private final LineaVentaRepositorio lineas;
    private final PagoVentaRepositorio pagos;
    private final ClienteRepositorio clientes;
    private final ClientesServicio clientesServicio;
    private final ModoVentas modo;
    private final SedeConsulta sedes;
    private final AlmacenesApi almacenes;
    private final CatalogoApi catalogo;
    private final InventarioApi inventario;
    private final ObjectProvider<RegistroCaja> caja;
    private final CuentasCobrarServicio cuentasCobrar;
    private final PersonalVentas personal;
    private final Parametros parametros;
    private final ObjectProvider<MovimientosCuentas> cuentasDinero;
    private final ObjectProvider<PromocionesVenta> promocionesVenta;
    private final RegistroAuditoria auditoria;
    private ObjectProvider<pe.gestion.compartido.api.PreciosConsulta> preciosSede;
    private ObjectProvider<ComprobantesVenta> comprobantes;
    private DevolucionesServicio devoluciones;

    @org.springframework.beans.factory.annotation.Autowired
    void setPreciosSede(ObjectProvider<pe.gestion.compartido.api.PreciosConsulta> preciosSede) {
        this.preciosSede = preciosSede;
    }

    @org.springframework.beans.factory.annotation.Autowired
    void setComprobantes(ObjectProvider<ComprobantesVenta> comprobantes, DevolucionesServicio devoluciones) {
        this.comprobantes = comprobantes;
        this.devoluciones = devoluciones;
    }

    VentasServicio(VentaRepositorio ventas, LineaVentaRepositorio lineas, PagoVentaRepositorio pagos,
                   ClienteRepositorio clientes, ClientesServicio clientesServicio, ModoVentas modo, SedeConsulta sedes,
                   AlmacenesApi almacenes, CatalogoApi catalogo, InventarioApi inventario,
                   ObjectProvider<RegistroCaja> caja, CuentasCobrarServicio cuentasCobrar, PersonalVentas personal,
                   Parametros parametros, ObjectProvider<MovimientosCuentas> cuentasDinero,
                   ObjectProvider<PromocionesVenta> promocionesVenta, RegistroAuditoria auditoria) {
        this.auditoria = auditoria;
        this.cuentasDinero = cuentasDinero;
        this.promocionesVenta = promocionesVenta;
        this.personal = personal;
        this.parametros = parametros;
        this.caja = caja;
        this.cuentasCobrar = cuentasCobrar;
        this.ventas = ventas;
        this.lineas = lineas;
        this.pagos = pagos;
        this.clientes = clientes;
        this.clientesServicio = clientesServicio;
        this.modo = modo;
        this.sedes = sedes;
        this.almacenes = almacenes;
        this.catalogo = catalogo;
        this.inventario = inventario;
    }

    private static BigDecimal dinero(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    /** Comprobante pedido normalizado: BOLETA, FACTURA, NINGUNO o nulo; otro valor es 400 en {@code comprobante}. */
    static String comprobantePedido(String comprobante) {
        if (comprobante == null || comprobante.isBlank()) {
            return null;
        }
        String c = comprobante.trim().toUpperCase(java.util.Locale.ROOT);
        if (!COMPROBANTES.contains(c)) {
            throw ErrorNegocio.validacion("comprobante", "El comprobante es BOLETA, FACTURA o NINGUNO");
        }
        return c;
    }

    /**
     * Avisa a facturación, si está, que la venta quedó confirmada con todo registrado (líneas, pagos, caja, stock y
     * documento por cobrar), en la misma transacción: si rechaza el comprobante pedido, la venta entera se revierte.
     */
    private void avisarConfirmada(Venta venta, String comprobante) {
        ComprobantesVenta cv = comprobantes == null ? null : comprobantes.getIfAvailable();
        if (cv != null) {
            em.flush();
            cv.alConfirmar(venta.getId(), comprobante);
        }
    }

    @Transactional
    public Resultado registrar(Solicitud s, String clave) {
        if (clave != null && !clave.isBlank()) {
            Optional<Venta> previa = ventas.findByIdempotencia(clave);
            if (previa.isPresent()) {
                // La clave usada en otra sede no muestra su venta
                sedes.resolver(previa.get().getSedeId());
                return new Resultado(vista(previa.get()), true);
            }
        }
        String comprobante = comprobantePedido(s.comprobante());
        UUID sede = sedes.resolverParaEscribir(s.sedeId());
        modo.exigirDetallado(sede);
        AlmacenInfo almacen = s.almacenId() != null
                ? almacenes.activoRequerido(s.almacenId(), "almacenId")
                : almacenes.tiendaDeSede(sede).orElseThrow(() -> ErrorNegocio.regla("SIN_ALMACEN_TIENDA",
                        "La sede no tiene un almacén de tienda activo; indique el almacén de la venta"));
        exigirDeSede(almacen, sede);
        Calculado c = calcular(sede, s);
        if (c.promociones() != null && !c.motor().cupoAlcanza(c.promociones())) {
            // Otra venta o pedido consumió el cupo de una oferta: con las promociones ya bloqueadas, se recalcula.
            c = calcular(sede, s);
        }
        if (c.cupon() != null && !c.cupon().valido()) {
            throw PromocionesVenta.cuponNoValido(c.cupon());
        }
        BigDecimal subtotal = c.subtotal();
        BigDecimal descuento = c.descuento();
        BigDecimal total = c.total();

        // Pagos
        Map<String, BigDecimal> mapaPagos = new LinkedHashMap<>();
        if (s.pagos() != null) {
            for (Pago p : s.pagos()) {
                mapaPagos.merge(p.medioPago(), p.monto() == null ? BigDecimal.ZERO : dinero(p.monto()), BigDecimal::add);
            }
        }
        modo.validarPagos(mapaPagos);
        modo.rechazarEnLinea(mapaPagos, "pagos");
        BigDecimal pagado = mapaPagos.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal aCuenta = mapaPagos.entrySet().stream().filter(e -> modo.esACuenta(e.getKey()))
                .map(Map.Entry::getValue).reduce(BigDecimal.ZERO, BigDecimal::add);
        boolean hayACuenta = mapaPagos.keySet().stream().anyMatch(modo::esACuenta);
        BigDecimal porPlanilla = mapaPagos.entrySet().stream().filter(e -> modo.esPlanilla(e.getKey()))
                .map(Map.Entry::getValue).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (porPlanilla.signum() > 0 && s.empleadoId() == null) {
            throw ErrorNegocio.validacion("empleadoId", "El descuento por planilla requiere indicar el empleado");
        }

        // Cliente
        Cliente cliente = null;
        if (s.clienteId() != null) {
            cliente = clientes.findById(s.clienteId())
                    .orElseThrow(() -> ErrorNegocio.validacion("clienteId", "Cliente no encontrado"));
        } else if (s.cliente() != null) {
            cliente = clientesServicio.obtenerOCrear(s.cliente());
        }
        if (hayACuenta && cliente == null) {
            throw ErrorNegocio.regla("CLIENTE_OBLIGATORIO", "Una venta con pago a cuenta requiere un cliente identificado");
        }
        if (pagado.compareTo(total) < 0) {
            BigDecimal pendiente = total.subtract(pagado);
            throw ErrorNegocio.regla("PAGO_INCOMPLETO", "Los pagos no cubren el total: saldo pendiente " + pendiente.toPlainString())
                    .con("saldoPendiente", pendiente);
        }
        if (pagado.compareTo(total) > 0) {
            throw ErrorNegocio.regla("PAGO_EXCEDE_TOTAL",
                    "Los pagos exceden el total en " + pagado.subtract(total).toPlainString() + "; registre el monto neto")
                    .con("exceso", pagado.subtract(total));
        }

        if (aCuenta.signum() > 0) {
            cuentasCobrar.bloquear(cliente);
            cuentasCobrar.verificarLimite(cliente, aCuenta);
        }

        long numero = siguienteNumero(sede);
        Venta venta;
        try {
            venta = ventas.saveAndFlush(new Venta(sede, numero, cliente == null ? null : cliente.getId(), almacen.id(),
                    subtotal, descuento, total, clave == null || clave.isBlank() ? null : clave));
        } catch (DataIntegrityViolationException e) {
            throw ErrorNegocio.conflicto("Ya se está procesando una venta con la misma clave de idempotencia");
        }
        venta.personal(s.empleadoId(), s.aplicarDescuentoPersonal());
        if (c.cupon() != null) {
            venta.cupon(c.cupon().cuponId(), c.cupon().codigo(), c.descuentoCupon());
        }
        Boolean superaProximoPago = null;
        if (porPlanilla.signum() > 0) {
            superaProximoPago = personal.superaProximoPago(s.empleadoId(), porPlanilla);
            venta.setCargoId(personal.disponible().registrarCargo(CargosPersonal.CONSUMO, s.empleadoId(), Fechas.hoy(),
                    porPlanilla, "Venta " + numero, "VENTA", venta.getId()));
        }
        List<LineaSalida> salida = new ArrayList<>();
        List<UUID> lineaIds = new ArrayList<>();
        for (LineaCalculada l : c.lineas()) {
            lineaIds.add(lineas.save(new VentaDetalle.Linea(venta.getId(), l.producto().id(), l.cantidad(),
                    l.precioUnitario(), l.descuento(), l.subtotal())
                    .origen(l.origen(), l.promocionId(), l.promocion())).getId());
            salida.add(new LineaSalida(l.producto().id(), l.cantidad()));
        }
        if (c.promociones() != null) {
            c.motor().registrarUso(venta.getId(), lineaIds, sede, venta.getFechaHora(), c.entradas(), c.promociones());
            if (!c.motor().consumirCupo(venta.getId().toString(), PromocionesVenta.CUPO_VENTA, c.promociones())) {
                throw new ErrorNegocio(org.springframework.http.HttpStatus.CONFLICT, "PRECIOS_CAMBIARON",
                        "El cupo de una oferta cambió; vuelva a calcular la venta");
            }
        }
        mapaPagos.forEach((medio, monto) -> pagos.save(new VentaDetalle.Pago(venta.getId(), medio, monto)));
        registrarEnCaja(sede, s.cajaId(), RegistroCaja.INGRESO, "VENTA", venta.getId(), "VENTA " + numero, mapaPagos);
        registrarEnCuentas(sede, venta.getId(), mapaPagos);

        try {
            venta.setMovimientoId(inventario.registrarSalidaVenta(almacen.id(), salida, Fechas.hoy(),
                    "VENTA " + numero));
        } catch (ErrorNegocio e) {
            if ("STOCK_INSUFICIENTE".equals(e.codigo()) && e.propiedades().get("productoId") instanceof UUID producto) {
                // Detalle solo de las sedes del usuario; de las demás, el total por sede.
                var lugares = inventario.lugaresConStock(producto);
                var otrasSedes = inventario.stockEnOtrasSedes(producto);
                java.util.List<String> partes = new java.util.ArrayList<>();
                lugares.forEach(x -> partes.add(x.cantidad().stripTrailingZeros().toPlainString() + " en " + x.almacen()
                        + (x.ubicacion() == null ? "" : ", " + x.ubicacion())));
                otrasSedes.forEach(x -> partes.add(x.cantidad().stripTrailingZeros().toPlainString() + " en la sede "
                        + x.sede()));
                String donde = partes.isEmpty() ? "no hay stock en otros almacenes"
                        : "hay stock en " + String.join("; ", partes);
                throw ErrorNegocio.regla("STOCK_INSUFICIENTE", e.getMessage() + "; " + donde)
                        .con("productoId", producto)
                        .con("disponible", e.propiedades().get("disponible"))
                        .con("lugaresConStock", lugares)
                        .con("otrasSedes", otrasSedes);
            }
            throw e;
        }
        if (aCuenta.signum() > 0) {
            cuentasCobrar.generar(cliente, venta, aCuenta);
        }
        avisarConfirmada(venta, comprobante);
        return new Resultado(vista(venta, null, superaProximoPago), false);
    }

    /** Cálculo previo de una venta detallada: líneas, promociones, cupón y totales, sin guardar nada. */
    @Transactional
    public Calculo calcular(Solicitud s) {
        UUID sede = sedes.resolver(s.sedeId());
        Calculado c = calcular(sede, s);
        CuponCalculo cupon = c.cupon() == null ? null : new CuponCalculo(c.cupon().codigo(), c.cupon().valido(),
                c.cupon().motivo(), c.cupon().falta(), c.descuentoCupon());
        return new Calculo(sede, c.lineas().stream().map(l -> new LineaCalculo(l.producto().id(), l.producto().codigo(),
                        l.producto().nombre(), l.cantidad(), l.precioBase(), l.precioUnitario(), l.descuento(),
                        l.subtotal(), l.origen(), l.promocionId(), l.promocion())).toList(),
                c.subtotal(), c.descuento(), cupon, c.descuentoCupon(), c.total(), superaProximoPago(s, c.total()));
    }

    /** Aviso del cálculo previo con un pago de planilla. Se compara hasta el total: un pago mayor no se registraría. */
    private Boolean superaProximoPago(Solicitud s, BigDecimal total) {
        if (s.empleadoId() == null || s.pagos() == null) {
            return null;
        }
        BigDecimal porPlanilla = s.pagos().stream()
                .filter(p -> p != null && p.monto() != null && p.medioPago() != null && modo.esPlanilla(p.medioPago()))
                .map(p -> dinero(p.monto())).reduce(BigDecimal.ZERO, BigDecimal::add).min(total);
        return porPlanilla.signum() > 0 ? personal.superaProximoPago(s.empleadoId(), porPlanilla) : null;
    }

    private static void exigirDescontar(String campo) {
        if (!UsuarioActual.permisos().contains(PERMISO_DESCONTAR)) {
            String mensaje = "No tiene permiso para bajar el precio a mano";
            throw ErrorNegocio.accesoDenegado("ACCESO_DENEGADO", mensaje)
                    .con("errores", List.of(Map.of("campo", campo, "mensaje", mensaje)));
        }
    }

    /**
     * Valida las líneas y calcula sus descuentos. Con el módulo PRECIOS, cada línea recibe la mejor promoción vigente
     * (o el descuento de personal si es mayor) y el cupón se evalúa sobre lo que queda; sin el módulo, un cupón se
     * rechaza con CUPONES_NO_DISPONIBLES.
     */
    private Calculado calcular(UUID sede, Solicitud s) {
        modo.exigirDetallado(sede);
        PromocionesVenta motor = promocionesVenta.getIfAvailable();
        if (motor != null && !motor.disponible()) {
            motor = null;
        }
        boolean conCupon = s.cupon() != null && !s.cupon().isBlank();
        if (conCupon && motor == null) {
            throw ErrorNegocio.regla(PromocionesVenta.CUPONES_NO_DISPONIBLES,
                    "Los cupones requieren el módulo de precios y promociones activo");
        }
        if (motor != null) {
            // Si la tarea programada se atrasa, la venta no usa un precio que ya debía cambiar.
            motor.aplicarPreciosProgramados(Fechas.hoy());
        }

        // Personal: el empleado debe estar activo; el descuento de personal es un porcentaje opcional por venta
        if (s.empleadoId() != null) {
            personal.disponible().verificarActivo(s.empleadoId(), "empleadoId");
        } else if (s.aplicarDescuentoPersonal()) {
            throw ErrorNegocio.validacion("empleadoId", "El descuento de personal requiere indicar el empleado");
        }
        BigDecimal porcentajePersonal = s.aplicarDescuentoPersonal()
                ? parametros.decimal(Parametros.DESCUENTO_PERSONAL, sede, BigDecimal.ZERO) : BigDecimal.ZERO;

        if (s.lineas() == null || s.lineas().isEmpty()) {
            throw ErrorNegocio.validacion("lineas", "La venta debe tener al menos una línea");
        }
        List<ProductoInfo> productos = new ArrayList<>();
        List<PromocionesVenta.Linea> entradas = new ArrayList<>();
        // Precio vigente en la sede: el propio de la sede si lo tiene y, si no, el precio base.
        pe.gestion.compartido.api.PreciosConsulta consulta = preciosSede == null ? null : preciosSede.getIfAvailable();
        java.util.Map<UUID, BigDecimal> deSede = consulta == null ? java.util.Map.of()
                : consulta.preciosDeSede(sede, s.lineas().stream().map(Linea::productoId)
                        .filter(java.util.Objects::nonNull).toList());
        for (int i = 0; i < s.lineas().size(); i++) {
            Linea l = s.lineas().get(i);
            String campo = "lineas[" + i + "]";
            ProductoInfo p = catalogo.activoRequerido(l.productoId(), campo + ".productoId");
            if (l.cantidad() == null || l.cantidad().signum() <= 0) {
                throw ErrorNegocio.validacion(campo + ".cantidad", "La cantidad debe ser mayor que cero");
            }
            BigDecimal precioSede = deSede.getOrDefault(p.id(), p.precio());
            BigDecimal precio = l.precioUnitario() == null ? precioSede : l.precioUnitario();
            if (precio.signum() < 0) {
                throw ErrorNegocio.validacion(campo + ".precioUnitario", "El precio no puede ser negativo");
            }
            if (precio.compareTo(precioSede) < 0) {
                exigirDescontar(campo + ".precioUnitario");
            }
            BigDecimal bruto = dinero(l.cantidad().multiply(precio));
            BigDecimal manual = l.descuento() == null ? null : dinero(l.descuento());
            if (manual != null && (manual.signum() < 0 || manual.compareTo(bruto) > 0)) {
                throw ErrorNegocio.validacion(campo + ".descuento", "El descuento debe estar entre 0 y el importe de la línea");
            }
            if (manual != null && manual.signum() > 0) {
                exigirDescontar(campo + ".descuento");
            }
            BigDecimal dePersonal = s.aplicarDescuentoPersonal()
                    ? dinero(bruto.multiply(porcentajePersonal).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP))
                    : null;
            productos.add(p);
            entradas.add(new PromocionesVenta.Linea(p.id(), l.cantidad(), precioSede, l.precioUnitario(), manual,
                    dePersonal));
        }

        PromocionesVenta.Resultado resultado = motor == null ? null
                : motor.calcular(sede, OffsetDateTime.now(), entradas, conCupon ? s.cupon() : null,
                        PromocionesVenta.MOSTRADOR);
        // Una línea cuya oferta alcanza solo algunas unidades (cupo o máximo por venta) se parte en dos.
        List<PromocionesVenta.Parte> partes = new ArrayList<>();
        if (resultado != null) {
            partes.addAll(PromocionesVenta.partir(entradas, resultado));
        } else {
            for (int i = 0; i < entradas.size(); i++) partes.add(new PromocionesVenta.Parte(i, entradas.get(i), null));
        }
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal descuento = BigDecimal.ZERO;
        List<LineaCalculada> calculadas = new ArrayList<>();
        for (PromocionesVenta.Parte parte : partes) {
            int i = parte.indice();
            PromocionesVenta.Linea e = parte.linea();
            BigDecimal precio = dinero(e.precioUnitario() == null ? e.precioBase() : e.precioUnitario());
            BigDecimal bruto = dinero(e.cantidad().multiply(e.precioUnitario() == null ? e.precioBase() : e.precioUnitario()));
            BigDecimal desc;
            String origen;
            UUID promocionId = null;
            String promocion = null;
            if (resultado != null) {
                PromocionesVenta.LineaResultado r = parte.resultado();
                desc = dinero(r.descuento());
                origen = r.origen();
                promocionId = r.promocionId();
                promocion = r.promocion();
            } else if (e.descuentoManual() != null) {
                desc = e.descuentoManual();
                origen = PromocionesVenta.ORIGEN_MANUAL;
            } else if (e.descuentoPersonal() != null) {
                desc = e.descuentoPersonal();
                origen = PromocionesVenta.ORIGEN_PERSONAL;
            } else {
                desc = dinero(BigDecimal.ZERO);
                origen = PromocionesVenta.ORIGEN_NINGUNO;
            }
            if (desc.signum() < 0 || desc.compareTo(bruto) > 0) {
                throw ErrorNegocio.validacion("lineas[" + i + "].descuento",
                        "El descuento debe estar entre 0 y el importe de la línea");
            }
            subtotal = subtotal.add(bruto);
            descuento = descuento.add(desc);
            calculadas.add(new LineaCalculada(productos.get(i), e.cantidad(), dinero(e.precioBase()), precio, desc,
                    bruto.subtract(desc), origen, promocionId, promocion));
        }
        PromocionesVenta.CuponResultado cupon = resultado == null ? null : resultado.cupon();
        BigDecimal descuentoCupon = cupon != null && cupon.valido() ? dinero(cupon.descuento()) : dinero(BigDecimal.ZERO);
        BigDecimal total = subtotal.subtract(descuento).subtract(descuentoCupon);
        return new Calculado(calculadas, subtotal, descuento, cupon, descuentoCupon, total, motor,
                partes.stream().map(PromocionesVenta.Parte::linea).toList(),
                resultado == null ? null : PromocionesVenta.alineado(partes, cupon));
    }

    /** Correlativo por sede: atómico y nunca reutilizado (la fila queda bloqueada hasta el fin de la transacción). */
    private long siguienteNumero(UUID sede) {
        Object valor = em.createNativeQuery("""
                        INSERT INTO secuencia (clave, valor) VALUES (:clave, 1)
                        ON CONFLICT (clave) DO UPDATE SET valor = secuencia.valor + 1
                        RETURNING valor""")
                .setParameter("clave", "VENTA:" + sede)
                .getSingleResult();
        return ((Number) valor).longValue();
    }

    /** Registra en caja los pagos con dinero (no "a cuenta") de una venta o de su anulación. */
    private void registrarEnCaja(UUID sede, UUID cajaId, String tipo, String origen, UUID referencia, String motivo,
                                 Map<String, BigDecimal> mapaPagos) {
        RegistroCaja registro = caja.getIfAvailable();
        if (registro == null) {
            return;
        }
        // Ni lo vendido a cuenta ni lo pagado en línea pasan por la caja.
        List<RegistroCaja.Pago> conDinero = mapaPagos.entrySet().stream()
                .filter(e -> !modo.esACuenta(e.getKey()) && !modo.esEnLinea(e.getKey()) && e.getValue().signum() > 0)
                .map(e -> new RegistroCaja.Pago(e.getKey(), e.getValue())).toList();
        if (!conDinero.isEmpty()) {
            registro.registrar(new RegistroCaja.Operacion(sede, cajaId, tipo, origen, referencia, motivo, conDinero));
        }
    }

    /** Los pagos con medios asociados a cuentas de dinero entran a su cuenta (módulo FINANZAS). */
    private void registrarEnCuentas(UUID sede, UUID venta, Map<String, BigDecimal> mapaPagos) {
        MovimientosCuentas finanzas = cuentasDinero.getIfAvailable();
        if (finanzas == null) {
            return;
        }
        finanzas.entradas(sede, Fechas.hoy(), "VENTA", venta, mapaPagos.entrySet().stream()
                .map(e -> new MovimientosCuentas.Pago(e.getKey(), e.getValue())).toList());
    }

    @Transactional
    public VentaVista anular(UUID id, String motivo) {
        return anular(id, motivo, null);
    }

    /**
     * Anula la venta revirtiendo stock, caja, cuentas, finanzas y promociones. Si tuvo devoluciones parciales, solo
     * revierte lo que queda: el stock no devuelto vuelve con un ingreso, la caja devuelve lo pagado menos lo ya
     * reembolsado en efectivo y el documento por cobrar se anula con su saldo. Al final avisa a facturación.
     */
    @Transactional
    public VentaVista anular(UUID id, String motivo, UUID cajaId) {
        if (motivo == null || motivo.isBlank()) {
            throw ErrorNegocio.validacion("motivo", "El motivo de anulación es obligatorio");
        }
        Venta v = ventas.bloquear(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Venta no encontrada"));
        // Cambio completar-filtros-por-sede: como la devolución, anular exige acceso a la sede de la venta (403) antes
        // de revertir nada.
        sedes.resolverParaEscribir(v.getSedeId());
        if (Venta.ANULADA.equals(v.getEstado())) {
            throw ErrorNegocio.conflicto("La venta ya está anulada");
        }
        if (Venta.DEVUELTA.equals(v.getEstado())) {
            throw ErrorNegocio.conflicto("La venta ya se devolvió por completo: no queda nada que anular");
        }
        List<pe.gestion.ventas.datos.VentaDevolucion> devueltas = devoluciones.deVenta(v.getId());
        // Un consumo del personal ya descontado en planilla impide anular la venta (CONSUMO_DESCONTADO).
        if (v.getCargoId() != null) {
            personal.disponible().anularCargo(v.getCargoId());
        }
        // El documento por cobrar se anula primero: con cobros vigentes la venta no se puede anular.
        cuentasCobrar.anularDeVenta(v);
        // Mismo orden que la venta (cliente, caja, cuentas y productos) para que no se bloqueen entre sí.
        Map<String, BigDecimal> pagados = new LinkedHashMap<>();
        pagos.findByVentaId(v.getId()).forEach(p -> pagados.merge(p.getMedioPago(), p.getMonto(), BigDecimal::add));
        BigDecimal yaReembolsado = devueltas.stream().map(pe.gestion.ventas.datos.VentaDevolucion::getEfectivo)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        Map<String, BigDecimal> resto = menosReembolsado(pagados, yaReembolsado);
        registrarEnCaja(v.getSedeId(), cajaId, RegistroCaja.EGRESO, "ANULACION_VENTA", v.getId(),
                "Anulación de la venta " + v.getNumero() + ": " + motivo, resto);
        MovimientosCuentas finanzas = cuentasDinero.getIfAvailable();
        if (finanzas != null) {
            String texto = "Anulación de la venta " + v.getNumero() + ": " + motivo;
            if (yaReembolsado.signum() > 0) {
                // Lo reembolsado en efectivo ya salió de la caja: cada cuenta revierte solo lo que queda de su medio.
                finanzas.revertir("VENTA", v.getId(), "ANULACION_VENTA", texto, resto);
            } else {
                finanzas.revertir("VENTA", v.getId(), "ANULACION_VENTA", texto);
            }
        }
        if (devueltas.isEmpty()) {
            if (v.getMovimientoId() != null) {
                inventario.revertir(v.getMovimientoId(), "Anulación de la venta " + v.getNumero() + ": " + motivo);
            }
        } else {
            devolverRestoAlStock(v, motivo);
        }
        PromocionesVenta promociones = promocionesVenta.getIfAvailable();
        if (promociones != null) {
            promociones.liberar(v.getId());
        }
        boolean enLinea = pagados.keySet().stream().anyMatch(modo::esEnLinea);
        String estadoAntes = v.getEstado();
        v.anular(motivo, UsuarioActual.id().orElse(null));
        Venta anulada = ventas.saveAndFlush(v);
        auditoria.accion(Accion.de(Modulos.VENTAS, "VENTAS.VENTA_ANULADA", "VENTA", anulada.getId())
                .sede(anulada.getSedeId())
                .cambios(Cambios.nuevos().de("estado", estadoAntes, anulada.getEstado()))
                .detalle("numero", anulada.getNumero())
                .detalle("motivo", motivo.trim())
                .detalle("total", anulada.getTotal())
                .detalle("pagos", pagados.isEmpty() ? null : pagados)
                .detalle("cajaId", cajaId));
        ComprobantesVenta cv = comprobantes == null ? null : comprobantes.getIfAvailable();
        if (cv != null) {
            cv.alAnular(anulada.getId());
        }
        return vista(anulada, enLinea ? AVISO_REEMBOLSO_PENDIENTE : null);
    }

    /** El stock de una venta sale de un almacén de su sede: sacarlo de otra sede es un traslado. */
    private static void exigirDeSede(AlmacenInfo almacen, UUID sede) {
        if (!sede.equals(almacen.sedeId())) {
            throw ErrorNegocio.validacion("almacenId", "El almacén no pertenece a la sede de la venta");
        }
    }

    /** Anulación tras devoluciones parciales: lo que no se devolvió vuelve al almacén de la venta. */
    private void devolverRestoAlStock(Venta v, String motivo) {
        List<VentaDetalle.Linea> ls = lineas.findByVentaIdOrderByIdAsc(v.getId());
        Map<UUID, DevolucionesServicio.Devuelto> devuelto = devoluciones.devueltoPorLinea(ls);
        Map<UUID, BigDecimal> resto = new LinkedHashMap<>();
        for (VentaDetalle.Linea l : ls) {
            BigDecimal queda = l.getCantidad().subtract(devuelto.getOrDefault(l.getId(),
                    DevolucionesServicio.Devuelto.NADA).cantidad());
            if (queda.signum() > 0) {
                resto.merge(l.getProductoId(), queda, BigDecimal::add);
            }
        }
        if (resto.isEmpty() || v.getMovimientoId() == null) {
            return;
        }
        Map<UUID, BigDecimal> costos = inventario.costosDeSalida(List.of(v.getMovimientoId()))
                .getOrDefault(v.getMovimientoId(), Map.of());
        Map<UUID, BigDecimal> vendidas = new HashMap<>();
        ls.forEach(l -> vendidas.merge(l.getProductoId(), l.getCantidad(), BigDecimal::add));
        List<InventarioApi.LineaIngreso> ingreso = new ArrayList<>();
        resto.forEach((producto, cantidad) -> {
            BigDecimal costo = costos.get(producto);
            BigDecimal vendida = vendidas.get(producto);
            ingreso.add(new InventarioApi.LineaIngreso(producto, cantidad, costo == null || vendida == null
                    || vendida.signum() == 0 ? null : costo.abs().divide(vendida, 6, RoundingMode.HALF_UP)));
        });
        inventario.registrarDevolucionVenta(v.getAlmacenId(), ingreso, Fechas.hoy(),
                "ANULACION VENTA " + v.getNumero() + ": " + motivo);
    }

    /**
     * Pagos de la venta menos lo ya reembolsado en efectivo por devoluciones: se descuenta primero del efectivo y,
     * si no alcanza, de los demás medios en su orden.
     */
    private Map<String, BigDecimal> menosReembolsado(Map<String, BigDecimal> pagados, BigDecimal reembolsado) {
        if (reembolsado.signum() <= 0) {
            return pagados;
        }
        Map<String, BigDecimal> resto = new LinkedHashMap<>(pagados);
        BigDecimal falta = reembolsado;
        List<String> orden = new ArrayList<>();
        pagados.keySet().stream().filter(modo::esEfectivo).forEach(orden::add);
        pagados.keySet().stream().filter(m -> !modo.esEfectivo(m) && !modo.esACuenta(m) && !modo.esEnLinea(m))
                .forEach(orden::add);
        for (String medio : orden) {
            if (falta.signum() <= 0) break;
            BigDecimal parte = resto.get(medio).min(falta);
            resto.put(medio, resto.get(medio).subtract(parte));
            falta = falta.subtract(parte);
        }
        return resto;
    }

    @Transactional(readOnly = true)
    public VentaVista consultar(UUID id) {
        // Una venta de otra sede responde como si no existiera (cambio completar-filtros-por-sede).
        return vista(ventas.findById(id).filter(v -> sedes.visible(v.getSedeId()))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Venta no encontrada")));
    }

    VentaVista vista(Venta v) {
        return vista(v, null);
    }

    VentaVista vista(Venta v, String aviso) {
        return vista(v, aviso, null);
    }

    private VentaVista vista(Venta v, String aviso, Boolean superaProximoPago) {
        List<VentaDetalle.Linea> ls = lineas.findByVentaId(v.getId());
        Map<UUID, ProductoInfo> productos = catalogo.productos(ls.stream().map(VentaDetalle.Linea::getProductoId).toList());
        Map<UUID, DevolucionesServicio.Devuelto> devuelto = devoluciones.devueltoPorLinea(ls);
        return new VentaVista(v.getId(), v.getSedeId(), v.getNumero(), v.getFechaHora(), v.getClienteId(),
                v.getAlmacenId(), v.getSubtotal(), v.getDescuento(), v.getTotal(), v.getEstado(), v.getMotivoAnulacion(),
                v.getAnuladaPor(), v.getAnuladaEn(), v.getMovimientoId(),
                ls.stream().map(l -> {
                    ProductoInfo p = productos.get(l.getProductoId());
                    return new LineaVista(l.getProductoId(), p == null ? null : p.codigo(), p == null ? null : p.nombre(),
                            l.getCantidad(), l.getPrecioUnitario(), l.getDescuento(), l.getSubtotal(),
                            l.getOrigenDescuento(), l.getPromocionId(), l.getPromocionNombre(), l.getId(),
                            devuelto.getOrDefault(l.getId(), DevolucionesServicio.Devuelto.NADA).cantidad());
                }).toList(),
                pagos.findByVentaId(v.getId()).stream()
                        .map(p -> new Pago(p.getMedioPago(), p.getMonto(), p.getReferencia())).toList(),
                v.getEmpleadoId(), v.isDescuentoPersonal(), v.getCargoId(), v.getCuponId(), v.getCuponCodigo(),
                v.getDescuentoCupon(), v.getCargoEnvio(), v.getOrigen(), v.getPedidoWebNumero(), v.getCanal(), aviso,
                devoluciones.vistas(v), superaProximoPago);
    }

    /**
     * Venta que entrega un pedido de la tienda web, con los precios, descuentos y cupón congelados en el pedido: no
     * recalcula nada. El cargo de envío entra al total pero no a las líneas. Saca el stock, libera la reserva del
     * pedido y pasa a la venta el uso del cupón, todo en la transacción del que llama. Idempotente por el pedido.
     */
    @Transactional
    public VentaVista registrarDePedido(VentasApi.PedidoVenta p) {
        String clave = "PEDIDO-WEB:" + p.pedidoRef();
        Optional<Venta> previa = ventas.findByIdempotencia(clave);
        if (previa.isPresent()) {
            return vista(previa.get());
        }
        String comprobante = comprobantePedido(p.comprobante());
        UUID sede = sedes.resolverParaEscribir(p.sedeId());
        modo.exigirDetallado(sede);
        AlmacenInfo almacen = almacenes.activoRequerido(p.almacenId(), "almacenId");
        exigirDeSede(almacen, sede);
        if (p.lineas() == null || p.lineas().isEmpty()) {
            throw ErrorNegocio.validacion("lineas", "El pedido no tiene líneas");
        }
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal descuento = BigDecimal.ZERO;
        for (VentasApi.LineaPedido l : p.lineas()) {
            catalogo.activoRequerido(l.productoId(), "lineas.productoId");
            subtotal = subtotal.add(dinero(l.cantidad().multiply(l.precioUnitario())));
            descuento = descuento.add(dinero(l.descuento()));
        }
        BigDecimal descuentoCupon = p.descuentoCupon() == null ? BigDecimal.ZERO : dinero(p.descuentoCupon());
        BigDecimal envio = p.cargoEnvio() == null ? BigDecimal.ZERO : dinero(p.cargoEnvio());
        BigDecimal total = subtotal.subtract(descuento).subtract(descuentoCupon).add(envio);

        Map<String, BigDecimal> mapaPagos = new LinkedHashMap<>();
        Map<String, String> referencias = new HashMap<>();
        for (VentasApi.PagoPedido pg : p.pagos() == null ? List.<VentasApi.PagoPedido>of() : p.pagos()) {
            mapaPagos.merge(pg.medioPago(), pg.monto() == null ? BigDecimal.ZERO : dinero(pg.monto()), BigDecimal::add);
            if (pg.referencia() != null) {
                String otra = referencias.putIfAbsent(pg.medioPago(), pg.referencia());
                if (otra != null && !otra.equals(pg.referencia())) {
                    throw ErrorNegocio.validacion("pagos", "Un medio de pago lleva una sola referencia");
                }
            }
        }
        modo.validarPagos(mapaPagos);
        for (String medio : mapaPagos.keySet()) {
            if (modo.esEnLinea(medio) && referencias.get(medio) == null) {
                throw ErrorNegocio.validacion("pagos", "El medio " + medio
                        + " solo entra con la referencia del cobro de un pedido pagado en línea");
            }
        }
        if (mapaPagos.keySet().stream().anyMatch(m -> modo.esACuenta(m) || modo.esPlanilla(m))) {
            throw ErrorNegocio.regla("MEDIO_NO_PERMITIDO",
                    "Un pedido web no se puede cobrar a cuenta ni por planilla");
        }
        BigDecimal pagado = mapaPagos.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (pagado.compareTo(total) != 0) {
            throw ErrorNegocio.regla(pagado.compareTo(total) < 0 ? "PAGO_INCOMPLETO" : "PAGO_EXCEDE_TOTAL",
                    "Los pagos deben sumar el total del pedido: " + total.toPlainString()).con("total", total);
        }

        // Cliente del comprobante del pedido (por ejemplo, la empresa con RUC a la que se factura).
        Cliente cliente = p.cliente() == null ? null : clientesServicio.obtenerOCrear(new ClientesServicio.Datos(
                p.cliente().tipoDocumento(), p.cliente().numeroDocumento(), p.cliente().nombre(), null));

        long numero = siguienteNumero(sede);
        Venta venta;
        try {
            venta = ventas.saveAndFlush(new Venta(sede, numero, cliente == null ? null : cliente.getId(), almacen.id(),
                    subtotal, descuento, total, clave));
        } catch (DataIntegrityViolationException e) {
            throw ErrorNegocio.conflicto("Ya se está entregando este pedido");
        }
        venta.dePedidoWeb(p.pedidoNumero(), envio,
                PromocionesVenta.CANALES.contains(p.canal()) ? p.canal() : PromocionesVenta.WEB);
        if (p.cuponId() != null) {
            venta.cupon(p.cuponId(), p.cupon(), descuentoCupon);
        }
        List<LineaSalida> salida = new ArrayList<>();
        List<UUID> lineaIds = new ArrayList<>();
        List<PromocionesVenta.Linea> entradas = new ArrayList<>();
        List<PromocionesVenta.LineaResultado> resultados = new ArrayList<>();
        for (VentasApi.LineaPedido l : p.lineas()) {
            BigDecimal sub = dinero(l.cantidad().multiply(l.precioUnitario())).subtract(dinero(l.descuento()));
            lineaIds.add(lineas.save(new VentaDetalle.Linea(venta.getId(), l.productoId(), l.cantidad(),
                    l.precioUnitario(), dinero(l.descuento()), sub)
                    .origen(l.origen(), l.promocionId(), l.promocion())).getId());
            salida.add(new LineaSalida(l.productoId(), l.cantidad()));
            entradas.add(new PromocionesVenta.Linea(l.productoId(), l.cantidad(), l.precioBase(), l.precioUnitario(),
                    null, null));
            resultados.add(new PromocionesVenta.LineaResultado(dinero(l.descuento()), l.promocionId(), l.promocion(),
                    l.origen()));
        }
        PromocionesVenta motor = promocionesVenta.getIfAvailable();
        if (motor != null) {
            motor.registrarUso(venta.getId(), lineaIds, sede, venta.getFechaHora(), entradas,
                    new PromocionesVenta.Resultado(resultados, null));
            motor.pasarUsoAVenta(p.pedidoRef(), venta.getId(), venta.getFechaHora());
            motor.pasarCupoAVenta(p.pedidoRef(), venta.getId());
        }
        mapaPagos.forEach((medio, monto) -> pagos.save(new VentaDetalle.Pago(venta.getId(), medio, monto,
                referencias.get(medio))));
        String motivo = "VENTA " + numero + " (pedido " + String.format("WEB-%06d", p.pedidoNumero()) + ")";
        registrarEnCaja(sede, p.cajaId(), RegistroCaja.INGRESO, "VENTA", venta.getId(), motivo, mapaPagos);
        registrarEnCuentas(sede, venta.getId(), mapaPagos);
        try {
            venta.setMovimientoId(inventario.registrarSalidaVenta(almacen.id(), salida, Fechas.hoy(),
                    "VENTA " + numero));
        } catch (ErrorNegocio e) {
            if ("STOCK_INSUFICIENTE".equals(e.codigo())) {
                throw ErrorNegocio.regla("SIN_STOCK", "No hay stock para entregar el pedido: " + e.getMessage())
                        .con("productoId", e.propiedades().get("productoId"))
                        .con("disponible", e.propiedades().get("disponible"));
            }
            throw e;
        }
        inventario.liberarReserva(p.pedidoRef());
        avisarConfirmada(venta, comprobante);
        return vista(venta);
    }
}
