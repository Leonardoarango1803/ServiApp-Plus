package pe.gestion.reportes;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;

/** Cambio reportes-personalizados, tarea 2.1: vistas de las fuentes de ventas. */
class FuentesVentasTest extends PruebaReportes {

    private final LocalDate hoy = Fechas.hoy();

    @Test
    void lineasVendidasIgualQueLaRentabilidad() {
        String polo = producto("POLO", 22, 40, null, 20);
        String gorra = producto("GORRA", 10, 35, null, 20);
        crearCupon("VEINTE", "MONTO", 20, Map.of());
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 10, "descuento", 60)), "VEINTE", 320)), 201);
        // Tres líneas iguales con un cupón de 10: 3.34, 3.33 y 3.33.
        crearCupon("DIEZ", "MONTO", 10, Map.of());
        String medias = producto("MEDIAS", 2, 10, null, 20);
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(gorra, 1, "precioUnitario", 10), linea(medias, 1),
                linea(polo, 1, "precioUnitario", 10)), "DIEZ", 20)), 201);
        String anulada = exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 1)), null, 40)), 201)
                .path("id").asText();
        exigir(post_(VENTAS + "/" + anulada + "/anulacion", e.token(), Map.of("motivo", "Prueba")), 200);

        List<Map<String, Object>> poloFilas = vista("SELECT * FROM rpt_ventas_lineas WHERE producto_codigo = 'POLO'"
                + " ORDER BY venta_bruta DESC");
        assertThat(poloFilas).hasSize(2);
        Map<String, Object> diez = poloFilas.get(0);
        assertThat((BigDecimal) diez.get("venta_bruta")).isEqualByComparingTo("400.00");
        assertThat((BigDecimal) diez.get("descuento")).isEqualByComparingTo("60.00");
        assertThat((BigDecimal) diez.get("cupon_prorrateado")).isEqualByComparingTo("20.00");
        assertThat((BigDecimal) diez.get("venta_neta")).isEqualByComparingTo("320.00");
        assertThat((BigDecimal) diez.get("costo")).isEqualByComparingTo("220.00");
        assertThat((BigDecimal) diez.get("margen")).isEqualByComparingTo("100.00");
        assertThat(diez.get("fecha").toString()).isEqualTo(hoy.toString());
        assertThat(diez.get("cupon")).isEqualTo("VEINTE");

        assertThat(vista("SELECT cupon_prorrateado FROM rpt_ventas_lineas WHERE cupon = 'DIEZ'"
                + " ORDER BY cupon_prorrateado DESC")).extracting(f -> ((BigDecimal) f.get("cupon_prorrateado"))
                .toPlainString()).containsExactly("3.34", "3.33", "3.33");

        // Lo mismo que la rentabilidad del día, producto por producto.
        JsonNode r = exigir(get_(SIMULADORES + "/rentabilidad?desde=" + hoy + "&hasta=" + hoy, e.token()), 200);
        for (JsonNode f : elementos(r.path("filas"))) {
            String codigo = f.path("codigo").asText();
            String filtro = " FROM rpt_ventas_lineas WHERE producto_codigo = '" + codigo + "'";
            assertThat(valor("SELECT sum(venta_neta)" + filtro)).as(codigo)
                    .isEqualByComparingTo(f.path("ventaNeta").decimalValue());
            assertThat(valor("SELECT round(sum(costo), 2)" + filtro)).as(codigo)
                    .isEqualByComparingTo(f.path("costo").decimalValue());
            assertThat(valor("SELECT sum(cupon_prorrateado)" + filtro)).as(codigo)
                    .isEqualByComparingTo(f.path("cupon").decimalValue());
        }
        assertThat(valor("SELECT count(*) FROM rpt_ventas")).isEqualByComparingTo("3");
        assertThat(valor("SELECT count(*) FROM rpt_ventas WHERE estado = 'ANULADA'")).isEqualByComparingTo("1");
    }

    @Test
    void pagosDetalladosYDelReporteDiario() {
        modoVentas("AMBOS");
        String polo = producto("POLO", 22, 50, null, 20);
        Map<String, Object> v = new HashMap<>(venta(List.of(linea(polo, 1)), null, null));
        v.put("pagos", List.of(Map.of("medioPago", "YAPE", "monto", 50)));
        exigir(post_(VENTAS, e.token(), v), 201);
        exigir(post_("/api/v1/ventas/reportes-diarios", e.token(), Map.of("total", 420, "pagos", List.of(
                Map.of("medioPago", "EFECTIVO", "monto", 300), Map.of("medioPago", "YAPE", "monto", 120)))), 201);

        List<Map<String, Object>> porMedio = vista("SELECT medio_pago, sum(monto) AS monto FROM rpt_ventas_pagos"
                + " WHERE fecha = DATE '" + hoy + "' GROUP BY medio_pago ORDER BY medio_pago");
        assertThat(porMedio).extracting(f -> f.get("medio_pago") + "=" + ((BigDecimal) f.get("monto")).toPlainString())
                .containsExactly("EFECTIVO=300.00", "YAPE=170.00");
        assertThat(valor("SELECT count(*) FROM rpt_ventas_pagos WHERE origen = 'REPORTE_DIARIO'"))
                .isEqualByComparingTo("2");
    }

    @Test
    void ventaCercaDeMedianoche() {
        String polo = producto("POLO", 22, 40, null, 20);
        String id = exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 1)), null, 40)), 201).path("id").asText();
        LocalDate ayer = hoy.minusDays(1);
        sql(baseDe(e.id()), "UPDATE venta SET fecha_hora = TIMESTAMP '" + ayer + " 23:30:00' AT TIME ZONE "
                + "'America/Lima' WHERE id = '" + id + "'");
        Map<String, Object> f = vista("SELECT fecha, hora FROM rpt_ventas_lineas").get(0);
        assertThat(f.get("fecha").toString()).isEqualTo(ayer.toString());
        assertThat(f.get("hora")).isEqualTo("23:30");
    }

    /** Cambio promociones-por-canal, tarea 4.2: canal y campaña en las fuentes de ventas. */
    @Test
    void ventasDeLaCampanaPorCanal() {
        String polo = producto("POLO", 22, 40, null, 20);
        String gorra = producto("GORRA", 10, 35, null, 20);
        String regalos = crearPromocion("Regalos 15 %", "DESCUENTO", Map.of("porcentaje", 15,
                "productos", List.of(polo)));
        String cupon = crearCupon("MAMA5", "MONTO", 5, Map.of());
        exigir(post_("/api/v1/campanas", e.token(), Map.of("codigo", "DIA-MADRE-2027", "nombre", "Día de la Madre",
                "desde", hoy.minusDays(1).toString(), "hasta", hoy.plusDays(5).toString(),
                "promociones", List.of(regalos), "cupones", List.of(cupon))), 201);
        // La campaña llega por la promoción (mostrador) y por el cupón (WhatsApp); la última venta no es de ella.
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 2)), null, 68)), 201);
        String porCupon = exigir(post_(VENTAS, e.token(), venta(List.of(linea(gorra, 1)), "MAMA5", 30)), 201)
                .path("id").asText();
        sql(baseDe(e.id()), "UPDATE venta SET canal = 'WHATSAPP' WHERE id = '" + porCupon + "'");
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(gorra, 1)), null, 35)), 201);

        JsonNode r = previa("VENTAS_LINEAS", diseno(List.of(col("canal"), col("ventaNeta", "agregado", "SUMA")),
                "agrupar", List.of("canal"), "filtros", List.of(filtro("campana", "IGUAL", "valor", "DIA-MADRE-2027"))));
        assertThat(filasTexto(r)).containsExactly("DETALLE:MOSTRADOR|68", "DETALLE:WHATSAPP|30", "TOTAL:|98");
        assertThat(valor("SELECT count(*) FROM rpt_ventas_lineas WHERE campana IS NULL")).isEqualByComparingTo("1");

        JsonNode ventas = previa("VENTAS", diseno(List.of(col("canal"), col("total", "agregado", "SUMA")),
                "agrupar", List.of("canal")));
        assertThat(filasTexto(ventas)).containsExactly("DETALLE:MOSTRADOR|103", "DETALLE:WHATSAPP|30", "TOTAL:|133");
        JsonNode catalogo = exigir(get_(REPORTES + "/fuentes", e.token()), 200);
        assertThat(catalogo.toString()).contains("\"campana\"").contains("WHATSAPP");
    }

    // ---------- Cambio margen-reportes-sin-costo ----------

    @Test
    void lineaSinCostoYLaMismaGananciaQueLaRentabilidad() {
        String polo = producto("POLO", 22, 40, null, 20);
        String bolsa = producto("BOLSA", 0, 5, null, 20);
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 10), linea(bolsa, 10)), null, 450)), 201);

        Map<String, Object> b = vista("SELECT * FROM rpt_ventas_lineas WHERE producto_codigo = 'BOLSA'").get(0);
        assertThat((BigDecimal) b.get("venta_neta")).isEqualByComparingTo("50.00");
        assertThat(b.get("costo")).isNull();
        assertThat(b.get("margen")).isNull();
        assertThat((BigDecimal) b.get("venta_sin_costo")).isEqualByComparingTo("50.00");
        Map<String, Object> p = vista("SELECT * FROM rpt_ventas_lineas WHERE producto_codigo = 'POLO'").get(0);
        assertThat((BigDecimal) p.get("costo")).isEqualByComparingTo("220.00");
        assertThat((BigDecimal) p.get("margen")).isEqualByComparingTo("180.00");
        assertThat((BigDecimal) p.get("venta_sin_costo")).isEqualByComparingTo("0");

        JsonNode t = exigir(get_(SIMULADORES + "/rentabilidad?desde=" + hoy + "&hasta=" + hoy, e.token()), 200)
                .path("totales");
        assertThat(valor("SELECT round(sum(margen), 2) FROM rpt_ventas_lineas"))
                .isEqualByComparingTo(t.path("margen").decimalValue()).isEqualByComparingTo("180");
        assertThat(valor("SELECT round(sum(costo), 2) FROM rpt_ventas_lineas"))
                .isEqualByComparingTo(t.path("costo").decimalValue());
        assertThat(valor("SELECT sum(venta_sin_costo) FROM rpt_ventas_lineas"))
                .isEqualByComparingTo(t.path("ventaNetaSinCosto").decimalValue()).isEqualByComparingTo("50");
    }

    @Test
    void costoRepartidoConLaMismaReglaQueLaRentabilidad() {
        // Tres líneas del mismo producto comparten un costo total de 0.01: 0.0033, 0.0033 y 0.0034 sí son un costo.
        String clavo = producto("CLAVO", new BigDecimal("0.0001"), 1, null, 300);
        // 0.1 de un producto que cuesta 0.0001: su costo, 0.00001, se redondea a 0.0000 y no es un costo.
        String grano = producto("GRANO", new BigDecimal("0.0001"), 1, null, 10);
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(clavo, 33), linea(clavo, 33), linea(clavo, 34),
                linea(grano, new BigDecimal("0.1"))), null, new BigDecimal("100.10"))), 201);

        assertThat(vista("SELECT costo, venta_sin_costo FROM rpt_ventas_lineas WHERE producto_codigo = 'CLAVO'"))
                .hasSize(3).allSatisfy(f -> {
                    assertThat((BigDecimal) f.get("costo")).isPositive();
                    assertThat((BigDecimal) f.get("venta_sin_costo")).isZero();
                });
        Map<String, Object> g = vista("SELECT costo, margen, venta_sin_costo FROM rpt_ventas_lineas "
                + "WHERE producto_codigo = 'GRANO'").get(0);
        assertThat(g.get("costo")).isNull();
        assertThat(g.get("margen")).isNull();
        assertThat((BigDecimal) g.get("venta_sin_costo")).isEqualByComparingTo("0.10");

        JsonNode t = exigir(get_(SIMULADORES + "/rentabilidad?desde=" + hoy + "&hasta=" + hoy, e.token()), 200)
                .path("totales");
        assertThat(valor("SELECT round(sum(margen), 2) FROM rpt_ventas_lineas"))
                .isEqualByComparingTo(t.path("margen").decimalValue()).isEqualByComparingTo("99.99");
        assertThat(valor("SELECT sum(venta_sin_costo) FROM rpt_ventas_lineas"))
                .isEqualByComparingTo(t.path("ventaNetaSinCosto").decimalValue()).isEqualByComparingTo("0.10");
    }
}
