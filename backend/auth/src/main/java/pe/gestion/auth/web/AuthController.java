package pe.gestion.auth.web;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import pe.gestion.auth.RecuperacionApi;
import pe.gestion.auth.CuentasApi;
import pe.gestion.auth.EmpresaDirectorio.EmpresaResumen;
import pe.gestion.auth.servicio.AutenticacionServicio;
import pe.gestion.auth.servicio.AutenticacionServicio.Sesion;
import pe.gestion.auth.servicio.InvitacionesServicio;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.UsuarioActual;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Autenticación")
class AuthController {

    record Login(@NotBlank @Email String correo, @NotBlank String clave) {}
    record ClaveInicial(@NotBlank @Email String correo, @NotBlank String claveTemporal, String clave) {}
    record Contrasena(String token, String clave) {}
    record Seleccion(@NotNull UUID empresaId) {}
    record SesionVista(String tokenAcceso, long expiraEnSegundos, UUID empresaId, Set<String> permisos,
                       List<EmpresaResumen> empresas) {}
    record Aceptacion(String token, String clave) {}
    record EnlaceInvitacion(String token) {}

    /** La pone el navegador, y una página no la puede cambiar. */
    private static final String ORIGEN = "Sec-Fetch-Site";

    private final AutenticacionServicio servicio;
    private final InvitacionesServicio invitaciones;
    private final RecuperacionApi recuperacion;
    private final CookieRenovacion cookie;

    AuthController(AutenticacionServicio servicio, InvitacionesServicio invitaciones, RecuperacionApi recuperacion,
                   CookieRenovacion cookie) {
        this.recuperacion = recuperacion;
        this.servicio = servicio;
        this.invitaciones = invitaciones;
        this.cookie = cookie;
    }

    /** SameSite no distingue subdominios: otra página del mismo sitio podría cerrar o gastar la sesión. */
    private static void exigirMismoOrigen(String origen) {
        if (origen != null && !origen.equals("same-origin")) {
            throw ErrorNegocio.accesoDenegado("ORIGEN_NO_PERMITIDO", "Esta operación solo se pide desde la aplicación");
        }
    }

