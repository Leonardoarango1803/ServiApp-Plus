package pe.gestion.notificaciones.web;

import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.notificaciones.tributos.TributosServicio;
import pe.gestion.notificaciones.tributos.TributosServicio.Anulacion;
import pe.gestion.notificaciones.tributos.TributosServicio.Calendario;
import pe.gestion.notificaciones.tributos.TributosServicio.DeclaracionDatos;
import pe.gestion.notificaciones.tributos.TributosServicio.ObligacionVista;
import pe.gestion.notificaciones.tributos.TributosServicio.PerfilDatos;
import pe.gestion.notificaciones.tributos.TributosServicio.PerfilVista;

/** Perfil tributario, calendario de obligaciones con SUNAT y marcas de declaraciones presentadas. */
@RestController
@RequestMapping("/api/v1/tributos")
@RequiereModulo(Modulos.NOTIFICACIONES)
@Tag(name = "Tributos")
class TributosController {

    private final TributosServicio tributos;

    TributosController(TributosServicio tributos) {
        this.tributos = tributos;
    }

    @GetMapping("/perfil")
    @PreAuthorize("hasAnyAuthority('NOTIFICACIONES:TRIBUTOS', 'NOTIFICACIONES:GESTIONAR')")
    @Operation(summary = "Régimen vigente, historial de regímenes, buen contribuyente y PLAME")
    public PerfilVista perfil() {
        return tributos.perfil();
    }

    @PutMapping("/perfil")
    @PreAuthorize("hasAuthority('NOTIFICACIONES:GESTIONAR')")
    @Operation(summary = "Registra un régimen desde un período (YYYY-MM) y los indicadores del perfil")
    public PerfilVista actualizarPerfil(@RequestBody PerfilDatos datos) {
        return tributos.actualizarPerfil(datos);
    }

    @GetMapping("/calendario")
    @PreAuthorize("hasAuthority('NOTIFICACIONES:TRIBUTOS')")
    @Operation(summary = "Obligaciones con su vencimiento y estado, por año, obligación y estado")
    public Calendario calendario(@RequestParam(required = false) Integer anio,
                                 @RequestParam(required = false) String obligacion,
                                 @RequestParam(required = false) String estado) {
        return tributos.calendario(anio, obligacion, estado);
    }

    @PostMapping("/declaraciones")
    @PreAuthorize("hasAuthority('NOTIFICACIONES:TRIBUTOS')")
    @Operation(summary = "Marca una obligación como presentada")
    public ObligacionVista marcar(@RequestBody DeclaracionDatos datos) {
        return tributos.marcar(datos);
    }

    @PostMapping("/declaraciones/{id}/anulacion")
    @PreAuthorize("hasAuthority('NOTIFICACIONES:GESTIONAR')")
    @Operation(summary = "Deshace la marca de presentada con un motivo")
    public ObligacionVista deshacer(@PathVariable UUID id, @RequestBody Anulacion datos) {
        return tributos.deshacer(id, datos);
    }
}
