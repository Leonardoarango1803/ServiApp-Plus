package pe.gestion.personal.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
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
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.personal.planilla.PagosPlanillaServicio;
import pe.gestion.personal.planilla.PlanillaServicio;
import pe.gestion.personal.planilla.PlanillaServicio.PagoVista;
import pe.gestion.personal.planilla.PlanillaServicio.PeriodoVista;

/** Planilla: periodos de pago, conceptos, confirmación, pagos, liquidaciones, resumen y boleta (módulo PLANILLA). */
@RestController
@RequestMapping("/api/v1/planillas")
@RequiereModulo(Modulos.PLANILLA)
@Tag(name = "Planilla")
class PlanillaController {

    record Generacion(UUID empleadoId, UUID sedeId, @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {}

    record Edicion(BigDecimal descuentoCargos, List<UUID> pagosACuentaExcluidos) {}

    record Confirmacion(Boolean condonarNoCubierto, String motivoCondonacion) {}

    record Anulacion(@NotBlank String motivo) {}

    record AnulacionPago(@NotBlank String motivo, UUID cajaId) {}

    record Liquidacion(UUID empleadoId) {}

    private final PlanillaServicio planilla;
    private final PagosPlanillaServicio pagos;

    PlanillaController(PlanillaServicio planilla, PagosPlanillaServicio pagos) {
        this.planilla = planilla;
        this.pagos = pagos;
    }

    @GetMapping("/por-hacer")
    @PreAuthorize("hasAuthority('PLANILLA:VER')")
    @Operation(summary = "Periodos que vencen hasta la fecha (generados o no) y liquidaciones pendientes de la sede")
    public List<PlanillaServicio.PorHacer> porHacer(
            @RequestParam(required = false) UUID sedeId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {
        return planilla.porHacer(sedeId, fecha);
    }

    @PostMapping("/periodos")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('PLANILLA:GESTIONAR')")
    @Operation(summary = "Genera en BORRADOR el siguiente periodo de un empleado ({empleadoId}) o los vencidos de una "
            + "sede ({sedeId, fecha})")
    public List<PeriodoVista> generar(@RequestBody Generacion s) {
        if (s.empleadoId() != null) {
            return List.of(planilla.generar(s.empleadoId()));
        }
        if (s.sedeId() == null && s.fecha() == null) {
            throw ErrorNegocio.validacion("empleadoId", "Indique el empleado, o la sede y la fecha");
        }
        return planilla.generarLote(s.sedeId(), s.fecha());
    }

    @GetMapping("/periodos")
    @PreAuthorize("hasAuthority('PLANILLA:VER')")
    public List<PeriodoVista> periodos(@RequestParam(required = false) UUID sedeId,
                                       @RequestParam(required = false) UUID empleadoId,
                                       @RequestParam(required = false) String estado,
                                       @RequestParam(required = false) String tipo,
                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return planilla.listar(new PlanillaServicio.Filtro(sedeId, empleadoId, estado, tipo, desde, hasta));
    }

    @GetMapping("/periodos/{id}")
    @PreAuthorize("hasAuthority('PLANILLA:VER')")
    public PeriodoVista periodo(@PathVariable UUID id) {
        return planilla.consultar(id);
    }

    @PostMapping("/periodos/{id}/recalculo")
    @PreAuthorize("hasAuthority('PLANILLA:GESTIONAR')")
    @Operation(summary = "Vuelve a tomar la asistencia, tarifas, cargos y pagos a cuenta; conserva los conceptos")
    public PeriodoVista recalcular(@PathVariable UUID id) {
        return planilla.recalcular(id);
    }

    @DeleteMapping("/periodos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('PLANILLA:GESTIONAR')")
    public void eliminar(@PathVariable UUID id) {
        planilla.eliminar(id);
    }

    @PatchMapping("/periodos/{id}")
    @PreAuthorize("hasAuthority('PLANILLA:GESTIONAR')")
    @Operation(summary = "Ajusta el descuento de cargos o excluye pagos a cuenta de un periodo en BORRADOR")
    public PeriodoVista editar(@PathVariable UUID id, @RequestBody Edicion s) {
        return planilla.editar(id, new PlanillaServicio.Edicion(s.descuentoCargos(), s.pagosACuentaExcluidos()));
    }

    @PostMapping("/periodos/{id}/conceptos")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('PLANILLA:GESTIONAR')")
    public PeriodoVista agregarConcepto(@PathVariable UUID id, @RequestBody PlanillaServicio.Concepto s) {
        return planilla.agregarConcepto(id, s);
    }

    @PutMapping("/periodos/{periodoId}/conceptos/{conceptoId}")
    @PreAuthorize("hasAuthority('PLANILLA:GESTIONAR')")
    public PeriodoVista editarConcepto(@PathVariable("periodoId") UUID id, @PathVariable UUID conceptoId,
                                       @RequestBody PlanillaServicio.Concepto s) {
        return planilla.editarConcepto(id, conceptoId, s);
    }

    @DeleteMapping("/periodos/{periodoId}/conceptos/{conceptoId}")
    @PreAuthorize("hasAuthority('PLANILLA:GESTIONAR')")
    public PeriodoVista quitarConcepto(@PathVariable("periodoId") UUID id, @PathVariable UUID conceptoId) {
        return planilla.quitarConcepto(id, conceptoId);
    }

    @PostMapping("/periodos/{id}/confirmacion")
    @PreAuthorize("hasAuthority('PLANILLA:GESTIONAR')")
    @Operation(summary = "Confirma el periodo: descuenta los cargos y cierra la asistencia; con neto 0.00 queda PAGADO")
    public PeriodoVista confirmar(@PathVariable UUID id, @RequestBody(required = false) Confirmacion s) {
        return planilla.confirmar(id, s == null ? null : s.condonarNoCubierto(),
                s == null ? null : s.motivoCondonacion());
    }

    @PostMapping("/periodos/{id}/anulacion")
    @PreAuthorize("hasAuthority('PLANILLA:GESTIONAR')")
    public PeriodoVista anular(@PathVariable UUID id, @Valid @RequestBody Anulacion s) {
        return planilla.anular(id, s.motivo());
    }

    @GetMapping("/periodos/{id}/boleta")
    @PreAuthorize("hasAuthority('PLANILLA:VER')")
    @Operation(summary = "Boleta interna del periodo")
    public PagosPlanillaServicio.Boleta boleta(@PathVariable UUID id) {
        return pagos.boleta(id);
    }

    @PostMapping("/pagos")
    @PreAuthorize("hasAuthority('PLANILLA:PAGAR')")
    @Operation(summary = "Paga uno o varios periodos por su neto desde CAJA, FONDO o EXTERNO (acepta Idempotency-Key); "
            + "los periodos en BORRADOR se confirman en la misma operación")
    public ResponseEntity<PagosPlanillaServicio.ResultadoPago> pagar(
            @RequestBody PagosPlanillaServicio.Pago s,
            @RequestHeader(name = "Idempotency-Key", required = false) String clave) {
        var r = pagos.pagar(s, clave);
        return ResponseEntity.status(r.repetido() ? HttpStatus.OK : HttpStatus.CREATED).body(r);
    }

    @PostMapping("/pagos/{pagoId}/anulacion")
    @PreAuthorize("hasAuthority('PLANILLA:PAGAR')")
    @Operation(summary = "Anula un pago con motivo: revierte en la caja o el fondo y el periodo vuelve a CONFIRMADO")
    public PagoVista anularPago(@PathVariable UUID pagoId, @Valid @RequestBody AnulacionPago s) {
        return pagos.anular(pagoId, s.motivo(), s.cajaId());
    }

    @GetMapping("/resumen")
    @PreAuthorize("hasAuthority('PLANILLA:VER')")
    @Operation(summary = "Totales de los periodos que terminan en la fecha: ingresos, descuentos, neto, pagado y por pagar")
    public PagosPlanillaServicio.Resumen resumen(
            @RequestParam(required = false) UUID sedeId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {
        return pagos.resumen(sedeId, fecha);
    }

    @GetMapping("/empleados/{empleadoId}/pagos")
    @PreAuthorize("hasAuthority('PLANILLA:VER')")
    public List<PagoVista> historial(@PathVariable UUID empleadoId) {
        return pagos.historial(empleadoId);
    }

    @PostMapping("/liquidaciones")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('PLANILLA:GESTIONAR')")
    @Operation(summary = "Genera la liquidación de un empleado cesado: desde el último periodo hasta el cese")
    public PeriodoVista liquidar(@RequestBody Liquidacion s) {
        if (s.empleadoId() == null) {
            throw ErrorNegocio.validacion("empleadoId", "Indique el empleado");
        }
        return planilla.liquidar(s.empleadoId());
    }
}
