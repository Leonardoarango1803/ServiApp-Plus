package pe.gestion.plataforma.web;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.plataforma.respaldos.BajasServicio;
import pe.gestion.plataforma.respaldos.BajasServicio.BajaVista;
import pe.gestion.plataforma.respaldos.RespaldosServicio;
import pe.gestion.plataforma.respaldos.RespaldosServicio.RespaldoFallido;
import pe.gestion.plataforma.respaldos.RespaldosServicio.RespaldoVista;
import pe.gestion.plataforma.respaldos.RestauracionesServicio;
import pe.gestion.plataforma.respaldos.RestauracionesServicio.RestauracionVista;

/** Backoffice de respaldos, restauraciones y bajas de empresas. */
@RestController
@RequestMapping("/api/v1/plataforma")
@Tag(name = "Plataforma (respaldos y bajas)")
class RespaldosController {

    record Motivo(String motivo) {}

    record SolicitudRestauracion(String motivo, String ruc) {}

    private final RespaldosServicio respaldos;
    private final RestauracionesServicio restauraciones;
    private final BajasServicio bajas;

    RespaldosController(RespaldosServicio respaldos, RestauracionesServicio restauraciones, BajasServicio bajas) {
        this.respaldos = respaldos;
        this.restauraciones = restauraciones;
        this.bajas = bajas;
    }

    // ---- Respaldos ----

    @GetMapping("/empresas/{empresaId}/respaldos")
    @PreAuthorize(RolesOperador.SOPORTE)
    @Operation(summary = "Respaldos de la empresa, del más reciente al más antiguo")
    public List<RespaldoVista> listar(@PathVariable UUID empresaId) {
        return respaldos.listar(empresaId);
    }

    @PostMapping("/empresas/{empresaId}/respaldos")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize(RolesOperador.SOPORTE)
    @Operation(summary = "Pide un respaldo manual; queda EN_CURSO y se ejecuta en segundo plano")
    public RespaldoVista solicitar(@PathVariable UUID empresaId, @RequestBody(required = false) Motivo s) {
        return respaldos.solicitar(empresaId, s == null ? null : s.motivo());
    }

    @DeleteMapping("/empresas/{empresaId}/respaldos/{respaldoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(RolesOperador.ADMIN)
    @Operation(summary = "Elimina un respaldo que no está en uso ni es el último completado")
    public void eliminar(@PathVariable UUID empresaId, @PathVariable UUID respaldoId) {
        respaldos.eliminar(empresaId, respaldoId);
    }

    @GetMapping("/respaldos-fallidos")
    @PreAuthorize(RolesOperador.SOPORTE)
    @Operation(summary = "Empresas cuyo último respaldo falló o que llevan más de 48 horas sin uno completado")
    public List<RespaldoFallido> fallidos() {
        return respaldos.fallidos();
    }

    // ---- Restauraciones ----

    @PostMapping("/empresas/{empresaId}/respaldos/{respaldoId}/restauracion")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize(RolesOperador.ADMIN)
    @Operation(summary = "Restaura el respaldo en una base nueva; la empresa queda en mantenimiento mientras tanto")
    public RestauracionVista restaurar(@PathVariable UUID empresaId, @PathVariable UUID respaldoId,
                                       @RequestBody(required = false) SolicitudRestauracion s) {
        return restauraciones.solicitar(empresaId, respaldoId, s == null ? null : s.motivo(),
                s == null ? null : s.ruc());
    }

    @GetMapping("/empresas/{empresaId}/restauraciones")
    @PreAuthorize(RolesOperador.SOPORTE)
    public List<RestauracionVista> restauraciones(@PathVariable UUID empresaId) {
        return restauraciones.listar(empresaId);
    }

    // ---- Bajas ----

    @PostMapping("/empresas/{empresaId}/baja")
    @PreAuthorize(RolesOperador.ADMIN)
    @Operation(summary = "Da de baja la empresa: empieza su plazo de retiro de datos")
    public BajaVista darDeBaja(@PathVariable UUID empresaId, @RequestBody(required = false) Motivo s) {
        return bajas.registrarPorOperador(empresaId, s == null ? null : s.motivo());
    }

    @PostMapping("/empresas/{empresaId}/baja/reversion")
    @PreAuthorize(RolesOperador.ADMIN)
    @Operation(summary = "Revierte la baja dentro del plazo de retiro")
    public BajaVista revertir(@PathVariable UUID empresaId, @RequestBody(required = false) Motivo s) {
        return bajas.revertir(empresaId, s == null ? null : s.motivo());
    }
}
