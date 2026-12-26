package pe.gestion.inventario;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.soporte.PruebaIntegracion;

/** Cambio cuadrar-stock-al-revertir-y-mudar (issue #39): un movimiento se revierte una sola vez. */
class ReversionesInventarioTest extends PruebaIntegracion {

    private static final String I = "/api/v1/inventario/";

    private JsonNode ok(Respuesta r) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isBetween(200, 299);
        return r.cuerpo();
    }

    @Test
    void dosReversionesALaVezSoloAplicanUna() throws Exception {
        EmpresaPrueba e = nuevaEmpresa();
        String sede = null;
        for (JsonNode s : get_("/api/v1/sedes?todas=true", e.token()).cuerpo()) {
            if (s.path("principal").asBoolean()) sede = s.path("id").asText();
        }
        String almacen = ok(post_("/api/v1/almacenes", e.token(), Map.of("codigo", "ALM-R", "nombre", "R", "tipo",
                "SECUNDARIO", "sedeId", sede))).path("id").asText();
        String producto = ok(post_("/api/v1/productos", e.token(), Map.of("codigo", "MART", "nombre", "Martillo",
                "unidad", "UND", "costo", 7, "precio", 10))).path("id").asText();
        ok(post_(I + "ingresos", e.token(), Map.of("almacenId", almacen, "motivo", "COMPRA", "lineas",
                List.of(Map.of("productoId", producto, "cantidad", 20, "costoUnitario", 7)))));
        String ingreso = ok(post_(I + "ingresos", e.token(), Map.of("almacenId", almacen, "motivo", "COMPRA", "lineas",
                List.of(Map.of("productoId", producto, "cantidad", 10, "costoUnitario", 7))))).path("id").asText();

        // Otra conexión retiene el bloqueo del producto: las dos reversiones leen el movimiento y esperan juntas.
        UUID p = UUID.fromString(producto);
        long clave = p.getMostSignificantBits() ^ p.getLeastSignificantBits();
        try (Connection otra = DriverManager.getConnection(urlBase(baseDe(e.id())), "postgres", "");
             Statement st = otra.createStatement()) {
            st.execute("SELECT pg_advisory_lock(" + clave + ")");
            CompletableFuture<Respuesta> una = CompletableFuture.supplyAsync(
                    () -> post_(I + "movimientos/" + ingreso + "/reversion", e.token(), Map.of("observacion", "Error")));
            CompletableFuture<Respuesta> otraVez = CompletableFuture.supplyAsync(
                    () -> post_(I + "movimientos/" + ingreso + "/reversion", e.token(), Map.of("observacion", "Error")));
            Thread.sleep(1500);
            assertThat(una.isDone() || otraVez.isDone()).as("las dos esperan el bloqueo").isFalse();
            st.execute("SELECT pg_advisory_unlock(" + clave + ")");
            List<Integer> estados = List.of(una.get(30, TimeUnit.SECONDS).estado(),
                    otraVez.get(30, TimeUnit.SECONDS).estado());
            assertThat(estados).containsExactlyInAnyOrder(201, 409);
        }
        JsonNode stock = ok(get_(I + "productos/" + producto + "/stock", e.token()));
        assertThat(new BigDecimal(stock.path("total").asText())).as(stock.toString()).isEqualByComparingTo("20");
    }
}
