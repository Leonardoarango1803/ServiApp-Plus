package pe.gestion.reportes.web;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.exportacion.Exportacion;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.reportes.consulta.Definicion.Filtro;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.reportes.servicio.EjecucionReportes.Resultado;
import pe.gestion.reportes.servicio.EjecucionesReportes;
import pe.gestion.reportes.servicio.ReportesServicio;
import pe.gestion.reportes.servicio.ReportesServicio.ParaExportar;
import pe.gestion.reportes.servicio.TablaReporte;
import pe.gestion.reportes.servicio.ReportesServicio.Ejecucion;
import pe.gestion.reportes.servicio.ReportesServicio.FuenteVista;
import pe.gestion.reportes.servicio.ReportesServicio.Guardar;
import pe.gestion.reportes.servicio.ReportesServicio.ReporteResumen;
import pe.gestion.reportes.servicio.ReportesServicio.ReporteVista;
import pe.gestion.reportes.servicio.ReportesServicio.VistaPrevia;

/** Reportes personalizados: fuentes, reportes guardados, ejecución y vista previa. */
@RestController
@RequestMapping("/api/v1/reportes")
@RequiereModulo(Modulos.REPORTES)
@Tag(name = "Reportes")
class ReportesController {

    record Exportar(List<Filtro> filtros) {}

    private final ReportesServicio reportes;
    private final EjecucionesReportes ejecuciones;

    ReportesController(ReportesServicio reportes, EjecucionesReportes ejecuciones) {
        this.reportes = reportes;
        this.ejecuciones = ejecuciones;
    }

    @GetMapping("/fuentes")
    @PreAuthorize("hasAuthority('REPORTES:VER')")
    @Operation(summary = "Fuentes de datos que el usuario puede usar, con sus campos")
    public List<FuenteVista> fuentes() {
        return reportes.fuentes();
    }

    @GetMapping
    @PreAuthorize("hasAuthority('REPORTES:VER')")
    @Operation(summary = "Reportes de la empresa cuyas fuentes puede usar el usuario")
    public List<ReporteResumen> listar() {
        return reportes.listar();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('REPORTES:VER')")
    @Operation(summary = "Reporte guardado con su diseño")
    public ReporteVista consultar(@PathVariable UUID id) {
        return reportes.consultar(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('REPORTES:DISENAR')")
    @Operation(summary = "Guarda un reporte nuevo")
    public ReporteVista crear(@RequestBody Guardar datos) {
        return reportes.crear(datos);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('REPORTES:DISENAR')")
    @Operation(summary = "Cambia el nombre, la fuente o el diseño de un reporte")
    public ReporteVista actualizar(@PathVariable UUID id, @RequestBody Guardar datos) {
        return reportes.actualizar(id, datos);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('REPORTES:DISENAR')")
    @Operation(summary = "Elimina un reporte")
    public void eliminar(@PathVariable UUID id) {
        reportes.eliminar(id);
    }

    @PostMapping("/{id}/duplicado")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('REPORTES:DISENAR')")
    @Operation(summary = "Copia un reporte con el nombre \"<nombre> (copia)\"")
    public ReporteVista duplicar(@PathVariable UUID id) {
        return reportes.duplicar(id);
    }

    @PostMapping("/vista-previa")
    @PreAuthorize("hasAuthority('REPORTES:DISENAR')")
    @Operation(summary = "Ejecuta una fuente y un diseño sin guardarlos")
    public Resultado vistaPrevia(@RequestBody VistaPrevia datos) {
        return reportes.vistaPrevia(datos);
    }

    @PostMapping("/{id}/ejecucion")
    @PreAuthorize("hasAuthority('REPORTES:VER')")
    @Operation(summary = "Ejecuta un reporte guardado, con filtros adicionales y paginación opcionales")
    public Resultado ejecutar(@PathVariable UUID id, @RequestBody(required = false) Ejecucion datos) {
        return reportes.ejecutar(id, datos);
    }

    @PostMapping("/{id}/exportacion")
    @PreAuthorize("hasAuthority('REPORTES:VER')")
    @Operation(summary = "Descarga un reporte completo en formato=xlsx|csv|pdf, con filtros adicionales opcionales")
    public ResponseEntity<byte[]> exportar(@PathVariable UUID id, @RequestParam(required = false) String formato,
                                           @RequestBody(required = false) Exportar datos) {
        String f = Exportacion.formatoConPdf(formato);
        if (f == null) throw ErrorNegocio.validacion("formato", "Indique el formato: csv, pdf o xlsx");
        // El lugar de ejecución se mantiene hasta generar el archivo, la parte más pesada (cambio limitar-rangos-y-ejecuciones).
        try (EjecucionesReportes.Permiso permiso = ejecuciones.tomarActual()) {
            ParaExportar p = reportes.paraExportar(id, datos == null ? null : datos.filtros(), f);
            LocalDateTime ahora = LocalDateTime.now(Fechas.ZONA);
            return Exportacion.descarga(TablaReporte.tabla(p, ahora), f, TablaReporte.archivo(p.nombre(), ahora));
        }
    }
}
