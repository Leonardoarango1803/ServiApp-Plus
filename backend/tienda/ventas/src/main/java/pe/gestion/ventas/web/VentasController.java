package pe.gestion.ventas.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import pe.gestion.compartido.api.Pagina;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.ventas.servicio.ClientesServicio;
import pe.gestion.ventas.servicio.ConsumosPersonalServicio;
import pe.gestion.ventas.servicio.DevolucionesServicio;
import pe.gestion.ventas.servicio.ClientesServicio.ClienteVista;
import pe.gestion.ventas.servicio.ListaVentasServicio;
import pe.gestion.ventas.servicio.ModoVentas;
import pe.gestion.ventas.servicio.ProductosParaVender;
import pe.gestion.ventas.servicio.ReportesDiariosServicio;
import pe.gestion.ventas.servicio.ReportesDiariosServicio.ReporteVista;
import pe.gestion.ventas.servicio.ResumenVentas;
import pe.gestion.ventas.servicio.VentasServicio;
import pe.gestion.ventas.servicio.VentasServicio.VentaVista;

/** Ventas: modo, reporte diario, ventas detalladas, clientes y resumen (módulo VENTAS). */
@RestController
@RequestMapping("/api/v1")
@RequiereModulo(Modulos.VENTAS)
@Tag(name = "Ventas")
class VentasController {

    record ModoSolicitud(@NotBlank String modo, UUID sedeId) {}

    record ReporteSolicitud(UUID sedeId, LocalDate fecha, @NotNull BigDecimal total,
                            @NotEmpty List<ReportesDiariosServicio.Pago> pagos, String observaciones,
                            BigDecimal descuentos) {
        ReportesDiariosServicio.Datos datos() {
            return new ReportesDiariosServicio.Datos(sedeId, fecha, total, pagos, observaciones, descuentos);
        }
    }

    /** {@code comprobante}: BOLETA, FACTURA o NINGUNO; sin él, el de la forma de emisión de la empresa. */
    record VentaSolicitud(UUID sedeId, UUID almacenId, UUID clienteId, ClientesServicio.Datos cliente,
                          @NotEmpty List<VentasServicio.Linea> lineas, @NotEmpty List<VentasServicio.Pago> pagos,
                          UUID cajaId, UUID empleadoId, Boolean aplicarDescuentoPersonal, String cupon,
                          String comprobante) {}

    /** Mismo cuerpo que la venta, con los pagos opcionales. */
    record CalculoSolicitud(UUID sedeId, UUID almacenId, UUID clienteId, ClientesServicio.Datos cliente,
                            @NotEmpty List<VentasServicio.Linea> lineas, List<VentasServicio.Pago> pagos,
                            UUID cajaId, UUID empleadoId, Boolean aplicarDescuentoPersonal, String cupon) {}

    record AnulacionSolicitud(@NotBlank String motivo, UUID cajaId) {}

    /** Devolución parcial: líneas de la venta con la cantidad a devolver, motivo y almacén al que vuelve el stock. */
    record DevolucionSolicitud(List<DevolucionesServicio.LineaSolicitud> lineas, String motivo, UUID almacenId,
                               UUID cajaId) {}

    record ClienteSolicitud(@NotBlank String tipoDocumento, @NotBlank String numeroDocumento, @NotBlank String nombre,
                            String telefono, BigDecimal limiteCredito) {}

    record ClienteEdicion(String nombre, String telefono, Boolean activo, BigDecimal limiteCredito,
                          Boolean quitarLimiteCredito) {}

    private final ModoVentas modo;
    private final ReportesDiariosServicio reportes;
    private final VentasServicio ventas;
    private final ClientesServicio clientes;
    private final ResumenVentas resumen;
    private final ConsumosPersonalServicio consumos;
    private final DevolucionesServicio devoluciones;
    private final ListaVentasServicio lista;
    private final ProductosParaVender paraVender;

    VentasController(ModoVentas modo, ReportesDiariosServicio reportes, VentasServicio ventas, ClientesServicio clientes,
                     ResumenVentas resumen, ConsumosPersonalServicio consumos, DevolucionesServicio devoluciones,
                     ListaVentasServicio lista, ProductosParaVender paraVender) {
        this.lista = lista;
        this.paraVender = paraVender;
        this.devoluciones = devoluciones;
        this.consumos = consumos;
        this.modo = modo;
        this.reportes = reportes;
        this.ventas = ventas;
        this.clientes = clientes;
        this.resumen = resumen;
    }

    // ---- Consumos del personal (modo reporte diario) ----

    @PostMapping("/ventas/consumos-personal")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('VENTAS:CREAR')")
    @Operation(summary = "Anota lo que se llevó un empleado: cargo a descontar y aporte al reporte del día")
    public ConsumosPersonalServicio.ConsumoVista registrarConsumo(@RequestBody ConsumosPersonalServicio.Datos d) {
        return consumos.registrar(d);
    }

