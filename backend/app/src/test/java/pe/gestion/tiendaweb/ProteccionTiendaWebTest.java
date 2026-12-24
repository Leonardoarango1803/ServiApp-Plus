package pe.gestion.tiendaweb;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Cambio corregir-hallazgos-bajos-seguridad, tarea 7.4: el intento de seguimiento se descuenta antes de comparar, el
 * seguimiento y el retorno del pago cuentan en el límite de consultas, y las imágenes tienen su propio límite.
 */
class ProteccionTiendaWebTest extends PruebaTiendaWeb {

    private String seguimiento(JsonNode registro, String codigo) {
        return pub("/pedidos/" + registro.path("numero").asText() + "?codigo=" + codigo);
    }

    @Test
    void rafagaDeCodigosAlAzarNoPasaDelLimite() throws Exception {
        String arroz = producto("ARROZ", 3, 5, null, 50);
        tiendaLista(arroz);
        JsonNode r = registrarOk(pedido("WEB", List.of(lineaPedido(arroz, 1)), recojo(), 5));

        // 50 consultas a la vez desde una IP sin intentos fallidos, con el límite de 10 por hora.
        String ip = ipAzar();
        CountDownLatch salida = new CountDownLatch(1);
        ExecutorService hilos = Executors.newFixedThreadPool(50);
        List<Integer> estados = new ArrayList<>();
        try {
            List<Future<Integer>> futuros = new ArrayList<>();
            for (int i = 0; i < 50; i++) {
                String ruta = seguimiento(r, String.format("MAL%05d", i));
                Callable<Integer> tarea = () -> {
                    salida.await();
                    return publico(get(ruta), ip, null).estado();
                };
                futuros.add(hilos.submit(tarea));
            }
            salida.countDown();
            for (Future<Integer> f : futuros) estados.add(f.get());
        } finally {
            hilos.shutdownNow();
        }
        long comparadas = estados.stream().filter(s -> s == 404).count();
        assertThat(comparadas).isBetween(1L, 10L);
        assertThat(estados).filteredOn(s -> s != 404).hasSize(50 - (int) comparadas).containsOnly(429);

        // La IP agotó sus intentos: el código correcto también recibe 429; desde otra IP responde el pedido.
        assertThat(publico(get(seguimiento(r, r.path("codigo").asText())), ip, null).estado()).isEqualTo(429);
        assertThat(publico(get(seguimiento(r, r.path("codigo").asText())), ipAzar(), null).estado()).isEqualTo(200);
    }

    @Test
    void codigoCorrectoNoGastaIntentos() {
        String arroz = producto("ARROZ", 3, 5, null, 50);
        tiendaLista(arroz);
        JsonNode r = registrarOk(pedido("WEB", List.of(lineaPedido(arroz, 1)), recojo(), 5));
        String correcto = seguimiento(r, r.path("codigo").asText());

        String ip = ipAzar();
        for (int i = 0; i < 30; i++) {
            Respuesta ok = publico(get(correcto), ip, null);
            assertThat(ok.estado()).as("consulta %d", i + 1).isEqualTo(200);
            assertThat(ok.texto("numero")).isEqualTo(r.path("numero").asText());
        }
        // Conserva sus 10 intentos de código equivocado: el undécimo recibe 429.
        for (int i = 0; i < 10; i++) {
            assertThat(publico(get(seguimiento(r, "MAL" + i)), ip, null).estado()).as("intento %d", i + 1)
                    .isEqualTo(404);
        }
        assertThat(publico(get(correcto), ip, null).estado()).isEqualTo(429);
    }

    @Test
    void lasImagenesTienenSuPropioLimite() throws Exception {
        String arroz = producto("ARROZ", 3, 5, null, 50);
        tiendaLista(arroz);
        String foto = exigir(subirFoto(arroz, png(300, 300), e.token()), 201).path("id").asText();

        String ip = ipAzar();
        for (int i = 0; i < 600; i++) {
            assertThat(publico(get(pub("/fotos/" + foto)), ip, null).estado()).as("foto %d", i + 1).isEqualTo(200);
        }
        MvcResult limitada = mvc.perform(get(pub("/fotos/" + foto)).with(x -> {
            x.setRemoteAddr(ip);
            return x;
        })).andReturn();
        assertThat(limitada.getResponse().getStatus()).isEqualTo(429);
        assertThat(limitada.getResponse().getHeader("Retry-After")).isNotBlank();
        assertThat(mapper.readTree(limitada.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .path("codigo").asText()).isEqualTo("DEMASIADAS_SOLICITUDES");
        // El logo cuenta en el mismo límite.
        assertThat(publico(get(pub("/logo")), ip, null).estado()).isEqualTo(429);

        // En el mismo minuto, la IP todavía puede consultar el catálogo.
        assertThat(publico(get(pub("/productos")), ip, null).estado()).isEqualTo(200);
        assertThat(publico(get(pub("")), ip, null).estado()).isEqualTo(200);
    }

    @Test
    void elRetornoDelPagoCuentaEnElLimiteDeConsultas() {
        String arroz = producto("ARROZ", 3, 5, null, 50);
        tiendaLista(arroz);
        JsonNode r = registrarOk(pedido("WEB", List.of(lineaPedido(arroz, 1)), recojo(), 5));
        String retorno = pub("/pedidos/" + r.path("numero").asText() + "/pago?codigo=" + r.path("codigo").asText());

        String ip = ipAzar();
        for (int i = 0; i < 120; i++) {
            assertThat(publico(get(retorno), ip, null).estado()).as("retorno %d", i + 1).isEqualTo(200);
        }
        Respuesta limitado = publico(get(retorno), ip, null);
        assertThat(limitado.estado()).isEqualTo(429);
        assertThat(limitado.codigo()).isEqualTo("DEMASIADAS_SOLICITUDES");
        // El seguimiento y el catálogo comparten ese límite; otra IP sigue consultando.
        assertThat(publico(get(seguimiento(r, r.path("codigo").asText())), ip, null).estado()).isEqualTo(429);
        assertThat(publico(get(retorno), ipAzar(), null).estado()).isEqualTo(200);
    }
}
