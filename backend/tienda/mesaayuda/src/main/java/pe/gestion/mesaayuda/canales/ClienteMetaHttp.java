package pe.gestion.mesaayuda.canales;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/** Graph API de Meta con {@code RestClient}; la base es {@code app.mesa-ayuda.whatsapp.url-base}. */
@Component
class ClienteMetaHttp implements ClienteMeta {

    private final RestClient http;

    ClienteMetaHttp(@Value("${app.mesa-ayuda.whatsapp.url-base:https://graph.facebook.com/v21.0}") String urlBase) {
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofSeconds(10));
        fabrica.setReadTimeout(Duration.ofSeconds(30));
        this.http = RestClient.builder().baseUrl(urlBase).requestFactory(fabrica).build();
    }

    @Override
    public Respuesta get(String ruta, String token) {
        try {
            String cuerpo = http.get().uri(ruta).header("Authorization", "Bearer " + token).retrieve()
                    .body(String.class);
            return new Respuesta(200, cuerpo);
        } catch (RestClientResponseException e) {
            return new Respuesta(e.getStatusCode().value(), e.getResponseBodyAsString());
        } catch (RestClientException e) {
            throw new CanalMensajeria.EnvioRechazado("Meta no respondió");
        }
    }

    @Override
    public Respuesta postJson(String ruta, String token, String json) {
        try {
            String cuerpo = http.post().uri(ruta).header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON).body(json).retrieve().body(String.class);
            return new Respuesta(200, cuerpo);
        } catch (RestClientResponseException e) {
            return new Respuesta(e.getStatusCode().value(), e.getResponseBodyAsString());
        } catch (RestClientException e) {
            throw new CanalMensajeria.EnvioRechazado("Meta no respondió");
        }
    }

    @Override
    public Respuesta subir(String ruta, String token, String mime, String nombre, byte[] contenido) {
        MultiValueMap<String, Object> partes = new LinkedMultiValueMap<>();
        partes.add("messaging_product", "whatsapp");
        partes.add("type", mime);
        partes.add("file", new ByteArrayResource(contenido) {
            @Override
            public String getFilename() {
                return nombre;
            }
        });
        try {
            String cuerpo = http.post().uri(ruta).header("Authorization", "Bearer " + token)
                    .contentType(MediaType.MULTIPART_FORM_DATA).body(partes).retrieve().body(String.class);
            return new Respuesta(200, cuerpo);
        } catch (RestClientResponseException e) {
            return new Respuesta(e.getStatusCode().value(), e.getResponseBodyAsString());
        } catch (RestClientException e) {
            throw new CanalMensajeria.EnvioRechazado("Meta no respondió");
        }
    }

    @Override
    public byte[] descargar(String url, String token) {
        try {
            return RestClient.create().get().uri(java.net.URI.create(url)).header("Authorization", "Bearer " + token)
                    .retrieve().body(byte[].class);
        } catch (RestClientException e) {
            throw new CanalMensajeria.EnvioRechazado("No se pudo descargar el adjunto de Meta");
        }
    }
}
