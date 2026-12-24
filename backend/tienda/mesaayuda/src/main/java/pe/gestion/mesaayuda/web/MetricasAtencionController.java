package pe.gestion.mesaayuda.web;

import java.time.LocalDate;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.mesaayuda.servicio.MetricasServicio;
import pe.gestion.mesaayuda.servicio.MetricasServicio.Filtro;
import pe.gestion.mesaayuda.servicio.MetricasServicio.Metricas;

/** Métricas de atención ({@code MESA_AYUDA:SUPERVISAR}). */
@RestController
@RequestMapping("/api/v1/mesa-ayuda/metricas")
@RequiereModulo(Modulos.MESA_AYUDA)
@PreAuthorize("hasAuthority('MESA_AYUDA:SUPERVISAR')")
@Tag(name = "Mesa de ayuda")
class MetricasAtencionController {

    private final MetricasServicio metricas;

    MetricasAtencionController(MetricasServicio metricas) {
        this.metricas = metricas;
    }

    @GetMapping
    @Operation(summary = "Indicadores de conversaciones, mensajes y tickets, y mensajes entrantes por día y hora de "
            + "Lima; por defecto los últimos 30 días")
    public Metricas consultar(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                              @RequestParam(required = false) String canal,
                              @RequestParam(required = false) UUID usuarioId,
                              @RequestParam(required = false) String categoria,
                              @RequestParam(required = false) String prioridad,
                              @RequestParam(required = false) UUID responsableId) {
        return metricas.consultar(new Filtro(desde, hasta, canal, usuarioId, categoria, prioridad, responsableId));
    }
}
