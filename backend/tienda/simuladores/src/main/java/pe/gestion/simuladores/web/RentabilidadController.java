package pe.gestion.simuladores.web;

import java.time.LocalDate;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.compartido.exportacion.Exportacion;
import pe.gestion.simuladores.servicio.RentabilidadServicio;

/** Rentabilidad de lo vendido por producto o categoría. */
@RestController
@RequestMapping("/api/v1/simuladores")
@RequiereModulo(Modulos.SIMULADORES)
@Tag(name = "Simuladores")
class RentabilidadController {

    private final RentabilidadServicio rentabilidad;

    RentabilidadController(RentabilidadServicio rentabilidad) {
        this.rentabilidad = rentabilidad;
    }

    @GetMapping("/rentabilidad")
    // Quien ve costos y ganancia la consulta sin entrar a los simuladores (cambio permiso-costos-y-ganancia, D8).
    @PreAuthorize("hasAnyAuthority('SIMULADORES:VER', 'INVENTARIO:COSTOS')")
    @Operation(summary = "Margen bruto por producto o categoría; con formato=csv|xlsx descarga el archivo")
    public ResponseEntity<?> rentabilidad(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) UUID sedeId, @RequestParam(required = false) UUID categoriaId,
            @RequestParam(required = false) String agrupar, @RequestParam(required = false) String orden,
            @RequestParam(required = false) String formato) {
        String f = Exportacion.formato(formato);
        RentabilidadServicio.Reporte r = rentabilidad.reporte(desde, hasta, sedeId, categoriaId, agrupar, orden);
        if (f == null) return ResponseEntity.ok(r);
        return Exportacion.descarga(RentabilidadServicio.tabla(r), f, "rentabilidad-" + r.desde() + "-" + r.hasta());
    }
}
