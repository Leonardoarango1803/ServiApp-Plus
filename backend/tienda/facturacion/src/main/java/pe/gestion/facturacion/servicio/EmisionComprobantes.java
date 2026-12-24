package pe.gestion.facturacion.servicio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.ListasValores;
import pe.gestion.compartido.api.Parametros;
import pe.gestion.compartido.api.RegimenesTributarios;
import pe.gestion.compartido.api.VentasComprobante;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.facturacion.datos.Comprobante;
import pe.gestion.facturacion.datos.ComprobanteCuota;
import pe.gestion.facturacion.datos.ComprobanteEvento;
import pe.gestion.facturacion.datos.ComprobanteLinea;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.ComprobanteCuotaRepositorio;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.ComprobanteEventoRepositorio;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.ComprobanteLineaRepositorio;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.ComprobanteRepositorio;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.VentaPorEmitirRepositorio;
import pe.gestion.facturacion.datos.SerieComprobante;
import pe.gestion.facturacion.datos.VentaPorEmitir;
import pe.gestion.facturacion.servicio.CuentasFacturacionServicio.CuentaActiva;

/**
 * Núcleo de la emisión de boletas y facturas (D1, D2, D3), común a la venta, a la emisión posterior desde una venta y
 * a la emisión manual. Corre en la transacción de quien lo llama y no llama al proveedor:
 * <ol>
 *   <li>valida las reglas del comprobante ({@link #validarReglas}): 422 {@code CLIENTE_SIN_RUC},
 *   {@code COMPRADOR_REQUERIDO} o {@code FACTURA_NO_PERMITIDA};</li>
 *   <li>sin cuenta para emitir (o sin la clave de cifrado) devuelve el faltante {@code SIN_CUENTA}; sin serie activa del
 *   tipo o sin código de establecimiento en la sede, {@code SIN_SERIE};</li>
 *   <li>bloquea la serie ({@code SELECT … FOR UPDATE}), toma el número, calcula los importes con la {@code TASA_IGV}
 *   de la sede ({@link CalculoComprobante}) y guarda el comprobante PENDIENTE con sus líneas, cuotas y el evento
 *   EMISION, marcado de prueba si la cuenta lo es;</li>
 *   <li>publica {@link ComprobanteEmitido}: el primer envío ocurre después del commit.</li>
 * </ol>
 * También mantiene la lista de ventas por emitir y da el plazo de envío.
 */
@Service
public class EmisionComprobantes {

    /** Una boleta de más de este total exige un comprador identificado. */
    public static final BigDecimal TOPE_BOLETA_SIN_COMPRADOR = new BigDecimal("700.00");
    public static final BigDecimal TASA_IGV_DEFECTO = new BigDecimal("0.18");
    public static final int PLAZO_ENVIO_DEFECTO = 3;
    /** Unidad SUNAT de bienes por defecto y la de servicios (catálogo 03). */
    public static final String UNIDAD_BIENES = "NIU";
    public static final String UNIDAD_SERVICIO = "ZZ";
    private static final Pattern RUC = Pattern.compile("^[0-9]{11}$");
    private static final Pattern CODIGO_SUNAT = Pattern.compile("^[A-Z0-9]{2,3}$");

    /**
     * Cliente del comprobante con su tipo de documento SUNAT (catálogo 06): 0 sin documento, 1 DNI, 4 carné de
     * extranjería, 6 RUC, 7 pasaporte. {@code id} es el cliente de ventas, si lo hay.
     */
    public record Cliente(UUID id, String tipoSunat, String numeroDocumento, String nombre) {

        public static Cliente varios() {
            return new Cliente(null, Comprobante.SIN_DOCUMENTO, null, Comprobante.CLIENTES_VARIOS);
        }

        /** Tiene un documento de identidad (DNI, RUC, carné o pasaporte) con su número. */
        public boolean identificado() {
            return !Comprobante.SIN_DOCUMENTO.equals(tipoSunat) && numeroDocumento != null
                    && !numeroDocumento.isBlank();
        }

        public boolean conRuc() {
            return "6".equals(tipoSunat) && numeroDocumento != null && RUC.matcher(numeroDocumento).matches();
        }
    }

    /**
     * Pedido de emisión de una boleta o factura: origen VENTA o MANUAL, la venta y su número (si la hay), la fecha de
     * emisión, el cliente, las líneas con su importe final y, si se conoce, el total que deben sumar (el de la venta).
     * {@code aCuenta} y {@code vencimientoCuenta} dan la forma de pago de una factura al crédito.
     */
    public record Solicitud(UUID sedeId, String tipo, String origen, UUID ventaId, LocalDate fechaEmision,
                            Cliente cliente, List<CalculoComprobante.Entrada> lineas, BigDecimal totalEsperado,
                            BigDecimal aCuenta, LocalDate vencimientoCuenta) {}

