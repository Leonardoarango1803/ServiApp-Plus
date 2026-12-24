package pe.gestion.precios;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.api.PromocionesVenta;
import pe.gestion.compartido.api.PromocionesVenta.Linea;
import pe.gestion.compartido.api.PromocionesVenta.Resultado;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;

/** Cambio precios-y-promociones, tareas 3.2 y 3.3: promociones, cupones, usos y acceso. */
class PromocionesTest extends PruebaPrecios {

    @Autowired
    PromocionesVenta promocionesVenta;

    @Autowired
    PlatformTransactionManager tx;

    private UUID sede() {
        return UUID.fromString(get_("/api/v1/sedes", e.token()).cuerpo().get(0).path("id").asText());
    }

    /** Registra los usos de una venta ficticia con el contrato, como lo haría ventas al confirmar. */
    private void usar(String producto, String cantidad, String precio, String cupon) {
        UUID sede = sede();
        ContextoEmpresa.ejecutarComo(e.id(), () -> new TransactionTemplate(tx).execute(s -> {
            List<Linea> lineas = List.of(new Linea(UUID.fromString(producto), new BigDecimal(cantidad),
                    new BigDecimal(precio), null, null, null));
            OffsetDateTime ahora = OffsetDateTime.now();
            Resultado r = promocionesVenta.calcular(sede, ahora, lineas, cupon);
            promocionesVenta.registrarUso(UUID.randomUUID(), List.of(UUID.randomUUID()), sede, ahora, lineas, r);
            return null;
        }));
    }

    @Test
    void validacionesPorTipo() {
        String polo = producto("POLO", 20, 40, null, null);
        assertThat(post_(PROMOCIONES, e.token(), promocion("Mucho", "DESCUENTO", Map.of("porcentaje", 120,
                "productos", List.of(polo)))).estado()).isEqualTo(400);
        assertThat(post_(PROMOCIONES, e.token(), promocion("Ambos", "DESCUENTO", Map.of("porcentaje", 10, "monto", 2,
                "productos", List.of(polo)))).estado()).isEqualTo(400);
        assertThat(post_(PROMOCIONES, e.token(), promocion("Sin alcance", "DESCUENTO", Map.of("porcentaje", 10)))
                .estado()).isEqualTo(400);
        assertThat(post_(PROMOCIONES, e.token(), promocion("2x2", "NXM", Map.of("lleva", 2, "paga", 2,
                "productos", List.of(polo)))).estado()).isEqualTo(400);
        assertThat(post_(PROMOCIONES, e.token(), promocion("Escalas", "PRECIO_CANTIDAD", Map.of("productos",
                List.of(polo), "escalas", List.of(Map.of("desde", 6, "precio", 30), Map.of("desde", 12, "precio", 35)))))
                .estado()).isEqualTo(400);
        assertThat(post_(PROMOCIONES, e.token(), promocion("Día raro", "DESCUENTO", Map.of("porcentaje", 10,
                "productos", List.of(polo), "dias", List.of("FERIADO")))).estado()).isEqualTo(400);

        JsonNode creada = exigir(post_(PROMOCIONES, e.token(), promocion("Martes", "DESCUENTO", Map.of("porcentaje", 10,
                "productos", List.of(polo), "dias", List.of("martes"), "sedes", List.of(sede().toString())))), 201);
        assertThat(creada.path("dias").get(0).asText()).isEqualTo("MARTES");
        assertThat(creada.path("estado").asText()).isEqualTo("ACTIVA");
        assertThat(creada.path("conUsos").asBoolean()).isFalse();

        JsonNode escalas = exigir(post_(PROMOCIONES, e.token(), promocion("Por mayor", "PRECIO_CANTIDAD", Map.of(
                "productos", List.of(polo), "escalas", List.of(Map.of("desde", 12, "precio", 28),
                        Map.of("desde", 6, "precio", 30))))), 400).path("errores");
        assertThat(escalas).isNotEmpty();
    }

