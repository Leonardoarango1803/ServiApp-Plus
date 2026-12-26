package pe.gestion.tiendaweb.web;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import pe.gestion.compartido.api.ChatAtencion;
import pe.gestion.tiendaweb.servicio.ChatPublicoServicio;

/** Chat web de la tienda pública, sin cuenta: la conversación se sigue con la cabecera {@code X-Chat-Token}. */
@RestController
@RequestMapping("/api/v1/publico/tiendas/{slug}/chat")
@Tag(name = "Tienda web pública")
class ChatPublicoController {

    static final String TOKEN = "X-Chat-Token";

    private final ChatPublicoServicio chat;

    ChatPublicoController(ChatPublicoServicio chat) {
        this.chat = chat;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Inicia el chat con nombre, primer mensaje, captcha y teléfono opcional; exige "
            + "Idempotency-Key y devuelve el token de la conversación; 404 CHAT_NO_DISPONIBLE",
            description = "Idempotency-Key debe ser aleatoria (generador seguro) y nueva en cada inicio, nunca armada "
                    + "con datos del visitante ni con la fecha. Repetirla devuelve la misma conversación con un token "
                    + "nuevo solo dentro de los 10 minutos, desde la misma IP y con el mismo nombre, teléfono y primer "
                    + "mensaje; si no, 409 CONFLICTO sin historial ni token.")
    public ChatAtencion.Inicio iniciar(@PathVariable String slug, @RequestBody ChatPublicoServicio.Inicio s,
                                       @RequestHeader(value = "Idempotency-Key", required = false) String clave,
                                       HttpServletRequest req) {
        return chat.iniciar(s, clave, req.getRemoteAddr());
    }

    @PostMapping("/mensajes")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Envía un mensaje de hasta 1000 caracteres; 404 con un token inválido o vencido")
    public ChatAtencion.MensajeChat enviar(@PathVariable String slug, @RequestBody ChatPublicoServicio.Envio s,
                                           @RequestHeader(value = TOKEN, required = false) String token,
                                           HttpServletRequest req) {
        return chat.enviar(token, s, req.getRemoteAddr());
    }

    @GetMapping("/mensajes")
    @Operation(summary = "Mensajes del visitante y de la tienda después de la secuencia indicada")
    public ChatAtencion.Mensajes mensajes(@PathVariable String slug,
                                          @RequestParam(defaultValue = "0") long despuesDe,
                                          @RequestHeader(value = TOKEN, required = false) String token,
                                          HttpServletRequest req) {
        return chat.mensajes(token, despuesDe, req.getRemoteAddr());
    }
}
