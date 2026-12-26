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

    private static final Duration CONEXION = Duration.ofSeconds(10);

    private final RestClient http;
    /** Tiempo máximo sin recibir datos, también al descargar adjuntos. */
    private final Duration lectura;

    @org.springframework.beans.factory.annotation.Autowired
    ClienteMetaHttp(@Value("${app.mesa-ayuda.whatsapp.url-base:https://graph.facebook.com/v21.0}") String urlBase) {
        this(urlBase, Duration.ofSeconds(30));
    }

    ClienteMetaHttp(String urlBase, Duration lectura) {
        this.lectura = lectura;
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(CONEXION);
        fabrica.setReadTimeout(lectura);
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
        // Conexión directa para cortar sin leer el resto: el cliente de Spring vacía el cuerpo al cerrar.
        java.net.HttpURLConnection con = null;
        try {
            java.net.URI uri = java.net.URI.create(url);
            if (!"https".equalsIgnoreCase(uri.getScheme()) && !"http".equalsIgnoreCase(uri.getScheme())) {
                throw new CanalMensajeria.EnvioRechazado("No se pudo descargar el adjunto de Meta");
            }
            con = (java.net.HttpURLConnection) uri.toURL().openConnection();
            con.setConnectTimeout((int) CONEXION.toMillis());
            con.setReadTimeout((int) lectura.toMillis());
            con.setRequestProperty("Authorization", "Bearer " + token);
            int estado = con.getResponseCode();
            if (estado < 200 || estado >= 300) {
                throw new CanalMensajeria.EnvioRechazado("No se pudo descargar el adjunto de Meta");
            }
            if (con.getContentLengthLong() > MAX_DESCARGA) {
                throw muyGrande();
            }
            byte[] contenido = con.getInputStream().readNBytes((int) MAX_DESCARGA + 1);
            if (contenido.length > MAX_DESCARGA) {
                throw muyGrande();
            }
            return contenido;
        } catch (java.io.IOException | IllegalArgumentException e) {
            throw new CanalMensajeria.EnvioRechazado("No se pudo descargar el adjunto de Meta");
        } finally {
            if (con != null) {
                con.disconnect();   // cierra el socket sin leer lo que falte
            }
        }
    }

    private static pe.gestion.compartido.error.ErrorNegocio muyGrande() {
        return pe.gestion.compartido.error.ErrorNegocio.regla("ADJUNTO_MUY_GRANDE", "El adjunto pasa de 16 MB");
    }
}
