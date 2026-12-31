package pe.gestion.reportes;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.api.FuenteReporte;

/**
 * Cambio permiso-costos-y-ganancia (#30), tarea 1.2: los costos y la ganancia de los reportes son de quien tiene
 * INVENTARIO:COSTOS. La encargada ejecuta y descarga los reportes sin ellos, y no puede usarlos al armar.
 */
class ReportesCostosTest extends PruebaReportes {

    private record Descarga(int estado, byte[] bytes) {
        String texto() {
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    @Autowired
    org.springframework.beans.factory.ObjectProvider<FuenteReporte> fuentes;

    private String encargada;

    @BeforeEach
    void preparar() {
        String polos = categoria("Polos", null);
        String gorras = categoria("Gorras", null);
        String polo = producto("POLO", 50, 100, polos, 50);
        String gorra = producto("GORRA", 20, 50, gorras, 50);
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 3), linea(gorra, 2)), null, 400)), 201);
        encargada = usuario("Encargada", Set.of("REPORTES:VER", "VENTAS:VER", "INVENTARIO:VER"));
    }

    /** Ventas y margen por categoría, con el margen sobre la venta, ordenado por margen y con gráfico. */
    private String ventasYMargen() {
        return guardar("Ventas y margen", "VENTAS_LINEAS", diseno(List.of(col("categoria"),
                col("ventaNeta", "agregado", "SUMA"), col("margen", "agregado", "SUMA"),
                col("pct", "formula", "margen / ventaNeta * 100")), "agrupar", List.of("categoria"),
                "orden", List.of(orden("margen", "DESC")),
                "grafico", Map.of("tipo", "BARRAS", "series", List.of("ventaNeta", "margen"))));
    }

    private JsonNode ejecutar(String token, String id) {
        return exigir(post_(REPORTES + "/" + id + "/ejecucion", token, Map.of()), 200);
    }

    private static List<String> columnas(JsonNode resultado) {
        List<String> r = new ArrayList<>();
        resultado.path("columnas").forEach(c -> r.add(c.path("codigo").asText()));
        return r;
    }

    private static List<String> campos(JsonNode fuentes, String fuente) {
        for (JsonNode f : fuentes) {
            if (fuente.equals(f.path("codigo").asText())) {
                List<String> r = new ArrayList<>();
                f.path("campos").forEach(c -> r.add(c.path("codigo").asText()));
                return r;
            }
        }
        throw new AssertionError("Sin la fuente " + fuente);
    }

    private static void sinCostos(Respuesta r) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(403);
        assertThat(r.codigo()).isEqualTo("COSTOS_NO_PERMITIDOS");
    }

    private Descarga exportar(String token, String id, String formato) {
        try {
            var r = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                    .post(REPORTES + "/" + id + "/exportacion?formato=" + formato)
                    .header("Authorization", "Bearer " + token)).andReturn().getResponse();
            return new Descarga(r.getStatus(), r.getContentAsByteArray());
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    // ---------- Fuentes ----------

    @Test
    void catalogoDeLaEncargadaYDeLaContadora() {
        JsonNode suyo = exigir(get_(REPORTES + "/fuentes", encargada), 200);
        assertThat(campos(suyo, "VENTAS_LINEAS")).doesNotContain("costo", "margen").contains("ventaNeta", "cantidad");
        assertThat(campos(suyo, "STOCK")).doesNotContain("costoPromedio", "valorCosto").contains("cantidad", "precio");
        assertThat(campos(suyo, "KARDEX")).doesNotContain("costoUnitario", "importe", "costoPromedio")
                .contains("entrada", "saldo");

        String contadora = usuario("Contadora", Set.of("REPORTES:VER", "VENTAS:VER", "INVENTARIO:COSTOS"));
        assertThat(campos(exigir(get_(REPORTES + "/fuentes", contadora), 200), "VENTAS_LINEAS"))
                .contains("costo", "margen");
    }

    /** Tarea 2.2: toda fuente marca sus campos de costo, margen o valor al costo. */
    @Test
    void lasFuentesMarcanSusCostos() {
        Set<String> marcados = new java.util.HashSet<>();
        Set<String> sospechosos = new java.util.HashSet<>();
        Pattern nombre = Pattern.compile("(?i).*(costo|margen|ganancia|utilidad).*");
        for (FuenteReporte f : fuentes.orderedStream().toList()) {
            for (FuenteReporte.Campo c : f.campos()) {
                String clave = f.codigo() + "." + c.codigo();
                if (c.costo()) marcados.add(clave);
                else if (nombre.matcher(c.codigo()).matches() && !f.codigo().startsWith("COMPRAS")) {
                    sospechosos.add(clave);
                }
            }
        }
        assertThat(sospechosos).as("campos con nombre de costo sin marcar").isEmpty();
        assertThat(marcados).containsExactlyInAnyOrder("VENTAS_LINEAS.costo", "VENTAS_LINEAS.margen",
                "STOCK.costoPromedio", "STOCK.valorCosto", "KARDEX.costoUnitario", "KARDEX.importe",
                "KARDEX.costoPromedio");
    }

    /** Tarea 2.1: el rol de administración tiene el permiso; los demás no lo reciben solos. */
    @Test
    void elPermisoLoTieneQuienAdministra() {
        JsonNode sesion = get_("/api/v1/auth/sesiones/actual", e.token()).cuerpo();
        assertThat(textos(sesion.path("permisos"))).contains("INVENTARIO:COSTOS");
        JsonNode suya = get_("/api/v1/auth/sesiones/actual", encargada).cuerpo();
        assertThat(textos(suya.path("permisos"))).doesNotContain("INVENTARIO:COSTOS");
    }

    // ---------- Reportes guardados ----------

    @Test
    void ventasYMargenPorCategoria() {
        String id = ventasYMargen();
        JsonNode suyo = ejecutar(encargada, id);
        assertThat(columnas(suyo)).containsExactly("categoria", "ventaNeta");
        assertThat(suyo.path("costosOcultos").asBoolean()).isTrue();
        assertThat(filasTexto(suyo)).containsExactly("DETALLE:Gorras|100", "DETALLE:Polos|300", "TOTAL:|400");
        assertThat(suyo.path("grafico").path("series")).hasSize(1);
        assertThat(suyo.path("grafico").path("series").get(0).path("nombre").asText()).isEqualTo("Venta neta");
        assertThat(suyo.toString()).doesNotContain("150").doesNotContain("Margen");

        String contadora = usuario("Contadora", Set.of("REPORTES:VER", "VENTAS:VER", "INVENTARIO:COSTOS"));
        JsonNode completo = ejecutar(contadora, id);
        assertThat(columnas(completo)).containsExactly("categoria", "ventaNeta", "margen", "pct");
        assertThat(completo.path("costosOcultos").asBoolean()).isFalse();
        assertThat(completo.path("grafico").path("series")).hasSize(2);
        assertThat(columnas(ejecutar(e.token(), id))).hasSize(4);
    }

    @Test
    void unReporteQueSoloTrataDeCostos() {
        String stock = guardar("Valor del stock", "STOCK", diseno(List.of(col("valorCosto", "total", "SUMA"))));
        String porMargen = guardar("Por margen", "VENTAS_LINEAS", diseno(List.of(col("margen"),
                col("ventaNeta", "agregado", "SUMA")), "agrupar", List.of("margen")));
        String otro = ventasYMargen();
        List<String> lista = new ArrayList<>();
        exigir(get_(REPORTES, encargada), 200).forEach(r -> lista.add(r.path("id").asText()));
        assertThat(lista).contains(otro).doesNotContain(stock, porMargen);
        for (String id : List.of(stock, porMargen)) {
            assertThat(post_(REPORTES + "/" + id + "/ejecucion", encargada, Map.of()).estado()).isEqualTo(403);
            assertThat(get_(REPORTES + "/" + id, encargada).estado()).isEqualTo(403);
            assertThat(exportar(encargada, id, "csv").estado()).isEqualTo(403);
        }
    }

    @Test
    void filtroAdicionalPorMargen() {
        String id = ventasYMargen();
        sinCostos(post_(REPORTES + "/" + id + "/ejecucion", encargada,
                Map.of("filtros", List.of(filtro("margen", "MAYOR", "valor", 10)))));
    }

    @Test
    void quienDisenaSinElPermisoNoTocaUnReporteConCostos() {
        String id = ventasYMargen();
        String disenadora = usuario("Disenadora", Set.of("REPORTES:VER", "REPORTES:DISENAR", "VENTAS:VER"));

        JsonNode detalle = exigir(get_(REPORTES + "/" + id, disenadora), 200);
        assertThat(detalle.path("costosOcultos").asBoolean()).isTrue();
        assertThat(detalle.path("definicion").path("columnas").findValuesAsText("codigo"))
                .containsExactly("categoria", "ventaNeta");

        Map<String, Object> renombrado = reporte("Otro nombre", "VENTAS_LINEAS", diseno(List.of(col("categoria"),
                col("ventaNeta", "agregado", "SUMA")), "agrupar", List.of("categoria")));
        sinCostos(put_(REPORTES + "/" + id, disenadora, renombrado));
        sinCostos(post_(REPORTES + "/" + id + "/duplicado", disenadora, null));
        sinCostos(delete_(REPORTES + "/" + id, disenadora));
        JsonNode intacto = exigir(get_(REPORTES + "/" + id, e.token()), 200);
        assertThat(intacto.path("nombre").asText()).isEqualTo("Ventas y margen");
        assertThat(intacto.path("definicion").path("columnas")).hasSize(4);

        Map<String, Object> conMargen = diseno(List.of(col("categoria"), col("margen", "agregado", "SUMA")),
                "agrupar", List.of("categoria"));
        sinCostos(post_(REPORTES, disenadora, reporte("Nuevo", "VENTAS_LINEAS", conMargen)));
        sinCostos(post_(REPORTES + "/vista-previa", disenadora, Map.of("fuente", "VENTAS_LINEAS",
                "definicion", conMargen)));
        Map<String, Object> filtroMargen = diseno(List.of(col("categoria")), "filtros",
                List.of(filtro("margen", "MAYOR", "valor", 10)));
        sinCostos(post_(REPORTES + "/vista-previa", disenadora, Map.of("fuente", "VENTAS_LINEAS",
                "definicion", filtroMargen)));
        assertThat(filas(baseDe(e.id()), "SELECT 1 FROM reporte WHERE nombre = 'Nuevo'")).isEmpty();
    }

    // ---------- Descargas ----------

    @Test
    void descargasDeLaEncargadaSinCostos() throws Exception {
        String id = ventasYMargen();

        Descarga csv = exportar(encargada, id, "csv");
        assertThat(csv.estado()).isEqualTo(200);
        assertThat(csv.texto()).contains("Venta neta").doesNotContain("Margen").doesNotContain("150")
                .doesNotContain("60.00");
        assertThat(csv.texto()).contains("Total");

        Descarga xlsx = exportar(encargada, id, "xlsx");
        assertThat(xlsx.estado()).isEqualTo(200);
        String hoja = ExportacionTest.partes(xlsx.bytes()).get("xl/worksheets/sheet1.xml");
        String compartidas = ExportacionTest.partes(xlsx.bytes()).getOrDefault("xl/sharedStrings.xml", "");
        Matcher celdas = Pattern.compile("<c r=\"([A-Z])\\d+\"").matcher(hoja);
        Set<String> letras = new java.util.TreeSet<>();
        while (celdas.find()) letras.add(celdas.group(1));
        assertThat(letras).containsExactly("A", "B");
        assertThat(hoja + compartidas).doesNotContain("Margen").doesNotContain(">150<").contains("Total");

        Descarga pdf = exportar(encargada, id, "pdf");
        assertThat(pdf.estado()).isEqualTo(200);
        String s = PdfTest.leer(pdf.bytes());
        // El encabezado se recorta al ancho de la columna: "Margen" sale como "Marg".
        assertThat(s).contains("(Sin costos ni ganancia) Tj").doesNotContain("(Marg").doesNotContain("(150.00)");

        // Quien ve los costos los descarga como siempre, sin la línea.
        Descarga suya = exportar(e.token(), id, "pdf");
        assertThat(PdfTest.leer(suya.bytes())).contains("(Marg").contains("(150.00) Tj")
                .doesNotContain("Sin costos ni ganancia");
    }
}
