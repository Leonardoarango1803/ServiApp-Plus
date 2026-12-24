package pe.gestion.plataforma.web;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import pe.gestion.compartido.api.Parametros;
import pe.gestion.compartido.api.VerificadorCaptcha;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.plataforma.empresas.RegistroEmpresas;
import pe.gestion.plataforma.empresas.RegistroEmpresas.EstadoRegistro;
import pe.gestion.plataforma.empresas.RegistroEmpresas.RegistroAceptado;

/** Registro público de empresas (con plan de prueba). */
@RestController
@RequestMapping("/api/v1/registro")
@Tag(name = "Registro de empresas")
class RegistroController {

    record Administrador(@NotBlank @Email String correo, @NotBlank String nombre, @NotBlank String clave) {}

    record Registro(@NotBlank String ruc, @NotBlank String razonSocial, @NotBlank String rubro,
                    @NotBlank @Email String correoContacto, String telefono, @NotNull @Valid Administrador administrador,
                    String captchaToken) {

        RegistroEmpresas.Solicitud aSolicitud() {
            return new RegistroEmpresas.Solicitud(ruc, razonSocial, rubro, correoContacto, telefono,
                    administrador.correo(), administrador.nombre(), administrador.clave());
        }
    }

    /** Datos públicos para mostrar el formulario de registro. */
    record Configuracion(String captchaClavePublica) {}

    /** Parámetro global compartido con la tienda web: falso solo en desarrollo. */
    static final String CAPTCHA_OBLIGATORIO = "CAPTCHA_OBLIGATORIO";

    /** Cabecera con el {@code tokenEstado} que devolvió el registro. */
    static final String CABECERA_TOKEN = "X-Token-Registro";

    private final RegistroEmpresas registro;
    private final VerificadorCaptcha captcha;
    private final Parametros parametros;

    RegistroController(RegistroEmpresas registro, VerificadorCaptcha captcha, Parametros parametros) {
        this.registro = registro;
        this.captcha = captcha;
        this.parametros = parametros;
    }

    @GetMapping("/configuracion")
    @Operation(summary = "Clave pública del captcha del formulario de registro")
    public Configuracion configuracion() {
        String clave = captcha.clavePublica();
        return new Configuracion(clave == null ? "" : clave);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Registra una empresa con el plan de prueba y encola su aprovisionamiento; "
            + "devuelve el tokenEstado para consultar el estado")
    public RegistroAceptado registrar(@Valid @RequestBody Registro solicitud, HttpServletRequest req) {
        // El captcha va antes que todo: ni la comprobación de la clave ni el tope se alcanzan sin él.
        verificarCaptcha(solicitud.captchaToken(), req.getRemoteAddr());
        // La dirección ya pasó por FiltroDireccionCliente: X-Forwarded-For solo cuenta desde un proxy confiable.
        return registro.registrarPublico(solicitud.aSolicitud(), req.getRemoteAddr());
    }

    private void verificarCaptcha(String token, String ip) {
        switch (captcha.verificar(token, ip)) {
            case VALIDO -> { }
            case INVALIDO -> throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "CAPTCHA_INVALIDO",
                    "La verificación de seguridad no es válida; vuelva a intentarlo");
            case NO_DISPONIBLE -> throw ErrorNegocio.noDisponible("CAPTCHA_NO_DISPONIBLE",
                    "No se pudo verificar la seguridad del registro; intente en unos minutos");
            case NO_CONFIGURADO -> {
                if (parametros.booleano(CAPTCHA_OBLIGATORIO, null, true)) {
                    throw ErrorNegocio.noDisponible("CAPTCHA_NO_CONFIGURADO",
                            "La plataforma no tiene configurada la verificación de seguridad");
                }
            }
        }
    }

    @GetMapping("/{empresaId}/estado")
    @Operation(summary = "Estado del registro (EN_PROCESO, LISTA o FALLIDA); exige el tokenEstado en X-Token-Registro")
    public EstadoRegistro estado(@PathVariable UUID empresaId,
                                 @RequestHeader(name = CABECERA_TOKEN, required = false) String tokenEstado) {
        // Sin cabecera responde el mismo 404 que con un token equivocado o una empresa inexistente.
        return registro.estado(empresaId, tokenEstado);
    }

    static RegistroEmpresas.Solicitud solicitud(Registro r) {
        return r.aSolicitud();
    }
}