    /** Resultado: el comprobante emitido o, si falta la cuenta o la serie, el motivo (SIN_CUENTA o SIN_SERIE). */
    public record Emision(Comprobante comprobante, String faltante) {
        public boolean emitido() {
            return comprobante != null;
        }
    }

    private final ComprobanteRepositorio comprobantes;
    private final ComprobanteLineaRepositorio lineas;
    private final ComprobanteCuotaRepositorio cuotas;
    private final ComprobanteEventoRepositorio eventos;
    private final VentaPorEmitirRepositorio porEmitir;
    private final CuentasFacturacionServicio cuentas;
    private final SeriesFacturacionServicio series;
    private final Parametros parametros;
    private final ListasValores listas;
    private final ObjectProvider<RegimenesTributarios> regimenes;
    private final ApplicationEventPublisher eventosSpring;
    private final VentasComprobante ventas;

    EmisionComprobantes(ComprobanteRepositorio comprobantes, ComprobanteLineaRepositorio lineas,
                        ComprobanteCuotaRepositorio cuotas, ComprobanteEventoRepositorio eventos,
                        VentaPorEmitirRepositorio porEmitir, CuentasFacturacionServicio cuentas,
                        SeriesFacturacionServicio series, Parametros parametros, ListasValores listas,
                        ObjectProvider<RegimenesTributarios> regimenes, ApplicationEventPublisher eventosSpring,
                        VentasComprobante ventas) {
        this.comprobantes = comprobantes;
        this.lineas = lineas;
        this.cuotas = cuotas;
        this.eventos = eventos;
        this.porEmitir = porEmitir;
        this.cuentas = cuentas;
        this.series = series;
        this.parametros = parametros;
        this.listas = listas;
        this.regimenes = regimenes;
        this.eventosSpring = eventosSpring;
        this.ventas = ventas;
    }

    // ---------- Reglas ----------

    /**
     * Reglas del comprobante pedido: una factura exige un cliente con RUC de 11 dígitos (422 {@code CLIENTE_SIN_RUC})
     * y que la empresa no esté en el NRUS en la fecha (422 {@code FACTURA_NO_PERMITIDA}; sin régimen configurado se
     * permite); una boleta de más de S/ 700.00 exige un cliente identificado (422 {@code COMPRADOR_REQUERIDO}).
     */
    public void validarReglas(String tipo, Cliente cliente, BigDecimal total, LocalDate fecha) {
        Cliente c = cliente == null ? Cliente.varios() : cliente;
        if (Comprobante.FACTURA.equals(tipo)) {
            if (!c.conRuc()) {
                throw ErrorNegocio.regla("CLIENTE_SIN_RUC",
                        "Una factura requiere un cliente con RUC válido de 11 dígitos");
            }
            RegimenesTributarios r = regimenes.getIfAvailable();
            Optional<String> regimen = r == null ? Optional.empty() : r.vigente(fecha);
            if (regimen.filter(RegimenesTributarios.NRUS::equals).isPresent()) {
                throw ErrorNegocio.regla("FACTURA_NO_PERMITIDA",
                        "La empresa está en el Nuevo RUS en esa fecha: no puede emitir facturas, solo boletas");
            }
        } else if (total != null && total.compareTo(TOPE_BOLETA_SIN_COMPRADOR) > 0 && !c.identificado()) {
            throw ErrorNegocio.regla("COMPRADOR_REQUERIDO", "Una boleta de más de S/ 700.00 requiere identificar al "
                    + "comprador con su DNI, RUC u otro documento");
        }
    }

    // ---------- Emisión ----------

