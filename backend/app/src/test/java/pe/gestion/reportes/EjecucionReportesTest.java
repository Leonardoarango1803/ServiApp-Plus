package pe.gestion.reportes;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.reportes.servicio.LimitesReportes;

/** Cambio reportes-personalizados, tarea 3.3: ejecución y vista previa. */
class EjecucionReportesTest extends PruebaReportes {

    @Autowired
    LimitesReportes limites;

    private final LocalDate hoy = Fechas.hoy();

    private String base() {
        return baseDe(e.id());
    }

    /** Polos (100) y gorras (50) en la sede principal, renombrada Centro, y una sede Norte. */
    private String[] tienda() {
        String polos = categoria("Polos", null);
        String gorras = categoria("Gorras", null);
        String medias = categoria("Medias", null);
        String polo = producto("POLO", 50, 100, polos, 50);
        String gorra = producto("GORRA", 20, 50, gorras, 50);
        String media = producto("MEDIA", 2, 10, medias, 50);
        sql(base(), "UPDATE sede SET nombre = 'Centro' WHERE principal;"
                + "INSERT INTO sede (id, codigo, nombre) VALUES ('00000000-0000-0000-0000-0000000004f0', 'NORTE', 'Norte')");
        return new String[] {polo, gorra, media};
    }

    private String vender(List<Map<String, Object>> lineas, Object efectivo) {
        return exigir(post_(VENTAS, e.token(), venta(lineas, null, efectivo)), 201).path("id").asText();
    }

    private void aNorte(String venta) {
        sql(base(), "UPDATE venta SET sede_id = '00000000-0000-0000-0000-0000000004f0' WHERE id = '" + venta + "'");
    }

    @Test
    void columnasRenombradasYFiltros() {
        String[] p = tienda();
        JsonNode r = previa("STOCK", diseno(List.of(col("producto", "etiqueta", "Artículo"), col("cantidad"))));
        assertThat(elementos(r.path("columnas"))).extracting(c -> c.path("etiqueta").asText())
                .containsExactly("Artículo", "Cantidad");
        assertThat(r.path("totalFilas").asInt()).isEqualTo(3);

        vender(List.of(linea(p[0], 2), linea(p[1], 1), linea(p[2], 20)), 450);   // 200, 50, 200
        vender(List.of(linea(p[0], 1), linea(p[1], 3)), 250);                    // 100, 150
        JsonNode filtrado = previa("VENTAS_LINEAS", diseno(List.of(col("producto"), col("ventaNeta")),
                "filtros", List.of(filtro("categoria", "EN_LISTA", "valores", List.of("Polos", "Gorras")),
                        filtro("ventaNeta", "MAYOR", "valor", 100)),
                "orden", List.of(orden("ventaNeta", "DESC"))));
        assertThat(filasTexto(filtrado)).containsExactly("DETALLE:Producto POLO|200", "DETALLE:Producto GORRA|150");
    }

    @Test
    void masVendidosPrimeroYVentasPorSedeYCategoria() {
        String[] p = tienda();
        vender(List.of(linea(p[0], 3), linea(p[1], 2)), 400);
        aNorte(vender(List.of(linea(p[0], 2)), 200));
        vender(List.of(linea(p[2], 9)), 90);

        JsonNode mas = previa("VENTAS_LINEAS", diseno(List.of(col("productoCodigo"),
                col("cantidad", "agregado", "SUMA")), "agrupar", List.of("productoCodigo"),
                "orden", List.of(orden("cantidad", "DESC"))));
        assertThat(filasTexto(mas)).containsExactly("DETALLE:MEDIA|9", "DETALLE:POLO|5", "DETALLE:GORRA|2",
                "TOTAL:|16");

        JsonNode sedes = previa("VENTAS_LINEAS", diseno(List.of(col("sede"), col("categoria"),
                col("ventaNeta", "agregado", "SUMA")), "agrupar", List.of("sede", "categoria"),
                "filtros", List.of(filtro("categoria", "DISTINTO", "valor", "Medias"))));
        assertThat(filasTexto(sedes)).containsExactly("DETALLE:Centro|Gorras|100", "DETALLE:Centro|Polos|300",
                "SUBTOTAL:Centro||400", "DETALLE:Norte|Polos|200", "SUBTOTAL:Norte||200", "TOTAL:||600");
        assertThat(textos(sedes.path("totales"))).containsExactly("", "", "600");

        // Los grupos del primer nivel se ordenan por su subtotal.
        JsonNode porMonto = previa("VENTAS_LINEAS", diseno(List.of(col("sede"), col("categoria"),
                col("ventaNeta", "agregado", "SUMA")), "agrupar", List.of("sede", "categoria"),
                "orden", List.of(orden("ventaNeta", "ASC"))));
        assertThat(filasTexto(porMonto)).containsExactly("DETALLE:Norte|Polos|200", "SUBTOTAL:Norte||200",
                "DETALLE:Centro|Medias|90", "DETALLE:Centro|Gorras|100",
                "DETALLE:Centro|Polos|300", "SUBTOTAL:Centro||490", "TOTAL:||690");
    }