    @PostMapping("/ventas/consumos-personal/{id}/anulacion")
    @PreAuthorize("hasAuthority('VENTAS:ANULAR')")
    public ConsumosPersonalServicio.ConsumoVista anularConsumo(@PathVariable UUID id,
                                                               @Valid @RequestBody AnulacionSolicitud s) {
        return consumos.anular(id, s.motivo());
    }

    @GetMapping("/ventas/consumos-personal")
    @PreAuthorize("hasAuthority('VENTAS:VER')")
    public List<ConsumosPersonalServicio.ConsumoVista> consumos(
            @RequestParam(required = false) UUID sedeId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return consumos.listar(sedeId, desde, hasta);
    }

    // ---- Configuración ----

    @GetMapping("/ventas/configuracion")
    @PreAuthorize("hasAuthority('VENTAS:VER')")
    public Map<String, Object> configuracion(@RequestParam(required = false) UUID sedeId) {
        return Map.of("modo", modo.modo(sedeId));
    }

    @PutMapping("/ventas/configuracion")
    @PreAuthorize("hasAuthority('VENTAS:CONFIGURAR')")
    @Operation(summary = "Modo de ventas de la empresa (sin sede) o de una sede: REPORTE_DIARIO, DETALLADO o AMBOS")
    public Map<String, Object> configurar(@Valid @RequestBody ModoSolicitud s) {
        modo.establecer(s.modo(), s.sedeId());
        return Map.of("modo", modo.modo(s.sedeId()));
    }

    // ---- Reporte diario ----

    @PostMapping("/ventas/reportes-diarios")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('VENTAS:CREAR')")
    public ReporteVista registrarReporte(@Valid @RequestBody ReporteSolicitud s) {
        return reportes.registrar(s.datos());
    }

    @PutMapping("/ventas/reportes-diarios/{id}")
    @PreAuthorize("hasAuthority('VENTAS:CREAR')")
    @Operation(summary = "Corrige un reporte diario; la versión anterior queda en el historial")
    public ReporteVista corregirReporte(@PathVariable UUID id, @Valid @RequestBody ReporteSolicitud s) {
        return reportes.corregir(id, s.datos());
    }

    @GetMapping("/ventas/reportes-diarios/{id}")
    @PreAuthorize("hasAuthority('VENTAS:VER')")
    public ReporteVista reporte(@PathVariable UUID id) {
        return reportes.consultar(id);
    }

    @GetMapping("/ventas/reportes-diarios")
    @PreAuthorize("hasAuthority('VENTAS:VER')")
    public List<ReporteVista> reportes(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                       @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                       @RequestParam(required = false) UUID sedeId) {
        return reportes.listar(desde, hasta, sedeId);
    }

    // ---- Ventas detalladas ----

    @PostMapping("/ventas")
    @PreAuthorize("hasAuthority('VENTAS:CREAR')")
    @Operation(summary = "Registra una venta detallada (acepta Idempotency-Key)")
    public ResponseEntity<VentaVista> registrar(@Valid @RequestBody VentaSolicitud s,
                                                @RequestHeader(name = "Idempotency-Key", required = false) String clave) {
        var r = ventas.registrar(new VentasServicio.Solicitud(s.sedeId(), s.almacenId(), s.clienteId(), s.cliente(),
                s.lineas(), s.pagos(), s.cajaId(), s.empleadoId(), Boolean.TRUE.equals(s.aplicarDescuentoPersonal()),
                s.cupon(), s.comprobante()), clave);
        return ResponseEntity.status(r.repetida() ? HttpStatus.OK : HttpStatus.CREATED).body(r.venta());
    }

    @PostMapping("/ventas/calculo")
    @PreAuthorize("hasAuthority('VENTAS:CREAR')")
    @Operation(summary = "Calcula una venta detallada con promociones y cupón, sin guardarla ni mover stock")
    public VentasServicio.Calculo calcular(@Valid @RequestBody CalculoSolicitud s) {
        return ventas.calcular(new VentasServicio.Solicitud(s.sedeId(), s.almacenId(), s.clienteId(), s.cliente(),
                s.lineas(), s.pagos(), s.cajaId(), s.empleadoId(), Boolean.TRUE.equals(s.aplicarDescuentoPersonal()),
                s.cupon()));
    }

    @GetMapping("/ventas/{id}")
    @PreAuthorize("hasAuthority('VENTAS:VER')")
    public VentaVista venta(@PathVariable UUID id) {
        return ventas.consultar(id);
    }

