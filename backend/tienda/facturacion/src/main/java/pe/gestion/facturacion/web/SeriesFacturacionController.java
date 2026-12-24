package pe.gestion.facturacion.web;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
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
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.facturacion.servicio.SeriesFacturacionServicio;
import pe.gestion.facturacion.servicio.SeriesFacturacionServicio.EstablecimientoVista;
import pe.gestion.facturacion.servicio.SeriesFacturacionServicio.SerieEdicion;
import pe.gestion.facturacion.servicio.SeriesFacturacionServicio.SerieSolicitud;
import pe.gestion.facturacion.servicio.SeriesFacturacionServicio.SerieVista;

/** Series de comprobantes por sede y códigos de establecimiento (módulo FACTURACION, FACTURACION:CONFIGURAR). */
@RestController
@RequestMapping("/api/v1/facturacion")
@RequiereModulo(Modulos.FACTURACION)
@PreAuthorize("hasAuthority('FACTURACION:CONFIGURAR')")
@Tag(name = "Facturación electrónica")
class SeriesFacturacionController {

    record EstablecimientoSolicitud(String codigoEstablecimiento) {}

    private final SeriesFacturacionServicio series;

    SeriesFacturacionController(SeriesFacturacionServicio series) {
        this.series = series;
    }

    @GetMapping("/series")
    @Operation(summary = "Series de las sedes del usuario, con su próximo número")
    public List<SerieVista> listar(@RequestParam(required = false) UUID sedeId) {
        return series.listar(sedeId);
    }

    @PostMapping("/series")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Crea una serie (B… boletas, F… facturas) con su número inicial; 409 SERIE_DUPLICADA o "
            + "SERIE_ACTIVA_EXISTE")
    public SerieVista crear(@RequestBody SerieSolicitud s) {
        return series.crear(s);
    }

    @PutMapping("/series/{serieId}")
    @Operation(summary = "Activa o desactiva la serie, o cambia su tipo o sede si no tiene comprobantes (409 SERIE_EN_USO)")
    public SerieVista editar(@PathVariable UUID serieId, @RequestBody SerieEdicion s) {
        return series.editar(serieId, s);
    }

    @DeleteMapping("/series/{serieId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Borra una serie sin comprobantes; 409 SERIE_EN_USO")
    public void eliminar(@PathVariable UUID serieId) {
        series.eliminar(serieId);
    }

    @GetMapping("/sedes")
    @Operation(summary = "Sedes del usuario con su código de establecimiento SUNAT")
    public List<EstablecimientoVista> establecimientos() {
        return series.establecimientos();
    }

    @PutMapping("/sedes/{sedeId}/establecimiento")
    @Operation(summary = "Fija el código de establecimiento SUNAT de la sede (cuatro dígitos; 0000 domicilio fiscal)")
    public EstablecimientoVista establecimiento(@PathVariable UUID sedeId, @RequestBody EstablecimientoSolicitud s) {
        return series.fijarEstablecimiento(sedeId, s == null ? null : s.codigoEstablecimiento());
    }
}
