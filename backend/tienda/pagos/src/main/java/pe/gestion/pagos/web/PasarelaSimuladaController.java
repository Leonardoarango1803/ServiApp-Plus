package pe.gestion.pagos.web;

import java.net.URI;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.HtmlUtils;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.pagos.pasarelas.PasarelaSimulada;
import pe.gestion.pagos.pasarelas.PasarelaSimulada.CobroSimulado;

/**
 * Checkout alojado de la pasarela simulada: una página mínima con el monto y tres botones (aprobado, rechazado, sin
 * respuesta). Es una página de la pasarela, no de una empresa.
 */
@Tag(name = "Pagos en línea")
@RestController
@RequestMapping("/api/v1/publico/pagos/cobros-simulados")
class PasarelaSimuladaController {

    private final PasarelaSimulada pasarela;

    PasarelaSimuladaController(PasarelaSimulada pasarela) {
        this.pasarela = pasarela;
    }

    @Operation(summary = "Página de pago de la pasarela simulada (HTML, solo pruebas): monto y botones aprobado, "
            + "rechazado y sin respuesta")
    @GetMapping(value = "/{idExterno}", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> pagina(@PathVariable String idExterno) {
        CobroSimulado c = pasarela.cobro(idExterno).orElse(null);
        if (c == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).contentType(MediaType.TEXT_HTML)
                    .body(html("Cobro no encontrado", "<p>El cobro no existe o ya no está disponible.</p>"));
        }
        pasarela.iniciar(idExterno);
        String id = HtmlUtils.htmlEscape(idExterno);
        String cuerpo = "<p>" + HtmlUtils.htmlEscape(c.descripcion() == null ? "Cobro" : c.descripcion()) + "</p>"
                + "<p class=\"monto\">S/ " + c.monto().toPlainString() + "</p>"
                + "<p class=\"aviso\">Pasarela simulada: ningún pago es real.</p>"
                + boton(id, "APROBADO", "Pago aprobado") + boton(id, "RECHAZADO", "Pago rechazado")
                + boton(id, "SIN_RESPUESTA", "Sin respuesta");
        return ResponseEntity.ok().contentType(MediaType.TEXT_HTML).body(html("Pagar", cuerpo));
    }

    @Operation(summary = "Resultado elegido en la pasarela simulada; redirige a la URL de retorno del cobro")
    @PostMapping(value = "/{idExterno}/resultado", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> resultado(@PathVariable String idExterno, @RequestParam String resultado) {
        CobroSimulado c = pasarela.cobro(idExterno).orElse(null);
        if (c == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).contentType(MediaType.TEXT_HTML)
                    .body(html("Cobro no encontrado", "<p>El cobro no existe o ya no está disponible.</p>"));
        }
        String estado = pasarela.elegir(idExterno, resultado);
        if ("PENDIENTE".equals(estado) || c.urlRetorno() == null) {
            String texto = "PENDIENTE".equals(estado) ? "La pasarela no respondió. El pago sigue pendiente."
                    : "Resultado: " + HtmlUtils.htmlEscape(estado);
            return ResponseEntity.ok().contentType(MediaType.TEXT_HTML).body(html("Pago", "<p>" + texto + "</p>"));
        }
        return ResponseEntity.status(HttpStatus.SEE_OTHER).location(URI.create(c.urlRetorno())).build();
    }

    private static String boton(String id, String resultado, String texto) {
        return "<form method=\"post\" action=\"" + id + "/resultado\"><input type=\"hidden\" name=\"resultado\" value=\""
                + resultado + "\"><button type=\"submit\">" + texto + "</button></form>";
    }

    private static String html(String titulo, String cuerpo) {
        return "<!DOCTYPE html><html lang=\"es\"><head><meta charset=\"utf-8\"><title>" + titulo
                + "</title><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><style>"
                + "body{font-family:sans-serif;max-width:24rem;margin:3rem auto;padding:0 1rem}"
                + ".monto{font-size:2rem;font-weight:bold}.aviso{color:#a15c00}"
                + "button{width:100%;padding:.75rem;margin:.25rem 0;font-size:1rem}</style></head><body><h1>"
                + titulo + "</h1>" + cuerpo + "</body></html>";
    }
}
