package pe.gestion.mesaayuda.canales;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

import pe.gestion.compartido.error.ErrorNegocio;

/**
 * Cambio limitar-rangos-y-ejecuciones (issue #18), tarea 1.2: la descarga de un adjunto de Meta se corta al pasar de
 * 16 MB, con y sin Content-Length, y no espera para siempre a un servidor que no responde.
 */
class ClienteMetaDescargaTest {

    private static final int MB = 1024 * 1024;

    private HttpServer servidor;
    private final AtomicLong enviados = new AtomicLong();

    @BeforeEach
    void levantar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/chico", x -> {
            byte[] b = new byte[1024];
            x.sendResponseHeaders(200, b.length);
            try (OutputStream o = x.getResponseBody()) { o.write(b); }
        });
        servidor.createContext("/grande-con-largo", x -> {
            x.sendResponseHeaders(200, 80L * MB);
            escribir(x.getResponseBody(), 80L * MB);
        });
        servidor.createContext("/grande-sin-largo", x -> {
            x.sendResponseHeaders(200, 0);   // fragmentado: sin Content-Length
            escribir(x.getResponseBody(), 80L * MB);
        });
        servidor.createContext("/mudo", x -> {
            try {
                Thread.sleep(5_000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            x.sendResponseHeaders(200, 1);
            try (OutputStream o = x.getResponseBody()) { o.write(1); }
        });
        servidor.start();
    }

    @AfterEach
    void detener() {
        servidor.stop(0);
    }

    private void escribir(OutputStream o, long total) {
        byte[] bloque = new byte[64 * 1024];
        try (o) {
            for (long n = 0; n < total; n += bloque.length) {
                o.write(bloque);
                enviados.addAndGet(bloque.length);
            }
        } catch (IOException e) {
            // El cliente cortó la descarga.
        }
    }

    private String url(String ruta) {
        return "http://127.0.0.1:" + servidor.getAddress().getPort() + ruta;
    }

    private ClienteMetaHttp cliente() {
        return new ClienteMetaHttp(url(""), Duration.ofSeconds(1));
    }

    private static void muyGrande(Runnable r) {
        assertThatThrownBy(r::run).isInstanceOfSatisfying(ErrorNegocio.class,
                e -> assertThat(e.codigo()).isEqualTo("ADJUNTO_MUY_GRANDE"));
    }

    @Test
    void adjuntoChicoSeDescargaEntero() {
        assertThat(cliente().descargar(url("/chico"), "token")).hasSize(1024);
    }

    @Test
    void adjuntoDeMasDe16MbConContentLengthSeRechazaSinLeerlo() {
        muyGrande(() -> cliente().descargar(url("/grande-con-largo"), "token"));
    }

    @Test
    void adjuntoDeMasDe16MbSinContentLengthSeCortaAlPasarElTope() {
        muyGrande(() -> cliente().descargar(url("/grande-sin-largo"), "token"));
        assertThat(enviados.get()).isLessThan(80L * MB);
    }

    @Test
    void servidorQueNoRespondeSeCortaPorTiempo() {
        long inicio = System.nanoTime();
        assertThatThrownBy(() -> cliente().descargar(url("/mudo"), "token"))
                .isInstanceOf(CanalMensajeria.EnvioRechazado.class);
        assertThat(Duration.ofNanos(System.nanoTime() - inicio)).isLessThan(Duration.ofSeconds(4));
    }
}
