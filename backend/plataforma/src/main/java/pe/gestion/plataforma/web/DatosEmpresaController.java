package pe.gestion.plataforma.web;

import java.util.List;
import java.util.UUID;

import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.plataforma.respaldos.BajasServicio;
import pe.gestion.plataforma.respaldos.BajasServicio.BajaVista;
import pe.gestion.plataforma.respaldos.ExportacionesServicio;
import pe.gestion.plataforma.respaldos.ExportacionesServicio.ExportacionVista;

/** Los datos de la empresa: exportarlos y darla de baja. */
@RestController
@RequestMapping("/api/v1")
@RequiereModulo(Modulos.CONFIGURACION)
@Tag(name = "Datos de la empresa")
class DatosEmpresaController {

    record SolicitudBaja(String motivo, String ruc) {}

    private final ExportacionesServicio exportaciones;
    private final BajasServicio bajas;

    DatosEmpresaController(ExportacionesServicio exportaciones, BajasServicio bajas) {
        this.exportaciones = exportaciones;
        this.bajas = bajas;
    }

    @PostMapping("/exportaciones-datos")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize("hasAuthority('CONFIGURACION:EXPORTAR_DATOS')")
    @Operation(summary = "Pide una exportación de todos los datos de la empresa en un ZIP de CSV")
    public ExportacionVista solicitar() {
        return exportaciones.solicitar();
    }

    @GetMapping("/exportaciones-datos")
    @PreAuthorize("hasAuthority('CONFIGURACION:EXPORTAR_DATOS')")
    public List<ExportacionVista> listar() {
        return exportaciones.listar();
    }

    @GetMapping("/exportaciones-datos/{exportacionId}/archivo")
    @PreAuthorize("hasAuthority('CONFIGURACION:EXPORTAR_DATOS')")
    @Operation(summary = "Descarga el ZIP de una exportación lista (disponible 7 días)")
    public ResponseEntity<InputStreamResource> descargar(@PathVariable UUID exportacionId) {
        ExportacionesServicio.Descarga d = exportaciones.descargar(exportacionId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/zip"))
                .contentLength(d.tamano())
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(d.nombre()).build().toString())
                .body(new InputStreamResource(d.contenido()));
    }

    @PostMapping("/baja")
    @PreAuthorize("hasAuthority('CONFIGURACION:USUARIOS')")
    @Operation(summary = "Da de baja la empresa: queda un plazo para exportar sus datos y luego se elimina")
    public BajaVista darDeBaja(@RequestBody(required = false) SolicitudBaja s) {
        return bajas.pedirPorEmpresa(s == null ? null : s.motivo(), s == null ? null : s.ruc());
    }
}
