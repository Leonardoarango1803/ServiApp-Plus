package pe.gestion.auth.web;

import java.util.List;
import java.util.Set;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import pe.gestion.auth.servicio.RolesServicio;
import pe.gestion.auth.servicio.RolesServicio.RolVista;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;

@RestController
@RequestMapping("/api/v1/roles")
@RequiereModulo(Modulos.CONFIGURACION)
@PreAuthorize("hasAuthority('CONFIGURACION:ROLES')")
@Tag(name = "Roles y permisos")
class RolesController {

    record RolSolicitud(@NotBlank String nombre, String descripcion, @NotNull Set<String> permisos) {}

    private final RolesServicio servicio;

    RolesController(RolesServicio servicio) {
        this.servicio = servicio;
    }

    /** También con el permiso de usuarios: quien asigna un rol necesita saber qué permite. */
    @GetMapping
    @PreAuthorize("hasAnyAuthority('CONFIGURACION:ROLES', 'CONFIGURACION:USUARIOS')")
    public List<RolVista> listar() {
        return servicio.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RolVista crear(@Valid @RequestBody RolSolicitud s) {
        return servicio.crear(s.nombre(), s.descripcion(), s.permisos());
    }

    @PutMapping("/{id}")
    public RolVista actualizar(@PathVariable UUID id, @Valid @RequestBody RolSolicitud s) {
        return servicio.actualizar(id, s.nombre(), s.descripcion(), s.permisos());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Borra un rol que nadie tiene; si alguien lo tiene responde 409 ROL_EN_USO")
    public void eliminar(@PathVariable UUID id) {
        servicio.eliminar(id);
    }
}
