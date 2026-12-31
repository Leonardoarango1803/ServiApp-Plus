package pe.gestion.plataforma.web;

import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.plataforma.inicio.InicioServicio;
import pe.gestion.plataforma.inicio.InicioServicio.Datos;
import pe.gestion.plataforma.inicio.InicioServicio.InicioRolVista;

/** Inicio de un rol, también del Administrador. */
@RestController
@RequestMapping("/api/v1/roles/{rolId}/inicio")
@RequiereModulo(Modulos.CONFIGURACION)
@PreAuthorize("hasAuthority('CONFIGURACION:ROLES')")
@Tag(name = "Roles y permisos")
class InicioRolesController {

    private final InicioServicio servicio;

    InicioRolesController(InicioServicio servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    @Operation(summary = "Inicio del rol y lo que puede llevar según sus permisos")
    public InicioRolVista consultar(@PathVariable UUID rolId) {
        return servicio.deRol(rolId);
    }

    @PutMapping
    @Operation(summary = "Guarda el inicio del rol; no cambia el de quien ya personalizó el suyo")
    public InicioRolVista guardar(@PathVariable UUID rolId, @RequestBody Datos datos) {
        return servicio.guardarDeRol(rolId, datos);
    }

    @DeleteMapping
    @Operation(summary = "Vuelve al inicio original del rol")
    public InicioRolVista volver(@PathVariable UUID rolId) {
        return servicio.borrarDeRol(rolId);
    }
}
