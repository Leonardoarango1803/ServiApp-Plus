package pe.gestion.reportes;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.reportes.servicio.LimitesReportes;

/** Cambio reportes-personalizados, tareas 4.1 y 4.2: descarga de reportes. */
class ExportacionReportesTest extends PruebaReportes {

    @Autowired
    LimitesReportes limites;

    @Autowired
    pe.gestion.reportes.servicio.EjecucionesReportes ejecuciones;

    private final LocalDate hoy = Fechas.hoy();

    private Descarga exportar(String id, String formato, Object cuerpo) {
        try {
            var peticion = org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                    .post(REPORTES + "/" + id + "/exportacion" + (formato == null ? "" : "?formato=" + formato))
                    .header("Authorization", "Bearer " + e.token());
            if (cuerpo != null) {
                peticion.contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(cuerpo));
            }
            var r = mvc.perform(peticion).andReturn().getResponse();
            return new Descarga(r.getStatus(), r.getContentType(), r.getHeader("Content-Disposition"),
                    r.getContentAsByteArray());
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** Textos de las celdas de la columna A..C de cada fila de la hoja, como "A|B|C". */
    private static List<String> filasHoja(byte[] xlsx) throws Exception {
        String hoja = ExportacionTest.partes(xlsx).get("xl/worksheets/sheet1.xml");
        Matcher filas = Pattern.compile("<row r=\"\\d+\">(.*?)</row>").matcher(hoja);
        List<String> r = new java.util.ArrayList<>();
        while (filas.find()) {
            String[] celdas = {"", "", ""};
            Matcher c = Pattern.compile("<c r=\"([A-Z])\\d+\"[^>]*>(?:<v>([^<]*)</v>|<is><t[^>]*>([^<]*)</t></is>)</c>")
                    .matcher(filas.group(1));
            while (c.find()) {
                int i = c.group(1).charAt(0) - 'A';
                if (i < 3) celdas[i] = c.group(2) != null ? c.group(2) : c.group(3);
            }
            r.add(String.join("|", celdas));
        }
        return r;
    }

    @Test
    void formatoDesconocidoYExcelAgrupado() throws Exception {
        String polos = categoria("Polos", null);
        String gorras = categoria("Gorras", null);
        String polo = producto("POLO", 50, 100, polos, 50);
        String gorra = producto("GORRA", 20, 50, gorras, 50);
        sql(baseDe(e.id()), "UPDATE sede SET nombre = 'Centro' WHERE principal;"
                + "INSERT INTO sede (id, codigo, nombre) VALUES ('00000000-0000-0000-0000-0000000004f0', 'NORTE', 'Norte')");
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 3), linea(gorra, 2)), null, 400)), 201);
        String norte = exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 2)), null, 200)), 201)
                .path("id").asText();
        sql(baseDe(e.id()), "UPDATE venta SET sede_id = '00000000-0000-0000-0000-0000000004f0' WHERE id = '"
                + norte + "'");
        String id = guardar("Ventas por sede: categoría", "VENTAS_LINEAS", diseno(List.of(col("sede"),
                col("categoria"), col("ventaNeta", "agregado", "SUMA")), "agrupar", List.of("sede", "categoria")));

        Descarga docx = exportar(id, "docx", null);
        assertThat(docx.estado()).isEqualTo(400);
        assertThat(mapper.readTree(docx.bytes()).path("errores").get(0).path("campo").asText()).isEqualTo("formato");
        assertThat(exportar(id, null, null).estado()).isEqualTo(400);

        Descarga xlsx = exportar(id, "xlsx", null);
        assertThat(xlsx.estado()).isEqualTo(200);
        assertThat(xlsx.tipo()).startsWith("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        assertThat(xlsx.disposicion()).contains("attachment").contains(".xlsx").contains(hoy.toString());
        assertThat(filasHoja(xlsx.bytes())).containsExactly("Sede|Categoría|Venta neta",
                "Centro|Gorras|100.00", "Centro|Polos|300.00", "Subtotal Centro||400.00",
                "Norte|Polos|200.00", "Subtotal Norte||200.00", "Total||600.00");
    }

    /** Cambio limitar-rangos-y-ejecuciones, revisión de seguridad: la exportación cuenta en el tope de la empresa. */
    @Test
    void exportarConLaEmpresaEnSuTopeResponde429() {
        String id = guardar("Líneas", "VENTAS_LINEAS", diseno(List.of(col("fecha"), col("productoCodigo"))));
        List<pe.gestion.reportes.servicio.EjecucionesReportes.Permiso> ocupados = new java.util.ArrayList<>();
        try {
            for (int i = 0; i < limites.maxEjecucionesEmpresa(); i++) {
                ocupados.add(ejecuciones.tomar(e.id(), java.util.UUID.randomUUID()));
            }
            Descarga llena = exportar(id, "csv", null);
            assertThat(llena.estado()).isEqualTo(429);
        } finally {
            ocupados.forEach(pe.gestion.reportes.servicio.EjecucionesReportes.Permiso::close);
        }
        // Libre otra vez, y el lugar de la exportación se suelta al terminar el archivo.
        assertThat(exportar(id, "csv", null).estado()).isEqualTo(200);
        assertThat(exportar(id, "csv", null).estado()).isEqualTo(200);
    }

    @Test
    void montoEnElCsvYLimiteDeFilas() {
        String polo = producto("POLO", 500, new java.math.BigDecimal("1234.50"), null, 20);
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 1)), null, new java.math.BigDecimal("1234.50"))),
                201);
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 2)), null, new java.math.BigDecimal("2469"))), 201);
        String id = guardar("Líneas", "VENTAS_LINEAS", diseno(List.of(col("fecha"), col("productoCodigo"),
                col("ventaNeta", "total", "SUMA")), "orden", List.of(orden("ventaNeta", "ASC"))));
        Descarga csv = exportar(id, "csv", Map.of("filtros", List.of(filtro("fecha", "RELATIVO", "relativo", "HOY"))));
        assertThat(csv.estado()).isEqualTo(200);
        assertThat(csv.bytes()[0]).isEqualTo((byte) 0xEF);
        String texto = new String(csv.bytes(), 3, csv.bytes().length - 3, StandardCharsets.UTF_8);
        assertThat(texto.split("\r\n")).containsExactly("Fecha,Código,Venta neta", hoy + ",POLO,1234.50",
                hoy + ",POLO,2469.00", "Total,,3703.50");

        // Kárdex de varios años, con el límite bajado para la prueba: 3 registros (ingreso y dos ventas).
        String kardex = guardar("Kárdex", "KARDEX", diseno(List.of(col("fecha"), col("productoCodigo"))));
        limites.cambiar(5000, 30000, 2);
        try {
            Descarga grande = exportar(kardex, "xlsx", null);
            assertThat(grande.estado()).isEqualTo(422);
            assertThat(grande.texto()).contains("REPORTE_DEMASIADO_GRANDE").contains("\"filas\":3");
        } finally {
            limites.cambiar(5000, 30000, 50000);
        }
        assertThat(exportar(kardex, "csv", null).estado()).isEqualTo(200);
    }

    @Test
    void reporteDeVariasPaginasEnPdf() {
        sql(baseDe(e.id()), """
                INSERT INTO caja (id, sede_id, codigo, nombre) VALUES
                    ('00000000-0000-0000-0000-0000000ca1a0', (SELECT id FROM sede LIMIT 1), 'C1', 'Caja Niños');
                INSERT INTO caja_sesion (id, caja_id, sede_id, usuario_id, estado, fecha, abierta_en, fondo_inicial)
                VALUES ('00000000-0000-0000-0000-000000005e51', '00000000-0000-0000-0000-0000000ca1a0',
                        (SELECT id FROM sede LIMIT 1), gen_random_uuid(), 'ABIERTA', DATE '%s', now(), 0);
                INSERT INTO caja_movimiento (id, sesion_id, tipo, origen, medio_pago, efectivo, monto, motivo, fecha_hora)
                SELECT gen_random_uuid(), '00000000-0000-0000-0000-000000005e51', 'EGRESO', 'MANUAL', 'EFECTIVO',
                       TRUE, i, 'Pantalón ' || i, now() - make_interval(mins => i) FROM generate_series(1, 120) i;
                """.formatted(hoy));
        String id = guardar("Egresos del mes", "CAJA_MOVIMIENTOS", diseno(List.of(col("caja"), col("motivo"),
                col("monto", "total", "SUMA")), "filtros", List.of(filtro("fecha", "RELATIVO", "relativo",
                "MES_ACTUAL")), "orden", List.of(orden("monto", "ASC"))));
        Descarga pdf = exportar(id, "pdf", null);
        assertThat(pdf.estado()).isEqualTo(200);
        assertThat(pdf.tipo()).isEqualTo("application/pdf");
        String s = PdfTest.leer(pdf.bytes());
        List<String> paginas = PdfTest.contenidos(s);
        assertThat(paginas).hasSizeGreaterThan(1);
        for (int i = 0; i < paginas.size(); i++) {
            assertThat(paginas.get(i)).contains("(Caja) Tj").contains("(Motivo) Tj")
                    .contains("(P\u00E1gina " + (i + 1) + " de " + paginas.size() + ") Tj");
        }
        assertThat(paginas.get(0)).contains("(Egresos del mes) Tj")
                .contains("(Fecha: del " + hoy.withDayOfMonth(1) + " al " + hoy + " \\(mes actual\\)) Tj")
                .contains("(Generado el " + hoy);
        String ultima = paginas.get(paginas.size() - 1);
        assertThat(ultima).contains("(Total) Tj").contains("(7,260.00) Tj");
        assertThat(ultima.lastIndexOf("(Total) Tj")).isGreaterThan(ultima.lastIndexOf("(120.00) Tj"));
        assertThat(s).contains("(Caja Ni\u00F1os) Tj").contains("(Pantal\u00F3n 1) Tj");
    }
}
