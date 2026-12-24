package pe.gestion.pagos.pasarelas;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Envía por HTTP, en un hilo aparte, las notificaciones de la pasarela simulada. Las pruebas lo reemplazan. */
@Component
class NotificadorHttp implements PasarelaSimulada.Notificador {

    private static final Logger LOG = LoggerFactory.getLogger(NotificadorHttp.class);

    private final RestClient http;
    private final Executor ejecutor = Executors.newVirtualThreadPerTaskExecutor();

    NotificadorHttp() {
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofSeconds(5));
        fabrica.setReadTimeout(Duration.ofSeconds(10));
        this.http = RestClient.builder().requestFactory(fabrica).build();
    }

    @Override
    public void enviar(String url, Map<String, String> cabeceras, String cuerpo) {
        ejecutor.execute(() -> {
            try {
                http.post().uri(url).contentType(MediaType.APPLICATION_JSON)
                        .headers(h -> cabeceras.forEach(h::add)).body(cuerpo).retrieve().toBodilessEntity();
            } catch (RuntimeException e) {
                LOG.warn("La pasarela simulada no pudo notificar a {}: {}", url, e.getMessage());
            }
        });
    }
}
