package pe.gestion.facturacion.web;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.compartido.api.Pagina;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.facturacion.servicio.ProcesamientoComprobantes;
import pe.gestion.facturacion.servicio.ResumenDiarioServicio;
import pe.gestion.facturacion.servicio.ResumenDiarioServicio.ResumenVista;

/** Resúmenes diarios de boletas (módulo FACTURACION): enviar ya el de una fecha y consultarlos. */
@RestController
@RequestMapping("/api/v1/facturacion/resumenes")
@RequiereModulo(Modulos.FACTURACION)
@Tag(name = "Facturación electrónica")
class ResumenesController {

    record ResumenSolicitud(LocalDate fecha) {}

    private final ProcesamientoComprobantes procesamiento;
    private final ResumenDiarioServicio resumenes;
    private final SedeConsulta sedes;

    ResumenesController(ProcesamientoComprobantes procesamiento, ResumenDiarioServicio resumenes, SedeConsulta sedes) {
        this.sedes = sedes;
        this.procesamiento = procesamiento;
        this.resumenes = resumenes;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('FACTURACION:EMITIR')")
    @Operation(summary = "Arma y envía ya el resumen diario de las boletas, notas de boleta y bajas de boletas de una "
            + "fecha (uno por cuenta); 400 fecha futura, 422 RESUMEN_SIN_COMPROBANTES, 403 SEDE_NO_PERMITIDA a un "
            + "usuario sin acceso a todas las sedes (el resumen lleva las boletas de toda la empresa)")
    public List<ResumenVista> enviar(@RequestBody(required = false) ResumenSolicitud s) {
        if (!sedes.accesoTotal()) {
            throw ErrorNegocio.accesoDenegado("SEDE_NO_PERMITIDA",
                    "El resumen diario lleva las boletas de todas las sedes: lo envía quien tiene acceso a todas");
        }
        List<UUID> ids = procesamiento.enviarResumen(s == null ? null : s.fecha(), OffsetDateTime.now());
        return resumenes.vistas(ids);
    }

    @GetMapping
    @PreAuthorize("hasAuthority('FACTURACION:CONSULTAR')")
    @Operation(summary = "Resúmenes diarios con su estado, del más reciente al más antiguo, por fecha de referencia")
    public Pagina<ResumenVista> listar(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "20") int tamano) {
        return resumenes.listar(desde, hasta, pagina, tamano);
    }
}
