package pe.gestion.compartido.red;

import java.time.Duration;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;

import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import pe.gestion.compartido.api.VerificadorCaptcha;

/**
 * Cloudflare Turnstile verificado en el servidor, con timeout de 3 s y fail-closed: si el servicio no responde, el
 * resultado es NO_DISPONIBLE y la solicitud no se acepta.
 */
@Component
class TurnstileCaptcha implements VerificadorCaptcha {

    private final RestClient http;
    private final String clavePublica;
    private final String secreto;

    TurnstileCaptcha(@Value("${app.tienda-web.turnstile-url:https://challenges.cloudflare.com/turnstile/v0/siteverify}") String url,
                     @Value("${app.tienda-web.turnstile-site-key:}") String clavePublica,
                     @Value("${app.tienda-web.turnstile-secret:}") String secreto) {
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofSeconds(3));
        fabrica.setReadTimeout(Duration.ofSeconds(3));
        this.http = RestClient.builder().baseUrl(url).requestFactory(fabrica).build();
        this.clavePublica = clavePublica;
        this.secreto = secreto;
    }

    @Override
    public String clavePublica() {
        return clavePublica == null || clavePublica.isBlank() ? null : clavePublica;
    }

    @Override
    public Resultado verificar(String token, String ip) {
        if (secreto == null || secreto.isBlank()) return Resultado.NO_CONFIGURADO;
        if (token == null || token.isBlank() || token.length() > 2048) return Resultado.INVALIDO;
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("secret", secreto);
        form.add("response", token);
        if (ip != null) form.add("remoteip", ip);
        try {
            Map<?, ?> r = http.post().contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form)
                    .retrieve().body(Map.class);
            return r != null && Boolean.TRUE.equals(r.get("success")) ? Resultado.VALIDO : Resultado.INVALIDO;
        } catch (RuntimeException e) {
            return Resultado.NO_DISPONIBLE;
        }
    }
}