    @Test
    void edicionPausaYConflictoPorUsos() {
        String jabon = producto("JABON", 2, 4.5, null, 20);
        String id = crearPromocion("Limpieza", "DESCUENTO", Map.of("porcentaje", 10, "productos", List.of(jabon)));
        // Sin usos se edita por completo.
        exigir(put_(PROMOCIONES + "/" + id, e.token(), promocion("Limpieza", "DESCUENTO", Map.of("porcentaje", 15,
                "productos", List.of(jabon)))), 200);
        usar(jabon, "2", "4.50", null);
        JsonNode p = exigir(get_(PROMOCIONES + "/" + id, e.token()), 200);
        assertThat(p.path("conUsos").asBoolean()).isTrue();

        Respuesta cambio = put_(PROMOCIONES + "/" + id, e.token(), promocion("Limpieza", "DESCUENTO",
                Map.of("porcentaje", 20, "productos", List.of(jabon))));
        assertThat(cambio.estado()).isEqualTo(409);
        assertThat(cambio.codigo()).isEqualTo("PROMOCION_CON_USOS");
        Map<String, Object> alargar = promocion("Limpieza", "DESCUENTO", Map.of("porcentaje", 15,
                "productos", List.of(jabon)));
        alargar.put("hasta", pe.gestion.compartido.tiempo.Fechas.hoy().plusDays(60).toString());
        assertThat(put_(PROMOCIONES + "/" + id, e.token(), alargar).estado()).isEqualTo(409);

        Map<String, Object> antes = promocion("Limpieza total", "DESCUENTO", Map.of("porcentaje", 15,
                "productos", List.of(jabon)));
        antes.put("hasta", pe.gestion.compartido.tiempo.Fechas.hoy().plusDays(5).toString());
        JsonNode editada = exigir(put_(PROMOCIONES + "/" + id, e.token(), antes), 200);
        assertThat(editada.path("nombre").asText()).isEqualTo("Limpieza total");
        assertThat(editada.path("hasta").asText()).isEqualTo(pe.gestion.compartido.tiempo.Fechas.hoy().plusDays(5).toString());

        assertThat(exigir(patch_(PROMOCIONES + "/" + id + "/estado", e.token(), Map.of("estado", "PAUSADA")), 200).path("estado").asText())
                .isEqualTo("PAUSADA");
        assertThat(elementos(exigir(get_(PROMOCIONES + "?vigentes=true", e.token()), 200))).isEmpty();
        assertThat(exigir(patch_(PROMOCIONES + "/" + id + "/estado", e.token(), Map.of("estado", "ACTIVA")), 200).path("vigenteHoy")
                .asBoolean()).isTrue();
    }

    @Test
    void cuponesConCodigoUnicoYEdicionLimitada() {
        String jabon = producto("JABON", 2, 4.5, null, 20);
        String id = crearCupon("verano", "PORCENTAJE", 10, Map.of("tope", 20, "minimo", 5, "limiteUsos", 3));
        Respuesta repetido = post_(CUPONES, e.token(), cupon("VERANO", "MONTO", 5, Map.of()));
        assertThat(repetido.estado()).isEqualTo(409);
        assertThat(post_(CUPONES, e.token(), cupon("x", "MONTO", 5, Map.of())).estado()).isEqualTo(400);
        assertThat(post_(CUPONES, e.token(), cupon("MUCHO", "PORCENTAJE", 150, Map.of())).estado()).isEqualTo(400);
        assertThat(post_(CUPONES, e.token(), cupon("TOPE", "MONTO", 5, Map.of("tope", 3))).estado()).isEqualTo(400);

        usar(jabon, "2", "4.50", "Verano");
        JsonNode c = exigir(get_(CUPONES + "/" + id, e.token()), 200);
        assertThat(c.path("usos").asLong()).isEqualTo(1);
        assertThat(c.path("disponibles").asLong()).isEqualTo(2);
        Respuesta cambiar = put_(CUPONES + "/" + id, e.token(), cupon("verano", "PORCENTAJE", 15,
                Map.of("tope", 20, "minimo", 5, "limiteUsos", 3)));
        assertThat(cambiar.estado()).isEqualTo(409);
        assertThat(cambiar.codigo()).isEqualTo("CUPON_CON_USOS");
        Map<String, Object> antes = cupon("verano", "PORCENTAJE", 10, Map.of("tope", 20, "minimo", 5, "limiteUsos", 5));
        antes.put("hasta", pe.gestion.compartido.tiempo.Fechas.hoy().plusDays(3).toString());
        assertThat(exigir(put_(CUPONES + "/" + id, e.token(), antes), 200).path("limiteUsos").asInt()).isEqualTo(5);
        assertThat(exigir(patch_(CUPONES + "/" + id + "/estado", e.token(), Map.of("activo", false)), 200).path("activo")
                .asBoolean()).isFalse();
    }