    /**
     * Valida las reglas y, si la empresa tiene cuenta y la sede serie y código de establecimiento, numera y guarda el
     * comprobante PENDIENTE; si no, devuelve el faltante sin guardar nada. Debe correr en la transacción que confirma
     * la operación: la serie queda bloqueada hasta su fin y, si se revierte, el número se reutiliza.
     */
    @Transactional
    public Emision emitir(Solicitud s) {
        validarReglas(s.tipo(), s.cliente(), totalDe(s.lineas()), s.fechaEmision());
        Optional<CuentaActiva> cuenta = cuentas.cuentaParaEmitir();
        if (cuenta.isEmpty()) {
            return new Emision(null, VentaPorEmitir.SIN_CUENTA);
        }
        if (series.codigoEstablecimiento(s.sedeId()).isEmpty()) {
            return new Emision(null, VentaPorEmitir.SIN_SERIE);
        }
        Optional<SerieComprobante> serie = series.serieActivaBloqueada(s.sedeId(), s.tipo());
        if (serie.isEmpty()) {
            return new Emision(null, VentaPorEmitir.SIN_SERIE);
        }
        long numero = series.tomarNumero(serie.get());
        BigDecimal tasa = parametros.decimal(Parametros.TASA_IGV, s.sedeId(), TASA_IGV_DEFECTO);
        CalculoComprobante.Resultado calculo = CalculoComprobante.calcular(s.lineas(), tasa);
        if (s.totalEsperado() != null && calculo.total().compareTo(s.totalEsperado()) != 0) {
            throw new IllegalStateException("El total del comprobante (" + calculo.total()
                    + ") no cuadra con el de la operación (" + s.totalEsperado() + ")");
        }
        CalculoComprobante.FormaPago pago = CalculoComprobante.formaPago(s.tipo(), calculo.total(), s.aCuenta(),
                s.vencimientoCuenta(), s.fechaEmision());
        Cliente cliente = s.cliente() == null ? Cliente.varios() : s.cliente();
        UUID usuario = UsuarioActual.id().orElse(null);

        Comprobante c = new Comprobante();
        c.tipo = s.tipo();
        c.tipoSunat = Comprobante.tipoSunat(s.tipo());
        c.serie = serie.get().serie;
        c.numero = numero;
        c.sedeId = s.sedeId();
        c.origen = s.origen();
        c.ventaId = s.ventaId();
        c.fechaEmision = s.fechaEmision();
        c.clienteId = cliente.id();
        c.clienteTipoDocumento = cliente.tipoSunat();
        c.clienteNumeroDocumento = cliente.identificado() ? cliente.numeroDocumento() : null;
        c.clienteNombre = recortar(cliente.nombre() == null || cliente.nombre().isBlank()
                ? Comprobante.CLIENTES_VARIOS : cliente.nombre().trim(), 200);
        c.tasaIgv = tasa;
        c.gravadas = calculo.gravadas();
        c.exoneradas = calculo.exoneradas();
        c.inafectas = calculo.inafectas();
        c.igv = calculo.igv();
        c.total = calculo.total();
        c.formaPago = pago.forma();
        c.montoPendiente = pago.montoPendiente();
        c.estado = Comprobante.PENDIENTE;
        c.prueba = cuenta.get().prueba();
        c.cuentaId = cuenta.get().id();
        c.proveedor = cuenta.get().proveedor();
        c.creadoPor = usuario;
        comprobantes.saveAndFlush(c);
        guardarLineas(c, calculo);
        for (CalculoComprobante.Cuota q : pago.cuotas()) {
            ComprobanteCuota cuota = new ComprobanteCuota();
            cuota.comprobanteId = c.id;
            cuota.numero = q.numero();
            cuota.monto = q.monto();
            cuota.vencimiento = q.vencimiento();
            cuotas.save(cuota);
        }
        eventos.save(ComprobanteEvento.de(c, ComprobanteEvento.EMISION, null, null,
                c.tipoLegible() + " " + c.numeroCompleto() + " emitida por " + c.total
                        + (c.prueba ? " (de prueba)" : ""), usuario));
        if (c.ventaId != null) {
            porEmitir.findById(c.ventaId).ifPresent(porEmitir::delete);
        }
        publicarEmitido(c.id);
        return new Emision(c, null);
    }

    /** Guarda las líneas calculadas del comprobante, en su orden. */
    public void guardarLineas(Comprobante c, CalculoComprobante.Resultado calculo) {
        for (CalculoComprobante.Linea l : calculo.lineas()) {
            ComprobanteLinea n = new ComprobanteLinea();
            n.comprobanteId = c.id;
            n.orden = l.orden();
            n.ventaLineaId = l.entrada().ventaLineaId();
            n.productoId = l.entrada().productoId();
            n.codigo = recortar(l.entrada().codigo(), 60);
            n.descripcion = recortar(l.entrada().descripcion() == null || l.entrada().descripcion().isBlank()
                    ? "Producto" : l.entrada().descripcion(), 250);
            n.unidadSunat = l.entrada().unidadSunat() == null ? UNIDAD_BIENES : l.entrada().unidadSunat();
            n.cantidad = l.entrada().cantidad();
            n.precioUnitario = l.precioUnitario();
            n.valorUnitario = l.valorUnitario();
            n.afectacion = l.afectacion();
            n.codigoAfectacion = l.codigoAfectacion();
            n.valorVenta = l.valorVenta();
            n.igv = l.igv();
            n.importe = l.importe();
            lineas.save(n);
        }
    }