    /** El token de renovación va solo en la cookie: no aparece en la respuesta. */
    private ResponseEntity<SesionVista> entregar(Sesion s) {
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, cookie.con(s.tokenRenovacion()))
                .body(new SesionVista(s.tokenAcceso(), s.expiraEnSegundos(), s.empresaId(), s.permisos(),
                        s.empresas()));
    }

    /** Es POST para que el token no quede en la dirección ni en los registros. */
    @PostMapping("/invitaciones/consulta")
    @Operation(summary = "Muestra una invitación con el token del enlace enviado al correo: empresa, roles y si hace "
            + "falta crear una clave; no la gasta")
    public InvitacionesServicio.InvitacionVista verInvitacion(@RequestBody EnlaceInvitacion solicitud) {
        return invitaciones.ver(solicitud.token());
    }

    @PostMapping("/invitaciones/aceptacion")
    @Operation(summary = "Acepta una invitación con el token del enlace enviado al correo; si el correo no estaba "
            + "verificado, exige elegir una clave nueva")
    public CuentasApi.InvitacionAceptada aceptarInvitacion(@RequestBody Aceptacion solicitud) {
        return invitaciones.aceptar(solicitud.token(), solicitud.clave());
    }

    @PostMapping("/sesiones")
    @Operation(summary = "Inicia sesión: devuelve el token de acceso y las empresas del usuario, y entrega el de "
            + "renovación en una cookie")
    public ResponseEntity<SesionVista> login(@Valid @RequestBody Login solicitud,
            @Parameter(hidden = true) @CookieValue(name = CookieRenovacion.NOMBRE, required = false) String anterior) {
        return entregarNueva(servicio.iniciarSesion(solicitud.correo(), solicitud.clave()), anterior);
    }

    @PostMapping("/clave-inicial")
    @Operation(summary = "Primer ingreso: cambia la clave temporal por la contraseña propia e inicia la sesión")
    public ResponseEntity<SesionVista> claveInicial(@Valid @RequestBody ClaveInicial solicitud,
            @Parameter(hidden = true) @CookieValue(name = CookieRenovacion.NOMBRE, required = false) String anterior) {
        return entregarNueva(servicio.crearClaveInicial(solicitud.correo(), solicitud.claveTemporal(),
                solicitud.clave()), anterior);
    }

    @PostMapping("/contrasena")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Crea la contraseña con el token del enlace enviado al correo; no abre una sesión")
    public void crearContrasena(@RequestBody Contrasena solicitud) {
        recuperacion.crearContrasena(solicitud.token(), solicitud.clave());
    }

    record Recuperacion(@NotBlank @Email String correo) {}

    record PedidoRecibido(String mensaje) {}

    @PostMapping("/recuperacion")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Pide un enlace para crear una contraseña nueva; responde igual exista o no la cuenta")
    public PedidoRecibido recuperar(@Valid @RequestBody Recuperacion solicitud) {
        recuperacion.pedir(solicitud.correo());
        return new PedidoRecibido("Si ese correo tiene una cuenta, recibirá un enlace para crear una contraseña nueva");
    }

    private ResponseEntity<SesionVista> entregarNueva(Sesion nueva, String anterior) {
        // La cookie nueva reemplaza a la anterior: esa sesión ya no la podría cerrar nadie.
        if (anterior != null && !anterior.isBlank()) {
            servicio.cerrarSesion(anterior);
        }
        return entregar(nueva);
    }

    @PutMapping("/sesiones/actual/empresa")
    @Operation(summary = "Emite un token asociado a una empresa del usuario. Pide también la cookie de renovación, que "
            + "se usa una sola vez")
    public ResponseEntity<SesionVista> seleccionar(@Valid @RequestBody Seleccion solicitud,
            @Parameter(hidden = true) @CookieValue(name = CookieRenovacion.NOMBRE, required = false) String token) {
        if (token == null || token.isBlank()) {
            throw ErrorNegocio.noAutorizado("La sesión ya no es válida");
        }
        return entregar(servicio.seleccionarEmpresa(UsuarioActual.requerido(), solicitud.empresaId(), token));
    }

    @PostMapping("/sesiones/renovacion")
    @Operation(summary = "Renueva el token de acceso con la cookie de renovación, que se usa una sola vez")
    public ResponseEntity<SesionVista> renovar(
            @Parameter(hidden = true) @CookieValue(name = CookieRenovacion.NOMBRE, required = false) String token,
            @Parameter(hidden = true) @RequestHeader(name = ORIGEN, required = false) String origen,
            HttpServletResponse respuesta) {
        exigirMismoOrigen(origen);
        try {
            if (token == null || token.isBlank()) {
                throw ErrorNegocio.noAutorizado("No hay una sesión que renovar");
            }
            return entregar(servicio.renovar(token));
        } catch (ErrorNegocio e) {
            if (e.estado() == HttpStatus.UNAUTHORIZED) {
                respuesta.addHeader(HttpHeaders.SET_COOKIE, cookie.borrada());
            }
            throw e;
        }
    }

    @PostMapping("/sesiones/cierre")
    @Operation(summary = "Cierra la sesión: invalida el token de renovación de la cookie y la borra")
    public ResponseEntity<Void> salir(
            @Parameter(hidden = true) @CookieValue(name = CookieRenovacion.NOMBRE, required = false) String token,
            @Parameter(hidden = true) @RequestHeader(name = ORIGEN, required = false) String origen) {
        exigirMismoOrigen(origen);
        if (token != null && !token.isBlank()) {
            servicio.cerrarSesion(token);
        }
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie.borrada()).build();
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
