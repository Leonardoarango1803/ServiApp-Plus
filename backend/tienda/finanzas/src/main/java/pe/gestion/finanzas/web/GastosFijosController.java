package pe.gestion.finanzas.web;

import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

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
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PatchMapping;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.finanzas.servicio.GastosFijosServicio;
import pe.gestion.finanzas.servicio.GastosFijosServicio.GastoDatos;
import pe.gestion.finanzas.servicio.GastosFijosServicio.GastoVista;
import pe.gestion.finanzas.servicio.GastosFijosServicio.ObligacionVista;
import pe.gestion.finanzas.servicio.GastosFijosServicio.PagoDatos;
import pe.gestion.finanzas.servicio.GastosFijosServicio.PagoVista;
import pe.gestion.finanzas.servicio.GastosFijosServicio.ReciboDatos;
import pe.gestion.finanzas.servicio.GastosFijosServicio.ResultadoPago;
import pe.gestion.finanzas.servicio.GastosFijosServicio.Resumen;
import pe.gestion.finanzas.servicio.GastosFijosServicio.Vencimiento;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.Valid;

/** Gastos fijos programados: registro, obligaciones por período, recibos, pagos, omisiones y consultas. */
@RestController
@RequestMapping("/api/v1/gastos-fijos")
@RequiereModulo(Modulos.FINANZAS)
@Tag(name = "Gastos fijos")
class GastosFijosController {

    record EstadoSolicitud(@NotNull Boolean activo) {}

    record Motivo(String motivo) {}

    record Anulacion(String motivo, UUID cajaId) {}

    private final GastosFijosServicio gastos;

    GastosFijosController(GastosFijosServicio gastos) {
        this.gastos = gastos;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('FINANZAS:VER')")
    @Operation(summary = "Gastos fijos con lo pendiente y el próximo vencimiento")
    public List<GastoVista> listar(@RequestParam(required = false) UUID sedeId) {
        return gastos.listar(sedeId);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('FINANZAS:GESTIONAR')")
    @Operation(summary = "Registra un gasto fijo con monto FIJO o por RECIBO")
    public ResponseEntity<GastoVista> registrar(@RequestBody GastoDatos d) {
        return ResponseEntity.status(HttpStatus.CREATED).body(gastos.registrar(d));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('FINANZAS:VER')")
    @Operation(summary = "Detalle de un gasto fijo")
    public GastoVista consultar(@PathVariable UUID id) {
        return gastos.consultar(id);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('FINANZAS:GESTIONAR')")
    @Operation(summary = "Edita el gasto; los cambios se aplican a las obligaciones sin pagos ni recibo")
    public GastoVista editar(@PathVariable UUID id, @RequestBody GastoDatos d) {
        return gastos.editar(id, d);
    }

    @PatchMapping("/{id}/estado")
    @PreAuthorize("hasAuthority('FINANZAS:GESTIONAR')")
    @Operation(summary = "Activa o desactiva el gasto; desactivado no genera obligaciones nuevas")
    public GastoVista activar(@PathVariable UUID id, @Valid @RequestBody EstadoSolicitud a) {
        return gastos.activar(id, a.activo());
    }

    @GetMapping("/{id}/obligaciones")
    @PreAuthorize("hasAuthority('FINANZAS:VER')")
    @Operation(summary = "Obligaciones del gasto por período, con sus pagos")
    public List<ObligacionVista> obligaciones(@PathVariable UUID id) {
        return gastos.obligacionesDe(id);
    }

    @PutMapping("/obligaciones/{id}/recibo")
    @PreAuthorize("hasAuthority('FINANZAS:OPERAR')")
    @Operation(summary = "Registra o corrige el recibo del período (monto real, número, emisión y vencimiento)")
    public ObligacionVista recibo(@PathVariable UUID id, @RequestBody ReciboDatos d) {
        return gastos.registrarRecibo(id, d);
    }

    @PostMapping("/obligaciones/{id}/omision")
    @PreAuthorize("hasAuthority('FINANZAS:GESTIONAR')")
    @Operation(summary = "Omite un período sin pagos, con motivo")
    public ObligacionVista omitir(@PathVariable UUID id, @RequestBody Motivo m) {
        return gastos.omitir(id, m.motivo());
    }

    @PostMapping("/obligaciones/{id}/reapertura")
    @PreAuthorize("hasAuthority('FINANZAS:GESTIONAR')")
    @Operation(summary = "Reabre un período omitido")
    public ObligacionVista reabrir(@PathVariable UUID id) {
        return gastos.reabrir(id);
    }

    @PostMapping("/obligaciones/{id}/pagos")
    @PreAuthorize("hasAuthority('FINANZAS:OPERAR')")
    @Operation(summary = "Paga una obligación desde CAJA, FONDO, CUENTA o EXTERNO; acepta Idempotency-Key")
    public ResponseEntity<ResultadoPago> pagar(@PathVariable UUID id, @RequestBody PagoDatos d,
            @RequestHeader(name = "Idempotency-Key", required = false) String clave) {
        var r = gastos.pagar(id, d, clave);
        return ResponseEntity.status(r.repetido() ? HttpStatus.OK : HttpStatus.CREATED).body(r);
    }

    @PostMapping("/pagos/{id}/anulacion")
    @PreAuthorize("hasAuthority('FINANZAS:GESTIONAR')")
    @Operation(summary = "Anula un pago: devuelve lo pendiente y revierte el dinero en su origen")
    public PagoVista anular(@PathVariable UUID id, @RequestBody Anulacion a) {
        return gastos.anularPago(id, a.motivo(), a.cajaId());
    }

    @GetMapping("/vencimientos")
    @PreAuthorize("hasAuthority('FINANZAS:VER')")
    @Operation(summary = "Obligaciones con saldo vencidas o que vencen en los próximos días")
    public List<Vencimiento> vencimientos(@RequestParam(required = false) Integer dias,
                                          @RequestParam(required = false) UUID sedeId) {
        return gastos.vencimientos(dias, sedeId);
    }

    @GetMapping("/resumen")
    @PreAuthorize("hasAuthority('FINANZAS:VER')")
    @Operation(summary = "Gastos fijos por categoría y por gasto en un rango de meses: estimado contra real")
    public Resumen resumen(@RequestParam YearMonth desde, @RequestParam YearMonth hasta,
                           @RequestParam(required = false) UUID sedeId) {
        return gastos.resumen(desde, hasta, sedeId);
    }
}
