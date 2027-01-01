package pe.gestion.reportes;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.api.FuenteReporte;
import pe.gestion.plataforma.modulos.SincronizadorModulos;

/** Cambio permiso-costos-y-ganancia: los reportes no entregan costos ni ganancia sin INVENTARIO:COSTOS. */
class ReportesCostosTest extends PruebaReportes {

    private static final String COSTOS = "INVENTARIO:COSTOS";

    @Autowired
    List<FuenteReporte> publicadas;

    @Autowired
    SincronizadorModulos sincronizador;

    private String encargada() {
        return usuario("Encargada", Set.of("REPORTES:VER", "VENTAS:VER", "INVENTARIO:VER"));
    }

    private String disenadora() {
        return usuario("Disena", Set.of("REPORTES:VER", "REPORTES:DISENAR", "VENTAS:VER", "INVENTARIO:VER"));
    }

    private String contadora() {
        return usuario("Contadora", Set.of("REPORTES:VER", "VENTAS:VER", COSTOS));
    }

    /** 3 polos de 40.00 con costo 22.13: venta 120.00, costo 66.39, margen 53.61. */
    private void ventas() {
        String polos = categoria("Polos", null);
        String gorras = categoria("Gorras", null);
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(producto("POLO", 22.13, 40, polos, 30), 3)), null, 120)),
                201);
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(producto("GORRA", 1, 45, gorras, 30), 2)), null, 90)),
                201);
    }

    private static Map<String, Object> ventasYMargen() {
        return diseno(List.of(col("categoria"), col("ventaNeta", "agregado", "SUMA"),
                        col("margen", "agregado", "SUMA"), col("margenPct", "formula", "margen / ventaNeta * 100")),
                "agrupar", List.of("categoria"), "orden", List.of(orden("margen", "ASC")),
                "grafico", Map.of("tipo", "BARRAS", "series", List.of("ventaNeta", "margen")));
    }

    private JsonNode correr(String id, String token) {
        return exigir(post_(REPORTES + "/" + id + "/ejecucion", token, Map.of()), 200);
    }

    private static List<String> columnas(JsonNode r) {
        return elementos(r.path("columnas")).stream().map(c -> c.path("codigo").asText()).toList();
    }

    private static void rechazado(Respuesta r) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(403);
        assertThat(r.codigo()).isEqualTo("COSTOS_NO_PERMITIDOS");
    }

    private Descarga exportar(String id, String formato, String token) {
        try {
            var r = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                    .post(REPORTES + "/" + id + "/exportacion?formato=" + formato)
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON).content("{}")).andReturn().getResponse();
            return new Descarga(r.getStatus(), r.getContentType(), r.getHeader("Content-Disposition"),
                    r.getContentAsByteArray());
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    // ---------- Fuentes ----------

    private List<String> campos(String token, String fuente) {
        for (JsonNode f : exigir(get_(REPORTES + "/fuentes", token), 200)) {
            if (f.path("codigo").asText().equals(fuente)) {
                return elementos(f.path("campos")).stream().map(c -> c.path("codigo").asText()).toList();
            }
        }
        throw new AssertionError("Sin la fuente " + fuente);
    }

    @Test
    void catalogoSegunElPermiso() {
        String encargada = encargada();
        assertThat(campos(encargada, "VENTAS_LINEAS")).contains("ventaNeta", "precioUnitario")
                .doesNotContain("costo", "margen", "ventaSinCosto")
                .hasSize(campos(e.token(), "VENTAS_LINEAS").size() - 3);
        assertThat(campos(encargada, "STOCK")).contains("cantidad", "valorPrecio")
                .doesNotContain("costoPromedio", "valorCosto").hasSize(campos(e.token(), "STOCK").size() - 2);
        assertThat(campos(encargada, "KARDEX")).contains("entrada", "saldo")
                .doesNotContain("costoUnitario", "importe", "costoPromedio")
                .hasSize(campos(e.token(), "KARDEX").size() - 3);
        assertThat(campos(contadora(), "VENTAS_LINEAS")).contains("costo", "margen", "ventaSinCosto");
    }

    /** Una fuente nueva con un campo que suena a costo debe marcarlo; compras muestra lo que se pagó y no lo marca. */
    @Test
    void todasLasFuentesMarcanSusCostos() {
        List<String> marcados = new ArrayList<>();
        List<String> sospechosos = new ArrayList<>();
        Pattern nombre = Pattern.compile("cost|margen|ganancia|utilidad|valor", Pattern.CASE_INSENSITIVE);
        for (FuenteReporte f : publicadas) {
            for (FuenteReporte.Campo c : f.campos()) {
                String codigo = f.codigo() + "." + c.codigo();
                if (c.costo()) marcados.add(codigo);
                else if (nombre.matcher(c.codigo() + " " + c.etiqueta() + " " + c.columna()).find()) {
                    sospechosos.add(codigo);
                }
            }
        }
        assertThat(marcados).containsExactlyInAnyOrder("VENTAS_LINEAS.costo", "VENTAS_LINEAS.margen",
                "VENTAS_LINEAS.ventaSinCosto",
                "STOCK.costoPromedio", "STOCK.valorCosto", "KARDEX.costoUnitario", "KARDEX.importe",
                "KARDEX.costoPromedio");
        assertThat(sospechosos).containsExactlyInAnyOrder("STOCK.valorPrecio", "COMPRAS_LINEAS.costoUnitario");
    }

    // ---------- Permiso ----------

    @Test
    void elAdministradorLoRecibeYLosDemasRolesNo() {
        assertThat(textos(get_("/api/v1/auth/sesiones/actual", e.token()).cuerpo().path("permisos"))).contains(COSTOS);
        assertThat(textos(get_("/api/v1/auth/sesiones/actual", encargada()).cuerpo().path("permisos")))
                .doesNotContain(COSTOS);

        // Una empresa que ya existía lo recibe al sincronizar sus módulos.
        String base = baseDe(e.id());
        sql(base, "DELETE FROM rol_permiso WHERE permiso = '" + COSTOS + "'");
        sincronizador.sincronizar(e.id());
        assertThat(filas(base, "SELECT r.nombre FROM rol_permiso p JOIN rol r ON r.id = p.rol_id WHERE p.permiso = '"
                + COSTOS + "'")).extracting(f -> f.get("nombre")).containsExactly("Administrador");
    }

    @Test
    void enElPlanBasicoTambienSePuedeDar() {
        exigir(post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(), Map.of("plan", "BASICO")),
                200);
        assertThat(post_("/api/v1/roles", tokenEmpresa(e.adminCorreo(), CLAVE, e.id()),
                Map.of("nombre", "Contadora", "permisos", Set.of("VENTAS:REPORTE", COSTOS))).estado()).isEqualTo(201);
    }

    // ---------- Ejecución ----------

    @Test
    void ejecutarSinCostos() {
        ventas();
        String id = guardar("Ventas y margen", "VENTAS_LINEAS", ventasYMargen());
        JsonNode r = correr(id, encargada());
        assertThat(columnas(r)).containsExactly("categoria", "ventaNeta");
        // Sin el orden por margen queda el de la agrupación; por margen saldría primero Polos.
        assertThat(filasTexto(r)).containsExactly("DETALLE:Gorras|90", "DETALLE:Polos|120", "TOTAL:|210");
        assertThat(textos(r.path("totales"))).containsExactly("", "210");
        assertThat(elementos(r.path("grafico").path("series"))).extracting(s -> s.path("nombre").asText())
                .containsExactly("Venta neta");
        assertThat(r.path("costosOcultos").asBoolean()).isTrue();
        assertThat(r.toString()).doesNotContain("53.61", "66.39", "margen", "Margen");

        JsonNode completa = correr(id, contadora());
        assertThat(columnas(completa)).containsExactly("categoria", "ventaNeta", "margen", "margenPct");
        assertThat(filasTexto(completa)).first().asString().startsWith("DETALLE:Polos|120|53.61");
        assertThat(completa.path("costosOcultos").asBoolean(true)).isFalse();
        // El reporte guardado no cambió.
        assertThat(exigir(get_(REPORTES + "/" + id, e.token()), 200).path("definicion").path("columnas")).hasSize(4);
    }

    @Test
    void ejecutarSinAgruparNiTotalesDeCosto() {
        ventas();
        String id = guardar("Detalle", "VENTAS_LINEAS", diseno(List.of(col("producto"),
                        col("ventaNeta", "total", "SUMA"), col("costo", "total", "SUMA")),
                "filtros", List.of(filtro("margen", "MENOR", "valor", 60)),
                "orden", List.of(orden("producto", "ASC"))));
        assertThat(filasTexto(correr(id, e.token()))).containsExactly("DETALLE:Producto POLO|120|66.39");
        JsonNode r = correr(id, encargada());
        // El filtro por margen no se aplica: diría qué productos ganan poco.
        assertThat(filasTexto(r)).containsExactly("DETALLE:Producto GORRA|90", "DETALLE:Producto POLO|120");
        assertThat(textos(r.path("totales"))).containsExactly("", "210");
        assertThat(r.path("costosOcultos").asBoolean()).isTrue();
    }

    @Test
    void agrupadoQueSoloConservaElGrupo() {
        ventas();
        String id = guardar("Margen por categoría", "VENTAS_LINEAS", diseno(List.of(col("categoria"),
                col("margen", "agregado", "SUMA")), "agrupar", List.of("categoria"),
                "grafico", Map.of("tipo", "TORTA", "series", List.of("margen"))));
        JsonNode r = correr(id, encargada());
        assertThat(filasTexto(r)).startsWith("DETALLE:Gorras", "DETALLE:Polos");
        assertThat(r.hasNonNull("grafico")).isFalse();
    }

    @Test
    void reportesQueSoloTratanDeCostos() {
        ventas();
        String valor = guardar("Valor del stock", "STOCK", diseno(List.of(col("valorCosto", "total", "SUMA"))));
        String porCosto = guardar("Por costo", "STOCK", diseno(List.of(col("costoPromedio"),
                col("cantidad", "agregado", "SUMA")), "agrupar", List.of("costoPromedio")));
        guardar("Stock", "STOCK", diseno(List.of(col("producto"), col("cantidad"), col("valorCosto"))));
        String encargada = encargada();
        JsonNode lista = exigir(get_(REPORTES, encargada), 200);
        assertThat(elementos(lista)).extracting(r -> r.path("nombre").asText()).containsExactly("Stock");
        for (String id : List.of(valor, porCosto)) {
            assertThat(get_(REPORTES + "/" + id, encargada).estado()).isEqualTo(403);
            assertThat(post_(REPORTES + "/" + id + "/ejecucion", encargada, Map.of()).estado()).isEqualTo(403);
            assertThat(exportar(id, "csv", encargada).estado()).isEqualTo(403);
        }
        assertThat(elementos(exigir(get_(REPORTES, e.token()), 200))).hasSize(3);
    }

    @Test
    void unDisenoDanadoNoTumbaLaLista() {
        guardar("Bueno", "VENTAS_LINEAS", diseno(List.of(col("producto"))));
        String danado = guardar("Danado", "VENTAS_LINEAS", ventasYMargen());
        String encargada = encargada();
        for (String definicion : List.of("null", "{\"columnas\": [null]}",
                "{\"columnas\": [{\"codigo\": \"margen\"}, {\"codigo\": \"x\", \"formula\": \"(\"}]}")) {
            sql(baseDe(e.id()), "UPDATE reporte SET definicion = '" + definicion + "' WHERE id = '" + danado + "'");
            assertThat(elementos(exigir(get_(REPORTES, encargada), 200))).as(definicion)
                    .extracting(r -> r.path("nombre").asText()).containsExactly("Bueno");
            assertThat(elementos(exigir(get_(REPORTES, e.token()), 200))).hasSize(2);
        }
    }

    // ---------- Armar y filtrar ----------

    @Test
    void usarUnCostoAlArmarOFiltrar() {
        ventas();
        String simple = guardar("Ventas", "VENTAS_LINEAS", diseno(List.of(col("producto"), col("ventaNeta"))));
        String token = disenadora();
        List<Map<String, Object>> conCosto = List.of(
                diseno(List.of(col("producto"), col("margen"))),
                diseno(List.of(col("producto")), "filtros", List.of(filtro("costo", "MAYOR", "valor", 10))),
                ventasYMargen());
        for (Map<String, Object> d : conCosto) {
            rechazado(post_(REPORTES, token, reporte("Nuevo", "VENTAS_LINEAS", d)));
            rechazado(put_(REPORTES + "/" + simple, token, reporte("Nuevo", "VENTAS_LINEAS", d)));
            rechazado(post_(REPORTES + "/vista-previa", token, Map.of("fuente", "VENTAS_LINEAS", "definicion", d)));
        }
        Map<String, Object> filtros = Map.of("filtros", List.of(filtro("margen", "MAYOR", "valor", 10)));
        rechazado(post_(REPORTES + "/" + simple + "/ejecucion", token, filtros));
        rechazado(post_(REPORTES + "/" + simple + "/exportacion?formato=csv", token, filtros));
        assertThat(elementos(exigir(get_(REPORTES, e.token()), 200))).hasSize(1);

        // Sin costos, sigue armando, cambiando y borrando reportes.
        Map<String, Object> limpio = diseno(List.of(col("producto"), col("cantidad")));
        JsonNode previa = exigir(post_(REPORTES + "/vista-previa", token,
                Map.of("fuente", "VENTAS_LINEAS", "definicion", limpio)), 200);
        assertThat(previa.path("costosOcultos").asBoolean(true)).isFalse();
        exigir(put_(REPORTES + "/" + simple, token, reporte("Cantidades", "VENTAS_LINEAS", limpio)), 200);
        assertThat(delete_(REPORTES + "/" + simple, token).estado()).isEqualTo(204);
    }

    @Test
    void cambiarDuplicarOEliminarUnReporteConCostos() {
        String id = guardar("Ventas y margen", "VENTAS_LINEAS", ventasYMargen());
        String filtrado = guardar("Ganan poco", "VENTAS_LINEAS", diseno(List.of(col("producto")),
                "filtros", List.of(filtro("margen", "MENOR", "valor", 5))));
        String token = disenadora();
        JsonNode antes = exigir(get_(REPORTES + "/" + id, e.token()), 200);
        assertThat(antes.path("costosOcultos").asBoolean(true)).isFalse();

        JsonNode detalle = exigir(get_(REPORTES + "/" + id, token), 200);
        assertThat(detalle.path("costosOcultos").asBoolean()).isTrue();
        assertThat(detalle.path("definicion").toString()).contains("ventaNeta").doesNotContain("margen");
        assertThat(exigir(get_(REPORTES + "/" + filtrado, token), 200).path("definicion").toString())
                .doesNotContain("margen");

        Map<String, Object> limpio = diseno(List.of(col("producto")));
        for (String r : List.of(id, filtrado)) {
            rechazado(put_(REPORTES + "/" + r, token, reporte("Otro nombre", "VENTAS_LINEAS", limpio)));
            rechazado(post_(REPORTES + "/" + r + "/duplicado", token, Map.of()));
            rechazado(delete_(REPORTES + "/" + r, token));
        }
        assertThat(exigir(get_(REPORTES + "/" + id, e.token()), 200)).isEqualTo(antes);
        assertThat(elementos(exigir(get_(REPORTES, e.token()), 200))).hasSize(2);
    }

    // ---------- Descargas ----------

    @Test
    void descargasSinCostos() throws Exception {
        ventas();
        String id = guardar("Ventas y margen", "VENTAS_LINEAS", ventasYMargen());
        String encargada = encargada();
        String aviso = "Sin costos ni ganancia";

        Descarga csv = exportar(id, "csv", encargada);
        assertThat(csv.estado()).isEqualTo(200);
        assertThat(csv.texto().substring(1).split("\r\n")).containsExactly("Categoría,Venta neta", "Gorras,90.00",
                "Polos,120.00", "Total,210.00");
        String hoja = ExportacionTest.partes(exportar(id, "xlsx", encargada).bytes()).get("xl/worksheets/sheet1.xml");
        assertThat(hoja).contains("Venta neta", "210").doesNotContain("argen", "53.61", "<c r=\"C");
        String pdf = PdfTest.contenidos(PdfTest.leer(exportar(id, "pdf", encargada).bytes())).get(0);
        assertThat(pdf).contains(aviso, "Venta neta").doesNotContain("(Marg", "margenPct", "53.61");

        String completo = PdfTest.contenidos(PdfTest.leer(exportar(id, "pdf", contadora()).bytes())).get(0);
        assertThat(completo).contains("(Marg", "53.61").doesNotContain(aviso);
    }
}
