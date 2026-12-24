package pe.gestion.ventas.web;

import java.time.LocalDate;
import java.util.List;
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
import pe.gestion.ventas.servicio.ComparativoSedes;
import pe.gestion.ventas.servicio.ComparativoSedes.Comparativo;

@RestController
@RequestMapping("/api/v1/sedes")
@RequiereModulo(Modulos.VENTAS)
@Tag(name = "Ventas")
class ComparativoSedesController {

    private final ComparativoSedes comparativo;

    ComparativoSedesController(ComparativoSedes comparativo) {
        this.comparativo = comparativo;
    }

    @GetMapping("/comparativo")
    @PreAuthorize("hasAuthority('VENTAS:REPORTE')")
    @Operation(summary = "Compara las sedes del usuario en un rango de hasta 366 días; sedeId puede repetirse")
    public Comparativo comparar(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                @RequestParam(required = false) List<UUID> sedeId) {
        return comparativo.comparar(desde, hasta, sedeId);
    }
}
