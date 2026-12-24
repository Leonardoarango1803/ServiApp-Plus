package pe.gestion.reportes;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;

/** Cambio reportes-personalizados, tarea 5.1: una tienda arma, ejecuta, duplica y descarga sus reportes. */
class ReportesExtremoAExtremoTest extends PruebaReportes {

    private Descarga exportar(String id, String formato) {
        try {
            var r = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                    .post(REPORTES + "/" + id + "/exportacion?formato=" + formato)
                    .header("Authorization", "Bearer " + e.token())
                    .contentType(MediaType.APPLICATION_JSON).content("{}")).andReturn().getResponse();
            return new Descarga(r.getStatus(), r.getContentType(), r.getHeader("Content-Disposition"),
                    r.getContentAsByteArray());
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    @Test
    void tiendaArmaEjecutaDuplicaYDescargaSusReportes() throws Exception {
        LocalDate hoy = Fechas.hoy();
        String polos = categoria("Polos", null);
        String gorras = categoria("Gorras", null);
        String polo = producto("POLO", 22, 40, polos, 30);
        String gorra = producto("GORRA", 10, 25, gorras, 30);
        sql(baseDe(e.id()), "UPDATE sede SET nombre = 'Centro' WHERE principal");

        // Ventas del mes y una del trimestre anterior.
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 3), linea(gorra, 2)), null, 170)), 201);
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 1)), null, 40)), 201);
        LocalDate inicioTrimestre = hoy.withDayOfMonth(1).withMonth(((hoy.getMonthValue() - 1) / 3) * 3 + 1);
        LocalDate trimestreAnterior = inicioTrimestre.minusMonths(3);
        String vieja = exigir(post_(VENTAS, e.token(), venta(List.of(linea(gorra, 4)), null, 100)), 201)
                .path("id").asText();
        fechaVenta(vieja, trimestreAnterior.plusDays(10));

        // 1. "Ventas por categoría del mes" con margen % y gráfico de barras.
        String ventas = guardar("Ventas por categoría del mes", "VENTAS_LINEAS", diseno(List.of(
                        col("categoria", "etiqueta", "Categoría"), col("ventaNeta", "agregado", "SUMA"),
                        col("margen", "agregado", "SUMA"),
                        col("margenPct", "formula", "margen / ventaNeta * 100", "etiqueta", "Margen %")),
                "filtros", List.of(filtro("fecha", "RELATIVO", "relativo", "MES_ACTUAL")),
                "agrupar", List.of("categoria"), "orden", List.of(orden("ventaNeta", "DESC")),
                "grafico", Map.of("tipo", "BARRAS", "series", List.of("ventaNeta", "margenPct"))));
        JsonNode mes = ejecutar(ventas);
        // Polos: 4 × 40 = 160, costo 88, margen 72 (45 %). Gorras: 2 × 25 = 50, costo 20, margen 30 (60 %).
        assertThat(filasTexto(mes)).containsExactly("DETALLE:Polos|160|72|45", "DETALLE:Gorras|50|30|60",
                "TOTAL:|210|102|48.57");
        assertThat(textos(mes.path("grafico").path("categorias"))).containsExactly("Polos", "Gorras");
        assertThat(mes.path("grafico").path("series")).hasSize(2);

        // 2. Con el trimestre anterior como filtro adicional.
        JsonNode trimestre = ejecutar(ventas, "filtros", List.of(filtro("fecha", "ENTRE", "valores",
                List.of(trimestreAnterior.toString(), inicioTrimestre.minusDays(1).toString()))));
        assertThat(filasTexto(trimestre)).containsExactly("DETALLE:Gorras|100|60|60", "TOTAL:|100|60|60");

        // 3. Duplicado para una sede.
        JsonNode copia = exigir(post_(REPORTES + "/" + ventas + "/duplicado", e.token(), Map.of()), 201);
        JsonNode definicion = copia.path("definicion");
        @SuppressWarnings("unchecked")
        Map<String, Object> d = mapper.convertValue(definicion, Map.class);
        @SuppressWarnings("unchecked")
        List<Object> filtros = (List<Object>) d.get("filtros");
        filtros.add(filtro("sede", "IGUAL", "valor", "Centro"));
        String centro = exigir(put_(REPORTES + "/" + copia.path("id").asText(), e.token(),
                reporte("Ventas por categoría del mes - Centro", "VENTAS_LINEAS", d)), 200).path("id").asText();
        assertThat(filasTexto(ejecutar(centro))).last().isEqualTo("TOTAL:|210|102|48.57");

        // 4. Stock valorizado por almacén.
        String stock = guardar("Stock valorizado por almacén", "STOCK", diseno(List.of(col("almacen"),
                col("valorCosto", "agregado", "SUMA"), col("valorPrecio", "agregado", "SUMA")),
                "agrupar", List.of("almacen")));
        // Quedan 26 polos (572 al costo, 1040 al precio) y 24 gorras (240 y 600).
        assertThat(filasTexto(ejecutar(stock))).last().isEqualTo("TOTAL:|812|1640");

        // 5. Deudas vencidas con proveedores.
        String rosita = proveedor("Confecciones Rosita", "plazoCreditoDias", 30);
        comprarOk(mapa("proveedorId", rosita, "fecha", hoy.minusDays(40).toString(),
                "lineas", List.of(lineaCompra("Polo", 10, 20))));
        comprarOk(mapa("proveedorId", rosita, "fecha", hoy.minusDays(5).toString(),
                "lineas", List.of(lineaCompra("Gorra", 5, 10))));
        String deudas = guardar("Deudas vencidas", "CUENTAS_POR_PAGAR", diseno(List.of(col("proveedor"),
                col("vencimiento"), col("saldo", "total", "SUMA"), col("diasAtraso")),
                "filtros", List.of(filtro("diasAtraso", "MAYOR", "valor", 0)),
                "orden", List.of(orden("diasAtraso", "DESC"))));
        assertThat(filasTexto(ejecutar(deudas))).containsExactly("DETALLE:Confecciones Rosita|"
                + hoy.minusDays(10) + "|200|10");

        // 6. Los tres en Excel, CSV y PDF.
        for (String id : List.of(ventas, stock, deudas)) {
            Descarga xlsx = exportar(id, "xlsx");
            assertThat(xlsx.estado()).isEqualTo(200);
            assertThat(ExportacionTest.partes(xlsx.bytes())).containsKey("xl/worksheets/sheet1.xml");
            Descarga csv = exportar(id, "csv");
            assertThat(csv.estado()).isEqualTo(200);
            assertThat(new String(csv.bytes(), StandardCharsets.UTF_8)).contains("Total");
            Descarga pdf = exportar(id, "pdf");
            assertThat(pdf.estado()).isEqualTo(200);
            assertThat(PdfTest.contenidos(PdfTest.leer(pdf.bytes())).get(0)).contains("(Página 1 de 1) Tj");
        }
        assertThat(elementos(exigir(get_(REPORTES, e.token()), 200))).extracting(r -> r.path("nombre").asText())
                .containsExactly("Deudas vencidas", "Stock valorizado por almacén", "Ventas por categoría del mes",
                        "Ventas por categoría del mes - Centro");
    }
}
