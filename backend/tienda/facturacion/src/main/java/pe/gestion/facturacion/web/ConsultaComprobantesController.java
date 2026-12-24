package pe.gestion.facturacion.web;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.compartido.api.EmpresaActual;
import pe.gestion.compartido.api.Pagina;
import pe.gestion.compartido.exportacion.Exportacion;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.facturacion.servicio.ConsultaComprobantes;
import pe.gestion.facturacion.servicio.ConsultaComprobantes.Archivo;
import pe.gestion.facturacion.servicio.ConsultaComprobantes.ArchivoDescarga;
import pe.gestion.facturacion.servicio.ConsultaComprobantes.ComprobanteDetalle;
import pe.gestion.facturacion.servicio.ConsultaComprobantes.ComprobanteFila;
import pe.gestion.facturacion.servicio.ConsultaComprobantes.Filtros;
import pe.gestion.facturacion.servicio.ConsultaComprobantes.VentaPorEmitirVista;
import pe.gestion.facturacion.servicio.RegistroVentas;

/**
 * Consulta de comprobantes, descarga de sus archivos y registro de ventas del mes (módulo FACTURACION, permiso
 * FACTURACION:CONSULTAR). Solo se ven los comprobantes de las sedes del usuario: el de otra sede responde 404.
 */
@RestController
@RequestMapping("/api/v1/comprobantes")
@RequiereModulo(Modulos.FACTURACION)
@PreAuthorize("hasAuthority('FACTURACION:CONSULTAR')")
@Tag(name = "Facturación electrónica")
class ConsultaComprobantesController {

    private final ConsultaComprobantes consulta;
    private final RegistroVentas registro;
    private final EmpresaActual empresa;

    ConsultaComprobantesController(ConsultaComprobantes consulta, RegistroVentas registro, EmpresaActual empresa) {
        this.consulta = consulta;
        this.registro = registro;
        this.empresa = empresa;
    }

    @GetMapping
    @Operation(summary = "Comprobantes del más reciente al más antiguo, paginados; filtra por fechas de emisión, sede, "
            + "tipo (BOLETA, FACTURA, NOTA_CREDITO), serie, número, estado, cliente (nombre o documento) y venta")
    public Pagina<ComprobanteFila> listar(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) UUID sedeId,
            @RequestParam(required = false) String tipo,
            @RequestParam(required = false) String serie,
            @RequestParam(required = false) Long numero,
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) String cliente,
            @RequestParam(required = false) UUID ventaId,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "" + ConsultaComprobantes.TAMANO_DEFECTO) int tamano) {
        return consulta.listar(new Filtros(desde, hasta, sedeId, tipo, serie, numero, estado, cliente, ventaId),
                pagina, tamano);
    }

    @GetMapping("/por-emitir")
    @Operation(summary = "Ventas sin comprobante vigente (sin cuenta, sin serie, rechazado o dado de baja), de la más "
            + "antigua a la más reciente, con su plazo de envío")
    public Pagina<VentaPorEmitirVista> porEmitir(@RequestParam(required = false) UUID sedeId,
                                                 @RequestParam(defaultValue = "0") int pagina,
                                                 @RequestParam(defaultValue = "" + ConsultaComprobantes.TAMANO_DEFECTO)
                                                 int tamano) {
        return consulta.porEmitir(sedeId, pagina, tamano);
    }

    @GetMapping("/registro-ventas")
    @Operation(summary = "Registro de ventas del mes (periodo AAAA-MM) en CSV, sin comprobantes de prueba; notas de "
            + "crédito en negativo y comprobantes dados de baja o rechazados en cero")
    public ResponseEntity<byte[]> registroVentas(@RequestParam(required = false) String periodo,
                                                 @RequestParam(required = false) UUID sedeId) {
        YearMonth p = RegistroVentas.periodo(periodo);
        return Exportacion.descarga(registro.registro(p, sedeId), Exportacion.CSV,
                "registro-ventas-" + empresa.datos().ruc() + "-" + p);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Detalle: emisor, cliente, líneas, importes, forma de pago, referencia, historial, respuesta "
            + "del proveedor, hash, texto del QR y archivos disponibles; 404 si es de otra sede")
    public ComprobanteDetalle detalle(@PathVariable UUID id) {
        return consulta.detalle(id);
    }

    @GetMapping("/{id}/xml")
    @Operation(summary = "XML firmado que entregó el proveedor; 404 si no lo entregó")
    public ResponseEntity<byte[]> xml(@PathVariable UUID id) {
        return descarga(consulta.archivo(id, Archivo.XML));
    }

    @GetMapping("/{id}/cdr")
    @Operation(summary = "Constancia de recepción (CDR) que entregó el proveedor; 404 si no la entregó")
    public ResponseEntity<byte[]> cdr(@PathVariable UUID id) {
        return descarga(consulta.archivo(id, Archivo.CDR));
    }

    @GetMapping("/{id}/pdf")
    @Operation(summary = "Representación impresa en PDF que entregó el proveedor; 404 si no la entregó")
    public ResponseEntity<byte[]> pdf(@PathVariable UUID id) {
        return descarga(consulta.archivo(id, Archivo.PDF));
    }

    private static ResponseEntity<byte[]> descarga(ArchivoDescarga a) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(a.tipoContenido()))
                .cacheControl(CacheControl.noStore().cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(a.nombre(), StandardCharsets.UTF_8).build().toString())
                .body(a.contenido());
    }
}