    /** Agenda el primer envío del comprobante para después del commit ({@link PrimerEnvio}). */
    public void publicarEmitido(UUID comprobanteId) {
        eventosSpring.publishEvent(new ComprobanteEmitido(ContextoEmpresa.requerida(), comprobanteId));
    }

    private static BigDecimal totalDe(List<CalculoComprobante.Entrada> lineas) {
        return CalculoComprobante.dinero(lineas.stream().map(CalculoComprobante.Entrada::importe)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    // ---------- Ventas por emitir ----------

    /** Deja la venta en la lista de ventas por emitir con el motivo indicado (la crea o la actualiza). */
    @Transactional
    public void porEmitir(UUID ventaId, UUID sedeId, Long ventaNumero, String tipo, String motivo,
                          LocalDate fechaVenta, BigDecimal total, String clienteNombre) {
        VentaPorEmitir v = porEmitir.findById(ventaId).orElseGet(() -> {
            VentaPorEmitir n = new VentaPorEmitir();
            n.ventaId = ventaId;
            return n;
        });
        v.sedeId = sedeId;
        if (ventaNumero != null) {
            v.ventaNumero = ventaNumero;
        } else if (v.ventaNumero == null) {
            v.ventaNumero = ventas.venta(ventaId).map(VentasComprobante.Venta::numero).orElse(null);
        }
        v.tipo = tipo;
        v.motivo = motivo;
        v.fechaVenta = fechaVenta;
        v.total = total;
        v.clienteNombre = recortar(clienteNombre, 200);
        porEmitir.save(v);
    }

    /** La venta de un comprobante que deja de ser válido (rechazado o dado de baja) vuelve a la lista. */
    @Transactional
    public void ventaSinComprobante(Comprobante c, String motivo) {
        if (c.ventaId == null || !(Comprobante.BOLETA.equals(c.tipo) || Comprobante.FACTURA.equals(c.tipo))) {
            return;
        }
        porEmitir(c.ventaId, c.sedeId, null, c.tipo, motivo, c.fechaEmision, c.total, c.clienteNombre);
    }

    // ---------- Plazo de envío y unidades ----------

    /** Días del plazo de envío (parámetro global {@code PLAZO_ENVIO_COMPROBANTES_DIAS}, 3 por defecto). */
    public int plazoEnvio() {
        return parametros.entero(Parametros.PLAZO_ENVIO_COMPROBANTES_DIAS, null, PLAZO_ENVIO_DEFECTO);
    }

    /** Último día del plazo de envío de un comprobante emitido en la fecha. */
    public LocalDate vencimientoEnvio(LocalDate fechaEmision) {
        return fechaEmision.plusDays(plazoEnvio());
    }

    /** Si un comprobante de esa fecha de emisión todavía está dentro del plazo de envío (hoy en Lima). */
    public boolean dentroDelPlazo(LocalDate fechaEmision) {
        return !Fechas.hoy().isAfter(vencimientoEnvio(fechaEmision));
    }

    /**
     * Código SUNAT de una unidad: el atributo {@code codigoSunat} del ítem de UNIDAD_MEDIDA; si la lista no la tiene,
     * el valor tal cual cuando ya es un código SUNAT (2 o 3 letras o dígitos) y, si no, vacío. Sin unidad, NIU.
     */
    public Optional<String> unidadSunat(String unidad) {
        if (unidad == null || unidad.isBlank()) {
            return Optional.of(UNIDAD_BIENES);
        }
        Optional<ListasValores.Item> item = listas.item(ListasValores.UNIDAD_MEDIDA, unidad.trim());
        if (item.isPresent()) {
            String codigo = item.get().atributoTexto("codigoSunat");
            return Optional.of(codigo == null || codigo.isBlank() ? UNIDAD_BIENES : codigo);
        }
        String u = unidad.trim().toUpperCase(Locale.ROOT);
        return CODIGO_SUNAT.matcher(u).matches() ? Optional.of(u) : Optional.empty();
    }

    /**
     * Tipo de documento SUNAT (catálogo 06) de un código de la lista TIPO_DOCUMENTO: RUC 6, DNI 1, CE 4,
     * PASAPORTE 7; cualquier otro o ninguno, 0.
     */
    public static String tipoDocumentoSunat(String tipoDocumento) {
        if (tipoDocumento == null) {
            return Comprobante.SIN_DOCUMENTO;
        }
        return switch (tipoDocumento.trim().toUpperCase(Locale.ROOT)) {
            case "RUC" -> "6";
            case "DNI" -> "1";
            case "CE" -> "4";
            case "PASAPORTE" -> "7";
            default -> Comprobante.SIN_DOCUMENTO;
        };
    }

    static String recortar(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
