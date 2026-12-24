package pe.gestion.almacenes;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.soporte.PruebaIntegracion;

/**
 * Cambio filtrar-almacenes-por-sede (issue #1): un usuario limitado a NORTE no ve almacenes, stock, kárdex ni
 * movimientos de CENTRO; de las demás sedes solo ve el total por sede en la disponibilidad.
 */
class AlmacenesPorSedeTest extends PruebaIntegracion {

    private EmpresaPrueba e;
    private String centro;
    private String norte;
    private String sur;
    private String tiendaCentro;
    private String almC;
    private String estanteE4;
    private String tiendaNorte;
    private String almN;
    private String martillo;
    private String ingresoCentro;
    private String ingresoNorte;
    private String delNorte;

    private JsonNode exigir(Respuesta r, int estado) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(estado);
        return r.cuerpo();
    }

    private String crear(String url, Map<String, ?> cuerpo) {
        return exigir(post_(url, e.token(), cuerpo), 201).path("id").asText();
    }

    private String ingreso(String almacenId, String ubicacionId, String producto, int cantidad) {
        Map<String, Object> m = new HashMap<>();
        m.put("almacenId", almacenId);
        if (ubicacionId != null) m.put("ubicacionId", ubicacionId);
        m.put("motivo", "COMPRA");
        m.put("lineas", List.of(Map.of("productoId", producto, "cantidad", cantidad, "costoUnitario", 1)));
        return crear("/api/v1/inventario/ingresos", m);
    }

    private String usuarioDeSede(String sedeId) {
        Set<String> permisos = new java.util.HashSet<>();
        get_("/api/v1/auth/sesiones/actual", e.token()).cuerpo().path("permisos").forEach(p -> permisos.add(p.asText()));
        permisos.remove("CONFIGURACION:TODAS_LAS_SEDES");
        String rol = crear("/api/v1/roles", Map.of("nombre", "Encargado", "permisos", permisos));
        String correo = "norte" + e.ruc() + "@empresa.test";
        Respuesta inv = invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", "Encargado Norte",
                "claveTemporal", CLAVE, "roles", Set.of(rol)));
        assertThat(inv.estado()).as(inv.cuerpo().toString()).isEqualTo(201);
        assertThat(put_("/api/v1/usuarios/" + inv.texto("id") + "/sedes", e.token(),
                Map.of("sedeIds", List.of(sedeId), "sedePorDefectoId", sedeId)).estado()).isEqualTo(200);
        return tokenEmpresa(correo, CLAVE, e.id());
    }

    private static List<String> textos(JsonNode lista, String campo) {
        List<String> r = new ArrayList<>();
        lista.forEach(n -> r.add(n.path(campo).asText()));
        return r;
    }

    @BeforeEach
    void preparar() {
        e = nuevaEmpresa();
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(), Map.of("plan", "PRO"))
                .estado()).isLessThan(300);
        for (JsonNode s : get_("/api/v1/sedes?todas=true", e.token()).cuerpo()) {
            if (s.path("principal").asBoolean()) centro = s.path("id").asText();
        }
        norte = crear("/api/v1/sedes", Map.of("codigo", "NORTE", "nombre", "Sede Norte"));
        sur = crear("/api/v1/sedes", Map.of("codigo", "SUR", "nombre", "Sede Sur"));
        tiendaCentro = get_("/api/v1/almacenes", e.token()).cuerpo().get(0).path("id").asText();
        almC = crear("/api/v1/almacenes", Map.of("codigo", "ALM-C", "nombre", "Almacén Centro", "tipo", "PRINCIPAL",
                "sedeId", centro));
        estanteE4 = crear("/api/v1/almacenes/" + almC + "/ubicaciones", Map.of("codigo", "E4", "nombre", "Estante 4"));
        tiendaNorte = crear("/api/v1/almacenes", Map.of("codigo", "T-NOR", "nombre", "Tienda Norte", "tipo", "TIENDA",
                "sedeId", norte));
        almN = crear("/api/v1/almacenes", Map.of("codigo", "ALM-N", "nombre", "Almacén Norte", "tipo", "SECUNDARIO",
                "sedeId", norte));
        martillo = crear("/api/v1/productos", Map.of("codigo", "MART-01", "nombre", "Martillo", "unidad", "UND",
                "costo", 1, "precio", 10));
        ingreso(tiendaCentro, null, martillo, 10);
        ingresoCentro = ingreso(almC, estanteE4, martillo, 30);
        ingresoNorte = ingreso(almN, null, martillo, 5);
        delNorte = usuarioDeSede(norte);
    }

    // ---------- Almacenes y ubicaciones ----------

    @Test
    void almacenesSoloDeMisSedes() {
        assertThat(textos(exigir(get_("/api/v1/almacenes", delNorte), 200), "codigo"))
                .containsExactlyInAnyOrder("T-NOR", "ALM-N");
        assertThat(textos(exigir(get_("/api/v1/almacenes?sedeId=" + norte, delNorte), 200), "codigo"))
                .containsExactlyInAnyOrder("T-NOR", "ALM-N");
        Respuesta ajena = get_("/api/v1/almacenes?sedeId=" + centro, delNorte);
        assertThat(ajena.estado()).isEqualTo(403);
        assertThat(ajena.codigo()).isEqualTo("SEDE_NO_PERMITIDA");

        assertThat(get_("/api/v1/almacenes/" + almC, delNorte).estado()).isEqualTo(404);
        assertThat(get_("/api/v1/almacenes/" + almN, delNorte).estado()).isEqualTo(200);

        // El dueño ve todas las sedes, y puede filtrar por una
        assertThat(textos(exigir(get_("/api/v1/almacenes", e.token()), 200), "codigo"))
                .contains("ALM-C", "T-NOR", "ALM-N");
        assertThat(textos(exigir(get_("/api/v1/almacenes?sedeId=" + centro, e.token()), 200), "codigo"))
                .doesNotContain("T-NOR", "ALM-N");
    }

    @Test
    void ubicacionesDeOtraSedeDan404() {
        assertThat(get_("/api/v1/almacenes/" + almC + "/ubicaciones", delNorte).estado()).isEqualTo(404);
        assertThat(get_("/api/v1/almacenes/" + almC + "/ubicaciones/" + estanteE4, delNorte).estado()).isEqualTo(404);
        assertThat(get_("/api/v1/almacenes/" + almC + "/ubicaciones/" + java.util.UUID.randomUUID(), delNorte)
                .estado()).isEqualTo(404);
        assertThat(get_("/api/v1/almacenes/" + almC + "/ubicaciones/" + estanteE4, e.token()).estado())
                .isEqualTo(200);
        assertThat(get_("/api/v1/almacenes/" + almN + "/ubicaciones", delNorte).estado()).isEqualTo(200);
    }

    // ---------- Stock ----------

    @Test
    void stockSoloDeMisSedes() {
        JsonNode s = exigir(get_("/api/v1/inventario/productos/" + martillo + "/stock", delNorte), 200);
        assertThat(s.path("total").decimalValue()).isEqualByComparingTo("5");
        assertThat(textos(s.path("detalle"), "almacenId")).containsExactly(almN);

        Respuesta ajena = get_("/api/v1/inventario/productos/" + martillo + "/stock?sedeId=" + centro, delNorte);
        assertThat(ajena.estado()).isEqualTo(403);
        assertThat(ajena.codigo()).isEqualTo("SEDE_NO_PERMITIDA");

        JsonNode todo = exigir(get_("/api/v1/inventario/productos/" + martillo + "/stock", e.token()), 200);
        assertThat(todo.path("total").decimalValue()).isEqualByComparingTo("45");
        JsonNode soloCentro = exigir(get_("/api/v1/inventario/productos/" + martillo + "/stock?sedeId=" + centro,
                e.token()), 200);
        assertThat(soloCentro.path("total").decimalValue()).isEqualByComparingTo("40");
    }

    // ---------- Disponibilidad y venta sin stock ----------

    @Test
    void disponibilidadDetallaMisSedesYTotalizaLasDemas() {
        JsonNode d = exigir(get_("/api/v1/inventario/productos/" + martillo + "/disponibilidad", delNorte), 200);
        assertThat(d.path("hayEnTienda").asBoolean()).isFalse();
        assertThat(textos(d.path("otrosLugares"), "almacenId")).containsExactly(almN);
        assertThat(d.path("otrasSedes")).hasSize(1);
        assertThat(d.path("otrasSedes").get(0).path("sedeId").asText()).isEqualTo(centro);
        assertThat(d.path("otrasSedes").get(0).path("cantidad").decimalValue()).isEqualByComparingTo("40");
        assertThat(d.toString()).doesNotContain(almC).doesNotContain("ALM-C").doesNotContain(estanteE4)
                .doesNotContain("Estante 4");
        assertThat(d.path("mensaje").asText()).contains("ALM-N").contains("40").doesNotContain("ALM-C");

        // Con acceso total, el detalle cubre todas las sedes y no hay totales aparte
        JsonNode todo = exigir(get_("/api/v1/inventario/productos/" + martillo + "/disponibilidad?sedeId=" + norte,
                e.token()), 200);
        assertThat(textos(todo.path("otrosLugares"), "almacenId")).contains(almC, almN, tiendaCentro);
        assertThat(todo.path("otrasSedes")).isEmpty();
    }

    @Test
    void transitoEntreOtrasSedesNoSeMuestra() {
        exigir(post_("/api/v1/inventario/traslados", e.token(), Map.of("almacenOrigenId", tiendaCentro,
                "sedeDestinoId", sur, "lineas", List.of(Map.of("productoId", martillo, "cantidad", 6)))), 201);
        exigir(post_("/api/v1/inventario/traslados", e.token(), Map.of("almacenOrigenId", tiendaCentro,
                "sedeDestinoId", norte, "lineas", List.of(Map.of("productoId", martillo, "cantidad", 4)))), 201);

        JsonNode d = exigir(get_("/api/v1/inventario/productos/" + martillo + "/disponibilidad", delNorte), 200);
        assertThat(d.path("enTransito")).hasSize(1);
        assertThat(d.path("enTransito").get(0).path("sedeDestinoId").asText()).isEqualTo(norte);
        // Todo lo de la empresa: 30 en ALM-C + 5 en ALM-N + 10 en tránsito
        assertThat(d.path("totalEmpresa").decimalValue()).isEqualByComparingTo("45");

        JsonNode todo = exigir(get_("/api/v1/inventario/productos/" + martillo + "/disponibilidad", e.token()), 200);
        assertThat(todo.path("enTransito")).hasSize(2);
    }

    @Test
    void ventaSinStockSoloDetallaMisSedes() {
        Respuesta r = post_("/api/v1/ventas", delNorte, Map.of(
                "lineas", List.of(Map.of("productoId", martillo, "cantidad", 1)),
                "pagos", List.of(Map.of("medioPago", "EFECTIVO", "monto", 10))));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("STOCK_INSUFICIENTE");
        assertThat(textos(r.cuerpo().path("lugaresConStock"), "almacenId")).containsExactly(almN);
        assertThat(r.cuerpo().path("otrasSedes").get(0).path("sedeId").asText()).isEqualTo(centro);
        assertThat(r.cuerpo().path("otrasSedes").get(0).path("cantidad").decimalValue()).isEqualByComparingTo("40");
        assertThat(r.cuerpo().toString()).doesNotContain("ALM-C").doesNotContain("Estante 4");
        assertThat(r.cuerpo().path("detail").asText()).contains("ALM-N").contains("40 en la sede PRINCIPAL");
    }

    // ---------- Kárdex, matriz y movimientos ----------

    @Test
    void kardexSoloDeMisSedes() {
        JsonNode k = exigir(get_("/api/v1/inventario/productos/" + martillo + "/kardex", delNorte), 200);
        assertThat(textos(k, "almacenId")).containsOnly(almN);
        assertThat(get_("/api/v1/inventario/productos/" + martillo + "/kardex?almacenId=" + almC, delNorte).estado())
                .isEqualTo(404);
        assertThat(get_("/api/v1/inventario/productos/" + martillo + "/kardex?almacenId=" + java.util.UUID.randomUUID(),
                e.token()).estado()).isEqualTo(404);
        assertThat(exigir(get_("/api/v1/inventario/productos/" + martillo + "/kardex", e.token()), 200))
                .hasSize(3);
    }

    @Test
    void matrizSoloDeMisSedes() {
        String modelo = crear("/api/v1/modelos-producto", Map.of("codigo", "POLO-BAS", "nombre", "Polo básico",
                "unidad", "UND", "precio", 40, "costo", 22, "atributos", List.of("TALLA", "COLOR")));
        JsonNode g = exigir(post_("/api/v1/modelos-producto/" + modelo + "/variantes/generacion", e.token(),
                Map.of("valores", Map.of("TALLA", List.of("S"), "COLOR", List.of("NEG")))), 200);
        String sNegro = g.path("creadas").get(0).path("id").asText();
        ingreso(almN, null, sNegro, 3);
        ingreso(almC, null, sNegro, 10);

        String url = "/api/v1/modelos-producto/" + modelo + "/matriz-stock";
        assertThat(exigir(get_(url, delNorte), 200).path("total").decimalValue()).isEqualByComparingTo("3");
        assertThat(exigir(get_(url, e.token()), 200).path("total").decimalValue()).isEqualByComparingTo("13");
        Respuesta ajeno = get_(url + "?almacenId=" + almC, delNorte);
        assertThat(ajeno.estado()).isEqualTo(400);
        assertThat(ajeno.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("almacenId");
        assertThat(exigir(get_(url + "?almacenId=" + almN, delNorte), 200).path("total").decimalValue())
                .isEqualByComparingTo("3");
    }

    @Test
    void movimientoDeOtraSedeDa404() {
        assertThat(get_("/api/v1/inventario/movimientos/" + ingresoCentro, delNorte).estado()).isEqualTo(404);
        JsonNode propio = exigir(get_("/api/v1/inventario/movimientos/" + ingresoNorte, delNorte), 200);
        assertThat(propio.path("lineas")).hasSize(1);
        assertThat(get_("/api/v1/inventario/movimientos/" + ingresoCentro, e.token()).estado()).isEqualTo(200);
    }
}
