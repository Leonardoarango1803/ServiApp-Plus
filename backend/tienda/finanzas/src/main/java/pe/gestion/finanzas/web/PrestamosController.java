package pe.gestion.finanzas.web;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.finanzas.servicio.PrestamosServicio;
import pe.gestion.finanzas.servicio.PrestamosServicio.CompraDatos;
import pe.gestion.finanzas.servicio.PrestamosServicio.CondonacionDatos;
import pe.gestion.finanzas.servicio.PrestamosServicio.InteresDatos;
import pe.gestion.finanzas.servicio.PrestamosServicio.ListaPrestamos;
import pe.gestion.finanzas.servicio.PrestamosServicio.PagoDatos;
import pe.gestion.finanzas.servicio.PrestamosServicio.PagoVista;
import pe.gestion.finanzas.servicio.PrestamosServicio.PrestamoDatos;
import pe.gestion.finanzas.servicio.PrestamosServicio.PrestamoVista;
import pe.gestion.finanzas.servicio.PrestamosServicio.ReprogramacionDatos;
import pe.gestion.finanzas.servicio.PrestamosServicio.ResultadoPago;
import pe.gestion.finanzas.servicio.PrestamosServicio.ResumenIntereses;
import pe.gestion.finanzas.servicio.PrestamosServicio.Simulacion;
import pe.gestion.finanzas.servicio.PrestamosServicio.Vencimiento;

/** Préstamos recibidos y otorgados: registro, pagos y cobros, ajustes, compras financiadas y consultas. */
@RestController
@RequestMapping("/api/v1/prestamos")
@RequiereModulo(Modulos.FINANZAS)
@Tag(name = "Préstamos")
class PrestamosController {

    record Anulacion(String motivo, UUID cajaId) {}

    private final PrestamosServicio prestamos;

    PrestamosController(PrestamosServicio prestamos) {
        this.prestamos = prestamos;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('FINANZAS:GESTIONAR')")
    @Operation(summary = "Registra un préstamo con su desembolso (acepta Idempotency-Key)")
    public ResponseEntity<PrestamoVista> registrar(@RequestBody PrestamoDatos d,
            @RequestHeader(name = "Idempotency-Key", required = false) String clave) {
        var r = prestamos.registrar(d, clave);
        return ResponseEntity.status(r.repetido() ? HttpStatus.OK : HttpStatus.CREATED).body(r.prestamo());
    }

    @PostMapping("/simulacion")
    @PreAuthorize("hasAuthority('FINANZAS:VER')")
    @Operation(summary = "Calcula el cronograma de un préstamo sin registrarlo")
    public Simulacion simular(@RequestBody PrestamoDatos d) {
        return prestamos.simular(d);
    }

    @GetMapping
    @PreAuthorize("hasAuthority('FINANZAS:VER')")
    @Operation(summary = "Préstamos por dirección, estado y contraparte, con lo pendiente y el próximo vencimiento")
    public ListaPrestamos listar(@RequestParam(required = false) String direccion,
                                 @RequestParam(required = false) String estado,
                                 @RequestParam(required = false) String contraparte) {
        return prestamos.listar(direccion, estado, contraparte);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('FINANZAS:VER')")
    @Operation(summary = "Detalle con cuotas o períodos, pagos, historial, interés pactado y compras")
    public PrestamoVista consultar(@PathVariable UUID id) {
        return prestamos.consultar(id);
    }

    @PostMapping("/{id}/pagos")
    @PreAuthorize("hasAuthority('FINANZAS:OPERAR')")
    @Operation(summary = "Registra un pago (préstamo recibido) o un cobro (otorgado); acepta Idempotency-Key")
    public ResponseEntity<ResultadoPago> pagar(@PathVariable UUID id, @RequestBody PagoDatos d,
            @RequestHeader(name = "Idempotency-Key", required = false) String clave) {
        var r = prestamos.pagar(id, d, clave);
        return ResponseEntity.status(r.repetido() ? HttpStatus.OK : HttpStatus.CREATED).body(r);
    }

    @PostMapping("/pagos/{id}/anulacion")
    @PreAuthorize("hasAuthority('FINANZAS:GESTIONAR')")
    @Operation(summary = "Anula un pago o cobro: devuelve los saldos y revierte el dinero en su origen")
    public PagoVista anularPago(@PathVariable UUID id, @RequestBody Anulacion a) {
        return prestamos.anularPago(id, a.motivo(), a.cajaId());
    }

    @PostMapping("/{id}/condonaciones")
    @PreAuthorize("hasAuthority('FINANZAS:GESTIONAR')")
    @Operation(summary = "Condona interés de una cuota o período, con nota")
    public PrestamoVista condonar(@PathVariable UUID id, @RequestBody CondonacionDatos d) {
        return prestamos.condonar(id, d);
    }

    @PostMapping("/{id}/reprogramacion")
    @PreAuthorize("hasAuthority('FINANZAS:GESTIONAR')")
    @Operation(summary = "Reemplaza las cuotas sin pagos por un cronograma nuevo con el mismo capital")
    public PrestamoVista reprogramar(@PathVariable UUID id, @RequestBody ReprogramacionDatos d) {
        return prestamos.reprogramar(id, d);
    }

    @PutMapping("/{id}/interes")
    @PreAuthorize("hasAuthority('FINANZAS:GESTIONAR')")
    @Operation(summary = "Cambia el interés mensual pactado desde el período siguiente")
    public PrestamoVista cambiarInteres(@PathVariable UUID id, @RequestBody InteresDatos d) {
        return prestamos.cambiarInteres(id, d);
    }

    @PostMapping("/{id}/anulacion")
    @PreAuthorize("hasAuthority('FINANZAS:GESTIONAR')")
    @Operation(summary = "Anula un préstamo sin pagos vigentes revirtiendo su desembolso")
    public PrestamoVista anular(@PathVariable UUID id, @RequestBody Anulacion a) {
        return prestamos.anular(id, a.motivo(), a.cajaId());
    }

    @PostMapping("/{id}/compras")
    @PreAuthorize("hasAuthority('FINANZAS:GESTIONAR')")
    @Operation(summary = "Vincula el préstamo a una compra que financió, con un monto")
    public PrestamoVista vincular(@PathVariable UUID id, @RequestBody CompraDatos d) {
        return prestamos.vincularCompra(id, d);
    }

    @DeleteMapping("/{prestamoId}/compras/{compraId}")
    @PreAuthorize("hasAuthority('FINANZAS:GESTIONAR')")
    public PrestamoVista desvincular(@PathVariable("prestamoId") UUID id, @PathVariable UUID compraId) {
        return prestamos.desvincularCompra(id, compraId);
    }

    @GetMapping("/vencimientos")
    @PreAuthorize("hasAuthority('FINANZAS:VER')")
    @Operation(summary = "Cuotas y períodos con saldo vencidos o que vencen en los próximos días")
    public List<Vencimiento> vencimientos(@RequestParam(required = false) Integer dias) {
        return prestamos.vencimientosVisibles(dias);
    }

    @GetMapping("/intereses")
    @PreAuthorize("hasAuthority('FINANZAS:VER')")
    @Operation(summary = "Interés pagado y cobrado por rango de fechas, por préstamo y en total")
    public ResumenIntereses intereses(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return prestamos.intereses(desde, hasta);
    }
}