    @Test
    void ventasPorMesConGraficoYOtroRangoDeFechas() {
        String[] p = tienda();
        LocalDate mesPasado = hoy.minusMonths(1);
        fechaVenta(vender(List.of(linea(p[0], 2)), 200), mesPasado);
        vender(List.of(linea(p[0], 1), linea(p[1], 1)), 150);
        LocalDate viejo = LocalDate.of(hoy.getYear() - 1, 2, 15);
        fechaVenta(vender(List.of(linea(p[1], 4)), 200), viejo);

        Map<String, Object> porMes = diseno(List.of(col("fecha", "periodo", "MES"), col("ventaNeta", "agregado", "SUMA")),
                "agrupar", List.of("fecha"), "grafico", Map.of("tipo", "BARRAS", "series", List.of("ventaNeta")),
                "filtros", List.of(filtro("fecha", "RELATIVO", "relativo", "ULTIMOS_N_DIAS", "dias", 62)));
        String id = guardar("Ventas por mes", "VENTAS_LINEAS", porMes);
        JsonNode r = ejecutar(id);
        String anterior = YearMonth.from(mesPasado).toString();
        String actual = YearMonth.from(hoy).toString();
        assertThat(filasTexto(r)).containsExactly("DETALLE:" + anterior + "|200", "DETALLE:" + actual + "|150",
                "TOTAL:|350");
        JsonNode g = r.path("grafico");
        assertThat(g.path("tipo").asText()).isEqualTo("BARRAS");
        assertThat(textos(g.path("categorias"))).containsExactly(anterior, actual);
        assertThat(g.path("series").get(0).path("nombre").asText()).isEqualTo("Venta neta");
        assertThat(textos(g.path("series").get(0).path("valores"))).containsExactly("200", "150");
        assertThat(g.path("truncado").asBoolean()).isFalse();

        // Otro rango de fechas: el filtro adicional reemplaza al guardado sobre la fecha.
        JsonNode otro = ejecutar(id, "filtros", List.of(filtro("fecha", "ENTRE", "valores",
                List.of(viejo.withDayOfMonth(1).toString(), viejo.plusMonths(1).toString()))));
        assertThat(filasTexto(otro)).containsExactly("DETALLE:" + YearMonth.from(viejo) + "|200", "TOTAL:|200");
        assertThat(exigir(get_(REPORTES + "/" + id, e.token()), 200).path("definicion").path("filtros").get(0)
                .path("relativo").asText()).isEqualTo("ULTIMOS_N_DIAS");
        Respuesta malo = post_(REPORTES + "/" + id + "/ejecucion", e.token(), Map.of("filtros",
                List.of(filtro("fecha", "CONTIENE", "valor", "x"))));
        assertThat(malo.estado()).isEqualTo(400);
        assertThat(malo.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("filtros[0].operador");
    }

    @Test
    void margenPorcentual() {
        String polo = producto("POLO", 22, 40, null, 20);
        crearCupon("VEINTE", "MONTO", 20, Map.of());
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 10, "descuento", 60)), "VEINTE", 320)), 201);
        JsonNode r = previa("VENTAS_LINEAS", diseno(List.of(col("productoCodigo"), col("margen", "agregado", "SUMA"),
                col("ventaNeta", "agregado", "SUMA"), col("margenPct", "formula", "margen / ventaNeta * 100",
                        "etiqueta", "Margen %")), "agrupar", List.of("productoCodigo")));
        assertThat(filasTexto(r)).containsExactly("DETALLE:POLO|100|320|31.25", "TOTAL:|100|320|31.25");
        assertThat(elementos(r.path("columnas")).get(3).path("etiqueta").asText()).isEqualTo("Margen %");
        assertThat(elementos(r.path("columnas")).get(3).path("tipo").asText()).isEqualTo("DECIMAL");

        // Sin agrupar, la fórmula se calcula por fila; una división entre 0 queda vacía.
        JsonNode filas = previa("VENTAS_LINEAS", diseno(List.of(col("productoCodigo"), col("margen"),
                col("cupon", "etiqueta", "Cupón"), col("x", "formula", "margen / (margen - margen)"))));
        assertThat(filasTexto(filas)).containsExactly("DETALLE:POLO|100|VEINTE|");
    }

    // ---------- Cambio margen-reportes-sin-costo ----------

    @Test
    void margenConUnProductoSinCosto() {
        sql(base(), "UPDATE sede SET nombre = 'Centro' WHERE principal");
        String polo = producto("POLO", 22, 40, null, 20);
        String bolsa = producto("BOLSA", 0, 5, null, 20);
        vender(List.of(linea(polo, 10), linea(bolsa, 10)), 450);

        // Totales, y el grupo sin ningún costo al final con el margen vacío.
        JsonNode r = previa("VENTAS_LINEAS", diseno(List.of(col("productoCodigo"), col("ventaNeta", "agregado", "SUMA"),
                col("costo", "agregado", "SUMA"), col("margen", "agregado", "SUMA"),
                col("ventaSinCosto", "agregado", "SUMA")), "agrupar", List.of("productoCodigo"),
                "orden", List.of(orden("margen", "DESC"))));
        assertThat(filasTexto(r)).containsExactly("DETALLE:POLO|400|220|180|0", "DETALLE:BOLSA|50|||50",
                "TOTAL:|450|220|180|50");
        assertThat(elementos(r.path("columnas")).get(4).path("etiqueta").asText()).isEqualTo("Venta sin costo");

        // El porcentaje sobre la venta con costo.
        JsonNode sedes = previa("VENTAS_LINEAS", diseno(List.of(col("sede"), col("margen", "agregado", "SUMA"),
                col("ventaNeta", "agregado", "SUMA"), col("ventaSinCosto", "agregado", "SUMA"),
                col("margenPct", "formula", "margen / (ventaNeta - ventaSinCosto) * 100")),
                "agrupar", List.of("sede")));
        assertThat(filasTexto(sedes)).containsExactly("DETALLE:Centro|180|450|50|45", "TOTAL:|180|450|50|45");
    }

    @Test
    void totalDeUnaListaLargaYPaginas() {
        sql(base(), """
                INSERT INTO caja (id, sede_id, codigo, nombre) VALUES
                    ('00000000-0000-0000-0000-0000000ca1a0', (SELECT id FROM sede LIMIT 1), 'C1', 'Caja 1');
                INSERT INTO caja_sesion (id, caja_id, sede_id, usuario_id, estado, fecha, abierta_en, fondo_inicial)
                VALUES ('00000000-0000-0000-0000-000000005e51', '00000000-0000-0000-0000-0000000ca1a0',
                        (SELECT id FROM sede LIMIT 1), gen_random_uuid(), 'ABIERTA', DATE '%s', now(), 0);
                INSERT INTO caja_movimiento (id, sesion_id, tipo, origen, medio_pago, efectivo, monto, fecha_hora)
                SELECT gen_random_uuid(), '00000000-0000-0000-0000-000000005e51', 'EGRESO', 'MANUAL', 'EFECTIVO',
                       TRUE, i, now() - make_interval(mins => i) FROM generate_series(1, 250) i;
                """.formatted(hoy));
        String id = guardar("Egresos", "CAJA_MOVIMIENTOS", diseno(List.of(col("hora"),
                col("monto", "total", "SUMA")), "orden", List.of(orden("monto", "ASC"))));
        JsonNode r = ejecutar(id);
        assertThat(r.path("filas")).hasSize(100);
        assertThat(r.path("totalFilas").asInt()).isEqualTo(250);
        assertThat(r.path("totalPaginas").asInt()).isEqualTo(3);
        assertThat(textos(r.path("totales"))).containsExactly("", "31375");
        JsonNode ultima = ejecutar(id, "pagina", 2, "tamano", 100);
        assertThat(ultima.path("filas")).hasSize(50);
        assertThat(filasTexto(ultima).get(49)).endsWith("|250");
        assertThat(post_(REPORTES + "/" + id + "/ejecucion", e.token(), Map.of("tamano", 501)).estado())
                .isEqualTo(400);

        // Demasiados grupos, con el límite bajado para la prueba.
        limites.cambiar(100, 30000, 50000);
        try {
            Respuesta grande = post_(REPORTES + "/vista-previa", e.token(), Map.of("fuente", "CAJA_MOVIMIENTOS",
                    "definicion", diseno(List.of(col("fecha"), col("hora"), col("monto", "agregado", "SUMA")),
                            "agrupar", List.of("fecha", "hora"))));
            assertThat(grande.estado()).isEqualTo(422);
            assertThat(grande.codigo()).isEqualTo("REPORTE_DEMASIADO_GRANDE");
            assertThat(grande.cuerpo().path("grupos").asInt()).isGreaterThan(100);
        } finally {
            limites.cambiar(5000, 30000, 50000);
        }
        assertThat(get_(REPORTES, e.token()).estado()).isEqualTo(200);
    }

    @Test
    void probarAntesDeGuardarYDosEmpresas() {
        String polo = producto("POLO", 22, 40, null, 20);
        vender(List.of(linea(polo, 2)), 80);
        JsonNode r = previa("KARDEX", diseno(List.of(col("motivo"), col("salida", "agregado", "SUMA"),
                col("entrada", "agregado", "SUMA")), "agrupar", List.of("motivo")));
        assertThat(filasTexto(r)).contains("DETALLE:VENTA|2|0");
        assertThat(elementos(exigir(get_(REPORTES, e.token()), 200))).isEmpty();
        String id = guardar("Líneas", "VENTAS_LINEAS", diseno(List.of(col("productoCodigo"), col("cantidad"))));

        EmpresaPrueba a = e;
        prepararEmpresa();
        String otro = producto("OTRO", 5, 10, null, 20);
        vender(List.of(linea(otro, 7)), 70);
        e = a;
        assertThat(filasTexto(ejecutar(id))).containsExactly("DETALLE:POLO|2");
    }

    @Test
    void moduloInactivoYTiempoAgotado() {
        producto("POLO", 22, 40, null, 20);
        String id = guardar("Kárdex", "KARDEX", diseno(List.of(col("productoCodigo"), col("entrada"))));
        sql(base(), "ALTER VIEW rpt_kardex RENAME TO rpt_kardex_real;"
                + "CREATE VIEW rpt_kardex AS SELECT r.* FROM rpt_kardex_real r CROSS JOIN pg_sleep(3)");
        limites.cambiar(5000, 500, 50000);
        try {
            Respuesta lenta = post_(REPORTES + "/" + id + "/ejecucion", e.token(), Map.of());
            assertThat(lenta.estado()).isEqualTo(422);
            assertThat(lenta.codigo()).isEqualTo("REPORTE_TIEMPO_AGOTADO");
        } finally {
            limites.cambiar(5000, 30000, 50000);
        }
        // El sistema sigue atendiendo con normalidad.
        assertThat(previa("STOCK", diseno(List.of(col("productoCodigo")))).path("totalFilas").asInt()).isEqualTo(1);

        desactivar("REPORTES");
        assertThat(get_(REPORTES, e.token()).estado()).isEqualTo(403);
        assertThat(get_(REPORTES + "/fuentes", e.token()).estado()).isEqualTo(403);
    }
}
