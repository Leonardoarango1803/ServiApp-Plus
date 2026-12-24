package pe.gestion.mesaayuda.web;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.mesaayuda.servicio.Recepcion;

/**
 * Webhook de WhatsApp de cada canal. La empresa sale del token de la dirección (lo resuelve el filtro de contexto,
 * que exige el módulo activo; si no, 404).
 */
@RestController
@RequestMapping("/api/v1/publico/mesa-ayuda/whatsapp")
@Tag(name = "Mesa de ayuda (público)")
class WebhookWhatsAppController {

    private final Recepcion recepcion;

    WebhookWhatsAppController(Recepcion recepcion) {
        this.recepcion = recepcion;
    }

    @GetMapping(path = "/{token}", produces = MediaType.TEXT_PLAIN_VALUE)
    @Operation(summary = "Desafío de suscripción de Meta: devuelve hub.challenge con el token de verificación "
            + "correcto; 403 si no")
    public String desafio(@PathVariable String token,
                          @RequestParam(name = "hub.mode", required = false) String modo,
                          @RequestParam(name = "hub.verify_token", required = false) String verificacion,
                          @RequestParam(name = "hub.challenge", required = false) String reto) {
        return recepcion.desafio(token, modo, verificacion, reto);
    }

    @PostMapping("/{token}")
    @Operation(summary = "Recibe mensajes y estados firmados con X-Hub-Signature-256; 401 FIRMA_INVALIDA")
    public Map<String, String> recibir(@PathVariable String token, @RequestHeader HttpHeaders cabeceras,
                                       @RequestBody(required = false) String cuerpo) {
        Map<String, String> planas = new LinkedHashMap<>();
        cabeceras.forEach((k, v) -> planas.put(k.toLowerCase(java.util.Locale.ROOT), v.isEmpty() ? "" : v.get(0)));
        recepcion.recibir(token, planas, cuerpo == null ? "" : cuerpo);
        return Map.of("recibido", "true");
    }
}
