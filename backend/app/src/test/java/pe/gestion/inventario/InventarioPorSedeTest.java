package pe.gestion.inventario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.soporte.PruebaIntegracion;

/**
 * Cambio limitar-caja-e-inventario-por-sede (issue #15): un usuario limitado a NORTE no cambia los almacenes de CENTRO,
 * no mueve su stock y no ve sus movimientos al repetir una clave.
 */
class InventarioPorSedeTest extends PruebaIntegracion {

    private static final String I = "/api/v1/inventario/";
    private static final String A = "/api/v1/almacenes/";

    private EmpresaPrueba e;
    private String centro;
    private String norte;
    private String almC;
    private String almC2;
    private String almN;
    private String almN2;
    private String martillo;
    private String ingresoCentro;
    private String delNorte;

    private JsonNode ok(Respuesta r) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isBetween(200, 299);
        return r.cuerpo();
    }

    private String crear(String url, Map<String, ?> cuerpo) {
        return ok(post_(url, e.token(), cuerpo)).path("id").asText();
    }

    private static void prohibidas(Map<String, Supplier<Respuesta>> casos) {
        List<String> fallas = new ArrayList<>();
        casos.forEach((nombre, caso) -> {
            Respuesta r = caso.get();
            if (r.estado() != 403 || !"SEDE_NO_PERMITIDA".equals(r.codigo())) {
                fallas.add(nombre + ": " + r.estado() + " " + r.cuerpo());
            }
        });
        assertThat(fallas).isEmpty();
    }

    private String usuarioDe(String nombre, String... sedes) {
        Set<String> permisos = new HashSet<>();
        get_("/api/v1/auth/sesiones/actual", e.token()).cuerpo().path("permisos").forEach(p -> permisos.add(p.asText()));
        permisos.remove("CONFIGURACION:TODAS_LAS_SEDES");
        String rol = crear("/api/v1/roles", Map.of("nombre", "Rol " + nombre, "permisos", permisos));
        String correo = nombre + e.ruc() + "@empresa.test";
        String id = ok(invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", nombre, "claveTemporal", CLAVE,
                "roles", Set.of(rol)))).path("id").asText();
        ok(put_("/api/v1/usuarios/" + id + "/sedes", e.token(), Map.of("sedeIds", List.of(sedes), "sedePorDefectoId",
                sedes[0])));
        return tokenEmpresa(correo, CLAVE, e.id());
    }

    private String almacen(String codigo, String sede) {
        return crear("/api/v1/almacenes", Map.of("codigo", codigo, "nombre", codigo, "tipo", "SECUNDARIO", "sedeId", sede));
    }

    private Respuesta mover(String ruta, String token, String clave, String almacen, String motivo) {
        var p = post(I + ruta);
        if (clave != null) p.header("Idempotency-Key", clave);
        return ejecutar(p, token, Map.of("almacenId", almacen, "motivo", motivo, "lineas",
                List.of(Map.of("productoId", martillo, "cantidad", 2, "costoUnitario", 7))));
    }

    private Respuesta csv(String token, String almacen, String texto) {
        MockMultipartFile f = new MockMultipartFile("archivo", "c.csv", "text/csv", texto.getBytes(StandardCharsets.UTF_8));
        return ejecutar(multipart(I + "ingresos/csv").file(f).param("almacenId", almacen).param("motivo", "COMPRA"), token,
                null);
    }

    private Respuesta transferir(String token, String origen, String destino) {
        return post_(I + "transferencias", token, Map.of("origenAlmacenId", origen, "destinoAlmacenId", destino,
                "lineas", List.of(Map.of("productoId", martillo, "cantidad", 1))));
    }

    private Respuesta ajustar(String token, String almacen) {
        return post_(I + "ajustes", token, Map.of("almacenId", almacen, "motivo", "CONTEO", "conteos",
                List.of(Map.of("productoId", martillo, "cantidadContada", 1))));
    }

    private JsonNode kardex() {
        return ok(get_(I + "productos/" + martillo + "/kardex", e.token()));
    }

    private Map<String, Object> ficha(String nombre, String sede) {
        return Map.of("codigo", "X", "nombre", nombre, "tipo", "SECUNDARIO", "sedeId", sede);
    }

    @BeforeEach
    void preparar() {
        e = nuevaEmpresa();
        ok(post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(), Map.of("plan", "PRO")));
        for (JsonNode s : get_("/api/v1/sedes?todas=true", e.token()).cuerpo()) {
            if (s.path("principal").asBoolean()) centro = s.path("id").asText();
        }
        norte = crear("/api/v1/sedes", Map.of("codigo", "NORTE", "nombre", "Norte"));
        almC = almacen("ALM-C", centro);
        almC2 = almacen("ALM-C2", centro);
        almN = almacen("ALM-N", norte);
        almN2 = almacen("ALM-N2", norte);
        martillo = crear("/api/v1/productos", Map.of("codigo", "MART", "nombre", "Martillo", "unidad", "UND", "costo", 7,
                "precio", 10));
        ingresoCentro = ok(mover("ingresos", e.token(), "clave-c", almC, "COMPRA")).path("id").asText();
        delNorte = usuarioDe("norte", norte);
        ok(mover("ingresos", delNorte, "clave-n", almN, "COMPRA"));
    }

    @Test
    void movimientosEnAlmacenesDeOtraSede() {
        JsonNode antes = kardex();
        Map<String, Supplier<Respuesta>> casos = new LinkedHashMap<>();
        casos.put("ingreso", () -> mover("ingresos", delNorte, null, almC, "COMPRA"));
        casos.put("masivo", () -> post_(I + "ingresos/masivo", delNorte, Map.of("almacenId", almC, "motivo", "COMPRA",
                "lineas", List.of(Map.of("codigo", "NO-EXISTE", "cantidad", 1)))));
        casos.put("archivo", () -> csv(delNorte, almC, "MART,1,7\n"));
        casos.put("archivo con errores", () -> csv(delNorte, almC, "NO-EXISTE,x\n"));
        casos.put("salida", () -> mover("salidas", delNorte, null, almC, "MERMA"));
        casos.put("ajuste", () -> ajustar(delNorte, almC));
        casos.put("transferencia ajena", () -> transferir(delNorte, almC, almC2));
        casos.put("traer", () -> transferir(delNorte, almC, almN));
        casos.put("llevar", () -> transferir(delNorte, almN, almC));
        casos.put("revertir", () -> post_(I + "movimientos/" + ingresoCentro + "/reversion", delNorte, Map.of()));
        prohibidas(casos);
        ok(patch_(A + almC2 + "/estado", e.token(), Map.of("activo", false)));
        prohibidas(Map.of("almacén desactivado", () -> mover("ingresos", delNorte, null, almC2, "COMPRA"),
                "despachar desde él", () -> post_(I + "traslados", delNorte, Map.of("almacenOrigenId", almC2,
                        "sedeDestinoId", norte, "lineas", List.of(Map.of("productoId", martillo, "cantidad", 1))))));
        assertThat(kardex()).isEqualTo(antes);

        // En su sede sí puede
        String suyo = ok(mover("ingresos", delNorte, null, almN, "COMPRA")).path("id").asText();
        ok(post_(I + "movimientos/" + suyo + "/reversion", delNorte, Map.of()));
        ok(csv(delNorte, almN, "MART,1,7\n"));
        ok(transferir(delNorte, almN, almN2));
        ok(mover("salidas", delNorte, null, almN, "MERMA"));
        ok(ajustar(delNorte, almN));
        assertThat(post_(I + "movimientos/" + UUID.randomUUID() + "/reversion", delNorte, Map.of()).estado()).isEqualTo(404);
        assertThat(mover("ingresos", delNorte, null, UUID.randomUUID().toString(), "COMPRA").estado()).isEqualTo(400);
        // Quien tiene todas las sedes puede en cualquiera
        ok(post_(I + "movimientos/" + ingresoCentro + "/reversion", e.token(), Map.of()));
    }

    @Test
    void repetirUnaClaveDeOtraSede() {
        JsonNode antes = kardex();
        for (String almacen : List.of(almC, almN)) {
            Respuesta r = mover("ingresos", delNorte, "clave-c", almacen, "COMPRA");
            assertThat(r.codigo()).as(r.cuerpo().toString()).isEqualTo("SEDE_NO_PERMITIDA");
            assertThat(r.cuerpo().toString()).doesNotContain("MART", martillo, ingresoCentro);
        }
        Respuesta propia = mover("ingresos", delNorte, "clave-n", almN, "COMPRA");
        assertThat(propia.estado()).isEqualTo(200);
        assertThat(propia.cuerpo().path("lineas")).hasSize(1);
        assertThat(mover("ingresos", e.token(), "clave-c", almC, "COMPRA").estado()).isEqualTo(200);
        assertThat(kardex()).isEqualTo(antes);
    }

    @Test
    void movimientoConLineasDeDosSedes() {
        var p = post(I + "transferencias").header("Idempotency-Key", "clave-t");
        Map<String, Object> datos = Map.of("origenAlmacenId", almN, "destinoAlmacenId", almN2, "lineas",
                List.of(Map.of("productoId", martillo, "cantidad", 2)));
        String id = ok(ejecutar(p, delNorte, datos)).path("id").asText();
        ok(mover("salidas", delNorte, null, almN2, "MERMA"));
        ok(put_(A + almN2, e.token(), ficha("Mudado", centro)));
        JsonNode antes = kardex();
        prohibidas(Map.of("revertir", () -> post_(I + "movimientos/" + id + "/reversion", delNorte, Map.of())));
        Respuesta otraVez = ejecutar(post(I + "transferencias").header("Idempotency-Key", "clave-t"), delNorte, datos);
        assertThat(otraVez.estado()).as(otraVez.cuerpo().toString()).isEqualTo(200);
        assertThat(otraVez.cuerpo().path("lineas")).hasSize(1);
        assertThat(otraVez.cuerpo().path("lineas").get(0).path("almacenId").asText()).isEqualTo(almN);
        assertThat(kardex()).isEqualTo(antes);
    }

    @Test
    void movimientoSinLineas() {
        // Como el de un traslado del que no llegó nada
        String id = UUID.randomUUID().toString();
        sql(baseDe(e.id()), "INSERT INTO movimiento (id, tipo, motivo, fecha, documento_ref, revertido, creado_en) "
                + "SELECT '" + id + "', tipo, motivo, fecha, 'TR-CENTRO-000001', false, creado_en FROM movimiento "
                + "WHERE id = '" + ingresoCentro + "'");
        assertThat(get_(I + "movimientos/" + id, delNorte).estado()).isEqualTo(404);
        prohibidas(Map.of("revertir", () -> post_(I + "movimientos/" + id + "/reversion", delNorte, Map.of())));
        ok(get_(I + "movimientos/" + id, e.token()));
    }

    @Test
    void unaSedeCerradaNoMueveMercaderia() {
        ok(mover("salidas", delNorte, null, almN, "MERMA"));
        ok(patch_("/api/v1/sedes/" + norte + "/estado", e.token(), Map.of("activo", false)));
        Respuesta r = mover("ingresos", e.token(), null, almN, "COMPRA");
        assertThat(r.estado()).isEqualTo(409);
        assertThat(r.codigo()).isEqualTo("SEDE_INACTIVA");
    }

    @Test
    void almacenesYNivelesDeOtraSede() {
        JsonNode almacen = ok(get_(A + almC2, e.token()));
        JsonNode niveles = ok(get_(A + "niveles", e.token()));
        Map<String, Supplier<Respuesta>> casos = new LinkedHashMap<>();
        casos.put("editar", () -> put_(A + almC2, delNorte, ficha("Otro", centro)));
        casos.put("traer a mi sede", () -> put_(A + almC2, delNorte, ficha("Mío", norte)));
        casos.put("mandar a otra", () -> put_(A + almN2, delNorte, ficha("ALM-N2", centro)));
        casos.put("desactivar", () -> patch_(A + almC2 + "/estado", delNorte, Map.of("activo", false)));
        casos.put("niveles", () -> put_(A + "niveles", delNorte, Map.of("niveles", List.of("Zona", "Pasillo", "Estante",
                "Caja", "Bolsa"))));
        prohibidas(casos);
        assertThat(ok(get_(A + almC2, e.token()))).isEqualTo(almacen);
        assertThat(ok(get_(A + "niveles", delNorte))).isEqualTo(niveles);
        ok(put_(A + almN2, delNorte, ficha("Depósito", norte)));
        ok(patch_(A + almN2 + "/estado", delNorte, Map.of("activo", false)));
        ok(put_(A + "niveles", e.token(), Map.of("niveles", List.of("Zona", "Pasillo", "Estante", "Caja", "Bolsa"))));
    }

    @Test
    void unaMudanzaSimultaneaDelAlmacenNoSePierde() throws Exception {
        String base = baseDe(e.id());
        Map<String, Supplier<Respuesta>> casos = new LinkedHashMap<>();
        casos.put("editar", () -> put_(A + almN2, delNorte, ficha("Depósito", norte)));
        casos.put("desactivar", () -> patch_(A + almN2 + "/estado", delNorte, Map.of("activo", false)));
        casos.put("medir", () -> put_(A + almN2 + "/medidas", delNorte, Map.of("ancho", 5, "alto", 3, "profundidad", 4)));
        for (var caso : casos.entrySet()) {
            sql(base, "UPDATE almacen SET sede_id = '" + norte + "' WHERE id = '" + almN2 + "'");
            try (Connection otra = DriverManager.getConnection(urlBase(base), "postgres", "");
                 Statement st = otra.createStatement()) {
                otra.setAutoCommit(false);
                st.execute("UPDATE almacen SET sede_id = '" + centro + "' WHERE id = '" + almN2 + "'");
                CompletableFuture<Respuesta> r = CompletableFuture.supplyAsync(caso.getValue());
                Thread.sleep(1500);
                assertThat(r.isDone()).as(caso.getKey() + " espera").isFalse();
                otra.commit();
                Respuesta fin = r.get(30, TimeUnit.SECONDS);
                assertThat(fin.codigo()).as(caso.getKey() + " " + fin.cuerpo()).isEqualTo("SEDE_NO_PERMITIDA");
            }
            assertThat(ok(get_(A + almN2, e.token())).path("sedeId").asText()).isEqualTo(centro);
        }
    }

    @Test
    void trasladosDeOtraSedeNoRevelanSuEstado() {
        String sur = crear("/api/v1/sedes", Map.of("codigo", "SUR", "nombre", "Sur"));
        String t = crear(I + "traslados", Map.of("almacenOrigenId", almC, "sedeDestinoId", sur, "lineas",
                List.of(Map.of("productoId", martillo, "cantidad", 1))));
        ok(post_(I + "traslados/" + t + "/anulacion", e.token(), Map.of("motivo", "Error")));
        prohibidas(Map.of("recibir", () -> post_(I + "traslados/" + t + "/recepcion", delNorte, Map.of())));
        List<Map<String, Object>> una = List.of(Map.of("productoId", martillo, "cantidad", 1));
        String pedida = crear(I + "solicitudes-traslado", Map.of("sedeSolicitanteId", sur, "sedeOrigenId", centro,
                "lineas", una));
        ok(post_(I + "solicitudes-traslado/" + pedida + "/rechazo", e.token(), Map.of("motivo", "Sin stock")));
        Respuesta r = post_(I + "traslados", delNorte, Map.of("almacenOrigenId", almN, "sedeDestinoId", sur,
                "solicitudId", pedida, "lineas", una));
        assertThat(r.cuerpo().toString()).doesNotContain("RECHAZADA");
        assertThat(r.estado()).as(r.cuerpo().toString()).isIn(400, 403, 404);
    }
}