    @Test
    void ultimoUsoAlaVezYLiberacion() throws Exception {
        String jabon = producto("JABON", 2, 4.5, null, 20);
        crearCupon("ULTIMO", "MONTO", 1, Map.of("limiteUsos", 1));
        UUID sede = sede();
        List<Linea> lineas = List.of(new Linea(UUID.fromString(jabon), BigDecimal.ONE, new BigDecimal("4.50"), null,
                null, null));
        UUID ventaUno = UUID.randomUUID();
        UUID ventaDos = UUID.randomUUID();
        CountDownLatch primeroRegistro = new CountDownLatch(1);
        List<String> resultados = Collections.synchronizedList(new ArrayList<>());
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        try {
            Future<?> uno = hilos.submit(() -> vender(sede, ventaUno, lineas, () -> {
                primeroRegistro.countDown();
                dormir(1500);
            }, resultados));
            assertThat(primeroRegistro.await(20, TimeUnit.SECONDS)).isTrue();
            Future<?> dos = hilos.submit(() -> vender(sede, ventaDos, lineas, () -> {}, resultados));
            uno.get(30, TimeUnit.SECONDS);
            dos.get(30, TimeUnit.SECONDS);
        } finally {
            hilos.shutdownNow();
        }
        assertThat(resultados).containsExactlyInAnyOrder("OK", "AGOTADO");
        JsonNode cupon = elementos(exigir(get_(CUPONES, e.token()), 200)).get(0);
        assertThat(cupon.path("usos").asLong()).isEqualTo(1);

        // Liberar la venta que lo usó (la primera, que tomó el bloqueo) deja el cupón disponible otra vez.
        ContextoEmpresa.ejecutarComo(e.id(), () -> new TransactionTemplate(tx).execute(s -> {
            promocionesVenta.liberar(ventaUno);
            return null;
        }));
        assertThat(elementos(exigir(get_(CUPONES, e.token()), 200)).get(0).path("disponibles").asLong()).isEqualTo(1);
    }

    private void vender(UUID sede, UUID venta, List<Linea> lineas, Runnable antesDeConfirmar, List<String> resultados) {
        try {
            ContextoEmpresa.ejecutarComo(e.id(), () -> new TransactionTemplate(tx).execute(s -> {
                OffsetDateTime ahora = OffsetDateTime.now();
                Resultado r = promocionesVenta.calcular(sede, ahora, lineas, "ultimo");
                promocionesVenta.registrarUso(venta, List.of(UUID.randomUUID()), sede, ahora, lineas, r);
                antesDeConfirmar.run();
                return null;
            }));
            resultados.add("OK");
        } catch (ErrorNegocio ex) {
            resultados.add(String.valueOf(ex.propiedades().get("motivo")));
        }
    }

    private static void dormir(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    @Test
    void accesoAPromociones() {
        String vendedor = usuario("Vendedor", Set.of("PRECIOS:VER", "VENTAS:CREAR"));
        assertThat(get_(CUPONES, vendedor).estado()).isEqualTo(200);
        assertThat(post_(CUPONES, vendedor, cupon("NUEVO", "MONTO", 5, Map.of())).estado()).isEqualTo(403);
        desactivarPrecios();
        assertThat(get_(PROMOCIONES, e.token()).estado()).isEqualTo(403);
        assertThat(get_(CUPONES, e.token()).estado()).isEqualTo(403);
    }
}