    @PostMapping("/ventas/{id}/anulacion")
    @PreAuthorize("hasAuthority('VENTAS:ANULAR')")
    public VentaVista anular(@PathVariable UUID id, @Valid @RequestBody AnulacionSolicitud s) {
        return ventas.anular(id, s.motivo(), s.cajaId());
    }

    @PostMapping("/ventas/{id}/devoluciones")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('VENTAS:ANULAR')")
    @Operation(summary = "Devuelve parte de una venta: vuelve el stock y se reembolsa primero su saldo a cuenta y el "
            + "resto en efectivo desde la caja; devolver todo lo que queda la deja DEVUELTA")
    public DevolucionesServicio.DevolucionVista devolver(@PathVariable UUID id,
                                                         @RequestBody DevolucionSolicitud s) {
        return devoluciones.devolver(id, new DevolucionesServicio.Solicitud(s.lineas(), s.motivo(), s.almacenId(),
                s.cajaId()));
    }

    @GetMapping("/ventas")
    @PreAuthorize("hasAuthority('VENTAS:VER')")
    @Operation(summary = "Ventas de una sede, de la más reciente a la más antigua y sin importes acumulados. Sin fechas, las de hoy; otras fechas exigen VENTAS:REPORTE, hasta 92 días. estado: CONFIRMADA, ANULADA, DEVUELTA o ANULADAS_Y_DEVUELTAS (incluye las que tienen alguna devolución)")
    public Pagina<ListaVentasServicio.VentaFila> listarVentas(
            @RequestParam(required = false) UUID sedeId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) String medioPago,
            @RequestParam(required = false) String estado,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "50") int tamano) {
        return lista.listar(sedeId, desde, hasta, medioPago, estado, pagina, tamano);
    }

    @GetMapping("/ventas/busqueda")
    @PreAuthorize("hasAuthority('VENTAS:VER')")
    @Operation(summary = "Venta de una sede, de cualquier fecha, por su número o el de su comprobante (B001-84); una nota de crédito lleva a la venta que corrige")
    public ListaVentasServicio.VentaFila porNumero(@RequestParam String numero,
                                                   @RequestParam(required = false) UUID sedeId) {
        return lista.porNumero(sedeId, numero);
    }

    @GetMapping("/ventas/productos")
    @PreAuthorize("hasAuthority('VENTAS:CREAR')")
    @Operation(summary = "Productos para vender, con el precio de la sede y el stock del almacén de la venta; cada modelo es una sola tarjeta. Con modeloId trae todas sus variantes activas")
    public ProductosParaVender.ResultadoBusqueda paraVender(@RequestParam(required = false) String q,
                                                            @RequestParam(required = false) UUID categoriaId,
                                                            @RequestParam(required = false) UUID modeloId,
                                                            @RequestParam(required = false) UUID sedeId,
                                                            @RequestParam(defaultValue = "0") int pagina,
                                                            @RequestParam(defaultValue = "20") int tamano) {
        return paraVender.buscar(q, categoriaId, modeloId, sedeId, pagina, tamano);
    }

    @GetMapping("/ventas/resumen")
    @PreAuthorize("hasAuthority('VENTAS:REPORTE')")
    @io.swagger.v3.oas.annotations.Operation(summary = "Resumen por día, medio de pago y canal; ?canal= deja solo las ventas detalladas de ese canal")
    public ResumenVentas.Resumen resumen(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                         @RequestParam(required = false) UUID sedeId,
                                         @RequestParam(required = false) String canal) {
        return resumen.resumen(desde, hasta, sedeId, canal == null || canal.isBlank() ? null
                : canal.trim().toUpperCase(java.util.Locale.ROOT));
    }

    // ---- Clientes ----

    @GetMapping("/clientes")
    @PreAuthorize("hasAuthority('VENTAS:VER')")
    public List<ClienteVista> clientes(@RequestParam(required = false) String q) {
        return clientes.buscar(q);
    }

    @GetMapping("/clientes/{id}")
    @PreAuthorize("hasAuthority('VENTAS:VER')")
    public ClienteVista cliente(@PathVariable UUID id) {
        return clientes.consultar(id);
    }

    @PostMapping("/clientes")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('VENTAS:CLIENTES')")
    public ClienteVista crearCliente(@Valid @RequestBody ClienteSolicitud s) {
        return clientes.crear(new ClientesServicio.Datos(s.tipoDocumento(), s.numeroDocumento(), s.nombre(), s.telefono()),
                s.limiteCredito());
    }

    @PutMapping("/clientes/{id}")
    @PreAuthorize("hasAuthority('VENTAS:CLIENTES')")
    public ClienteVista editarCliente(@PathVariable UUID id, @RequestBody ClienteEdicion s) {
        return clientes.actualizar(id, s.nombre(), s.telefono(), s.activo(), s.limiteCredito(),
                Boolean.TRUE.equals(s.quitarLimiteCredito()));
    }
}
