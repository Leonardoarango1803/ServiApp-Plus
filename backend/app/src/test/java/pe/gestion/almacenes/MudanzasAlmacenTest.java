package pe.gestion.almacenes;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.soporte.PruebaIntegracion;

/**
 * Cambio cuadrar-stock-al-revertir-y-mudar (issue #40): un almacén no cambia de sede ni queda cerrado mientras se mueve
 * su stock, con un traslado suyo en camino o mientras se cierra su sede.
 */
class MudanzasAlmacenTest extends PruebaIntegracion {

    private static final String I = "/api/v1/inventario/";
    private static final String A = "/api/v1/almacenes/";

    private EmpresaPrueba e;
    private String centro;
    private String martillo;

    private JsonNode ok(Respuesta r) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isBetween(200, 299);
        return r.cuerpo();
    }

    private String crear(String url, Map<String, ?> cuerpo) {
        return ok(post_(url, e.token(), cuerpo)).path("id").asText();
    }

    private void preparar() {
        e = nuevaEmpresa();
        ok(post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(), Map.of("plan", "PRO")));
        for (JsonNode s : get_("/api/v1/sedes?todas=true", e.token()).cuerpo()) {
            if (s.path("principal").asBoolean()) centro = s.path("id").asText();
        }
        martillo = crear("/api/v1/productos", Map.of("codigo", "MART", "nombre", "Martillo", "unidad", "UND", "costo", 7,
                "precio", 10));
    }

    private String sede(String codigo) {
        return crear("/api/v1/sedes", Map.of("codigo", codigo, "nombre", codigo));
    }

    private String almacen(String codigo, String sede) {
        return crear("/api/v1/almacenes", Map.of("codigo", codigo, "nombre", codigo, "tipo", "SECUNDARIO", "sedeId", sede));
    }

    private Respuesta mover(String ruta, String almacen, int cantidad) {
        return post_(I + ruta, e.token(), Map.of("almacenId", almacen, "motivo", ruta.equals("ingresos") ? "COMPRA"
                : "MERMA", "lineas", List.of(Map.of("productoId", martillo, "cantidad", cantidad, "costoUnitario", 7))));
    }

    private Respuesta mudar(String almacen, String sede) {
        return put_(A + almacen, e.token(), Map.of("codigo", "X", "nombre", "Mudado", "tipo", "SECUNDARIO", "sedeId", sede));
    }

    private JsonNode almacen(String id) {
        return ok(get_(A + id, e.token()));
    }

    private BigDecimal stockEn(String almacen) {
        BigDecimal total = BigDecimal.ZERO;
        for (JsonNode d : ok(get_(I + "productos/" + martillo + "/stock", e.token())).path("detalle")) {
            if (d.path("almacenId").asText().equals(almacen)) total = total.add(new BigDecimal(d.path("cantidad").asText()));
        }
        return total;
    }

    private static CompletableFuture<Respuesta> enEspera(String nombre, Supplier<Respuesta> caso) throws Exception {
        CompletableFuture<Respuesta> r = CompletableFuture.supplyAsync(caso);
        Thread.sleep(1500);
        assertThat(r.isDone()).as(nombre + " espera").isFalse();
        return r;
    }

    @Test
    void noSeMudaConUnTrasladoEnCamino() {
        preparar();
        String miraflores = sede("MIRAFLORES");
        crear("/api/v1/almacenes", Map.of("codigo", "T-MIR", "nombre", "Tienda", "tipo", "TIENDA", "sedeId", miraflores));
        String norte = sede("NORTE");
        String alm = almacen("ALM-X", centro);
        ok(mover("ingresos", alm, 5));
        String traslado = crear(I + "traslados", Map.of("almacenOrigenId", alm, "sedeDestinoId", miraflores,
                "lineas", List.of(Map.of("productoId", martillo, "cantidad", 5))));

        Respuesta enCamino = mudar(alm, norte);
        assertThat(enCamino.estado()).as(enCamino.cuerpo().toString()).isEqualTo(409);
        assertThat(enCamino.cuerpo().path("detail").asText()).contains("traslado");
        assertThat(almacen(alm).path("sedeId").asText()).isEqualTo(centro);

        ok(post_(I + "traslados/" + traslado + "/recepcion", e.token(), Map.of()));
        ok(mudar(alm, norte));
        assertThat(almacen(alm).path("sedeId").asText()).isEqualTo(norte);
    }

    @Test
    void unIngresoQueEsperaAUnaMudanzaSeRechaza() throws Exception {
        preparar();
        String norte = sede("NORTE");
        String alm = almacen("ALM-N", norte);
        try (Connection otra = DriverManager.getConnection(urlBase(baseDe(e.id())), "postgres", "");
             Statement st = otra.createStatement()) {
            otra.setAutoCommit(false);
            st.execute("UPDATE almacen SET sede_id = '" + centro + "' WHERE id = '" + alm + "'");
            CompletableFuture<Respuesta> ingreso = enEspera("el ingreso", () -> mover("ingresos", alm, 5));
            otra.commit();
            Respuesta r = ingreso.get(30, TimeUnit.SECONDS);
            assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(409);
            assertThat(r.codigo()).isEqualTo("ALMACEN_CAMBIO");
        }
        assertThat(almacen(alm).path("sedeId").asText()).isEqualTo(centro);
        assertThat(stockEn(alm)).isEqualByComparingTo("0");
    }

    @Test
    void unaMudanzaQueEsperaAUnIngresoSeRechaza() throws Exception {
        preparar();
        String norte = sede("NORTE");
        String alm = almacen("ALM-N", norte);
        // Deja la fila de stock en cero: el almacén está vacío y se puede mudar.
        ok(mover("ingresos", alm, 5));
        ok(mover("salidas", alm, 5));
        try (Connection otra = DriverManager.getConnection(urlBase(baseDe(e.id())), "postgres", "");
             Statement st = otra.createStatement()) {
            otra.setAutoCommit(false);
            // Retiene la fila de stock: el ingreso empieza y se detiene al escribirla.
            st.execute("SELECT * FROM stock WHERE almacen_id = '" + alm + "' FOR UPDATE");
            CompletableFuture<Respuesta> ingreso = enEspera("el ingreso", () -> mover("ingresos", alm, 5));
            CompletableFuture<Respuesta> mudanza = enEspera("la mudanza", () -> mudar(alm, centro));
            otra.commit();
            Respuesta r = ingreso.get(30, TimeUnit.SECONDS);
            assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
            Respuesta m = mudanza.get(30, TimeUnit.SECONDS);
            assertThat(m.estado()).as(m.cuerpo().toString()).isEqualTo(409);
        }
        assertThat(almacen(alm).path("sedeId").asText()).isEqualTo(norte);
        assertThat(stockEn(alm)).isEqualByComparingTo("5");
    }

    @Test
    void elCierreDeUnaSedeNoDeshaceUnaMudanzaQueSale() throws Exception {
        preparar();
        String norte = sede("NORTE");
        String sur = sede("SUR");
        String alm = almacen("ALM-S", sur);
        Respuesta cierre;
        try (Connection otra = DriverManager.getConnection(urlBase(baseDe(e.id())), "postgres", "");
             Statement st = otra.createStatement()) {
            otra.setAutoCommit(false);
            st.execute("UPDATE almacen SET sede_id = '" + norte + "' WHERE id = '" + alm + "'");
            CompletableFuture<Respuesta> r = enEspera("el cierre",
                    () -> patch_("/api/v1/sedes/" + sur + "/estado", e.token(), Map.of("activo", false)));
            otra.commit();
            cierre = r.get(30, TimeUnit.SECONDS);
        }
        assertThat(cierre.estado()).as(cierre.cuerpo().toString()).isEqualTo(200);
        assertThat(cierre.cuerpo().path("activo").asBoolean()).isFalse();
        JsonNode a = almacen(alm);
        assertThat(a.path("sedeId").asText()).isEqualTo(norte);
        assertThat(a.path("activo").asBoolean()).isTrue();
    }

    @Test
    void unaMudanzaQueEntraAUnaSedeQueSeCierraSeRechaza() throws Exception {
        preparar();
        String norte = sede("NORTE");
        String sur = sede("SUR");
        String alm = almacen("ALM-N", norte);
        Respuesta mudanza;
        try (Connection otra = DriverManager.getConnection(urlBase(baseDe(e.id())), "postgres", "");
             Statement st = otra.createStatement()) {
            otra.setAutoCommit(false);
            st.execute("UPDATE sede SET activo = false WHERE id = '" + sur + "'");
            CompletableFuture<Respuesta> r = enEspera("la mudanza", () -> mudar(alm, sur));
            otra.commit();
            mudanza = r.get(30, TimeUnit.SECONDS);
        }
        assertThat(mudanza.estado()).as(mudanza.cuerpo().toString()).isEqualTo(409);
        assertThat(mudanza.codigo()).isEqualTo("SEDE_INACTIVA");
        JsonNode a = almacen(alm);
        assertThat(a.path("sedeId").asText()).isEqualTo(norte);
        assertThat(a.path("activo").asBoolean()).isTrue();
    }
}
