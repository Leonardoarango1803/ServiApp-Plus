package pe.gestion.auth.web;

import java.util.Map;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import pe.gestion.auth.CuentasApi;
import pe.gestion.auth.servicio.AutenticacionServicio;
import pe.gestion.auth.servicio.AutenticacionServicio.Sesion;
import pe.gestion.auth.servicio.InvitacionesServicio;
import pe.gestion.compartido.seguridad.UsuarioActual;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Autenticación")
class AuthController {

    record Login(@NotBlank @Email String correo, @NotBlank String clave) {}
    record Seleccion(@NotNull UUID empresaId) {}
    record Renovacion(@NotBlank String tokenRenovacion) {}
    record Aceptacion(String token, String clave) {}

    private final AutenticacionServicio servicio;
    private final InvitacionesServicio invitaciones;

    AuthController(AutenticacionServicio servicio, InvitacionesServicio invitaciones) {
        this.servicio = servicio;
        this.invitaciones = invitaciones;
    }

    @PostMapping("/invitaciones/aceptacion")
    @Operation(summary = "Acepta una invitación con el token del enlace enviado al correo; si el correo no estaba "
            + "verificado, exige elegir una clave nueva")
    public CuentasApi.InvitacionAceptada aceptarInvitacion(@RequestBody Aceptacion solicitud) {
        return invitaciones.aceptar(solicitud.token(), solicitud.clave());
    }

    @PostMapping("/sesiones")
    @Operation(summary = "Inicia sesión y devuelve tokens y las empresas del usuario")
    public Sesion login(@Valid @RequestBody Login solicitud) {
        return servicio.iniciarSesion(solicitud.correo(), solicitud.clave());
    }

    @PutMapping("/sesiones/actual/empresa")
    @Operation(summary = "Emite un token asociado a una empresa del usuario")
    public Sesion seleccionar(@Valid @RequestBody Seleccion solicitud) {
        return servicio.seleccionarEmpresa(UsuarioActual.requerido(), solicitud.empresaId());
    }

    @PostMapping("/sesiones/renovacion")
    @Operation(summary = "Renueva el token de acceso (el token de renovación se usa una sola vez)")
    public Sesion renovar(@Valid @RequestBody Renovacion solicitud) {
        return servicio.renovar(solicitud.tokenRenovacion());
    }

    @PostMapping("/sesiones/cierre")
    @Operation(summary = "Cierra la sesión invalidando el token de renovación")
    public ResponseEntity<Void> salir(@Valid @RequestBody Renovacion solicitud) {
        servicio.cerrarSesion(solicitud.tokenRenovacion());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/sesiones/actual")
    @Operation(summary = "Sesión actual: usuario, empresa y permisos")
    public Map<String, Object> yo() {
        return Map.of(
                "id", UsuarioActual.requerido(),
                "empresaId", UsuarioActual.empresaId().map(Object::toString).orElse(""),
                "permisos", UsuarioActual.permisos());
    }
}
