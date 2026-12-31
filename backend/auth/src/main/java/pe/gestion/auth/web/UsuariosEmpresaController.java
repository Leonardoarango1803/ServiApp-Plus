package pe.gestion.auth.web;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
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
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import pe.gestion.auth.servicio.UsuariosEmpresaServicio;
import pe.gestion.auth.servicio.UsuariosEmpresaServicio.UsuarioEmpresa;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;

@RestController
@RequestMapping("/api/v1/usuarios")
@RequiereModulo(Modulos.CONFIGURACION)
@PreAuthorize("hasAuthority('CONFIGURACION:USUARIOS')")
@Tag(name = "Usuarios de la empresa")
class UsuariosEmpresaController {

    /** {@code claveTemporal} se acepta por compatibilidad y se ignora: quien invita no fija la clave de nadie. */
    record Invitacion(@NotBlank @Email String correo, @NotBlank String nombre, String claveTemporal,
                      @NotEmpty LinkedHashSet<@NotNull UUID> roles) {}
    record Estado(@NotNull Boolean activo) {}
    record Roles(@NotEmpty LinkedHashSet<@NotNull UUID> roles) {}

    private final UsuariosEmpresaServicio servicio;

    UsuariosEmpresaController(UsuariosEmpresaServicio servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public List<UsuarioEmpresa> listar() {
        return servicio.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UsuarioEmpresa invitar(@Valid @RequestBody Invitacion s) {
        return servicio.invitar(s.correo(), s.nombre(), s.roles());
    }

    @PostMapping("/{usuarioId}/invitacion")
    @Operation(summary = "Reenvía la invitación pendiente con un enlace nuevo; el anterior deja de servir")
    public UsuarioEmpresa reenviarInvitacion(@PathVariable UUID usuarioId) {
        return servicio.reenviarInvitacion(usuarioId);
    }

    @DeleteMapping("/{usuarioId}/invitacion")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Cancela la invitación pendiente y quita al usuario de la empresa")
    public void cancelarInvitacion(@PathVariable UUID usuarioId) {
        servicio.cancelarInvitacion(usuarioId);
    }

    @PatchMapping("/{usuarioId}/estado")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void estado(@PathVariable UUID usuarioId, @Valid @RequestBody Estado s) {
        servicio.cambiarEstado(usuarioId, s.activo());
    }

    @PutMapping("/{usuarioId}/roles")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void roles(@PathVariable UUID usuarioId, @Valid @RequestBody Roles s) {
        servicio.cambiarRoles(usuarioId, s.roles());
    }
}
