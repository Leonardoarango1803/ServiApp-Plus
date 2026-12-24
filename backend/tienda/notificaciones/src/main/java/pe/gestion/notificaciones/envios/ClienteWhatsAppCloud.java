package pe.gestion.notificaciones.envios;

import java.time.Duration;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Cliente de la API de WhatsApp Cloud de Meta: {@code POST /{phone-number-id}/messages} con un mensaje de plantilla
 * en español. El token, el id del número y la plantilla vienen de variables de entorno.
 */
@Component
class ClienteWhatsAppCloud implements ClienteWhatsApp {

    private final RestClient http;
    private final String token;
    private final String phoneNumberId;
    private final String plantilla;
    private final String numero;

    ClienteWhatsAppCloud(@Value("${app.notificaciones.whatsapp.url-base:https://graph.facebook.com/v21.0}") String urlBase,
                         @Value("${app.notificaciones.whatsapp.token:}") String token,
                         @Value("${app.notificaciones.whatsapp.phone-number-id:}") String phoneNumberId,
                         @Value("${app.notificaciones.whatsapp.plantilla:}") String plantilla,
                         @Value("${app.notificaciones.whatsapp.numero:}") String numero) {
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofSeconds(10));
        fabrica.setReadTimeout(Duration.ofSeconds(10));
        this.http = RestClient.builder().baseUrl(urlBase).requestFactory(fabrica).build();
        this.token = token;
        this.phoneNumberId = phoneNumberId;
        this.plantilla = plantilla;
        this.numero = numero;
    }

    @Override
    public boolean configurado() {
        return !vacio(token) && !vacio(phoneNumberId) && !vacio(plantilla);
    }

    @Override
    public String numero() {
        return numero;
    }

    @Override
    public void enviarPlantilla(String telefono, List<String> parametros) {
        enviarPlantilla(plantilla, telefono, parametros);
    }

    @Override
    public void enviarPlantilla(String plantilla, String telefono, List<String> parametros) {
        if (vacio(token) || vacio(phoneNumberId) || vacio(plantilla)) {
            throw new IllegalStateException("WhatsApp no configurado");
        }
        try {
            http.post().uri("/{id}/messages", phoneNumberId)
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(CanalWhatsApp.cuerpo(telefono, plantilla, parametros))
                    .retrieve().toBodilessEntity();
        } catch (RestClientResponseException e) {
            String detalle = e.getResponseBodyAsString();
            throw new IllegalStateException("WhatsApp respondió " + e.getStatusCode().value() + ": "
                    + (detalle.length() > 200 ? detalle.substring(0, 200) : detalle));
        }
    }

    private static boolean vacio(String s) {
        return s == null || s.isBlank();
    }
}
