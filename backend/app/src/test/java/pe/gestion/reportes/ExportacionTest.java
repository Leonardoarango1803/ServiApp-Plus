package pe.gestion.reportes;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.junit.jupiter.api.Test;

import pe.gestion.compartido.exportacion.Csv;
import pe.gestion.compartido.exportacion.Tabla;
import pe.gestion.compartido.exportacion.Xlsx;

/** Cambio reportes-personalizados, tarea 1.3: exportación compartida con fechas, subtotales y totales. */
class ExportacionTest {

    static Map<String, String> partes(byte[] xlsx) throws Exception {
        Map<String, String> partes = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(xlsx))) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                partes.put(e.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return partes;
    }

    static Tabla tabla() {
        return new Tabla("Ventas", List.of("Filtro: mes anterior"), List.of("Fecha", "Sede", "Venta neta"),
                List.of("FECHA", "TEXTO", "DINERO"), List.of(
                        new Tabla.Fila(Tabla.DETALLE, List.of(LocalDate.of(2027, 7, 20), "Centro", new BigDecimal("1234.50"))),
                        new Tabla.Fila(Tabla.SUBTOTAL, java.util.Arrays.asList(null, "Subtotal Centro", new BigDecimal("1234.50"))),
                        new Tabla.Fila(Tabla.TOTAL, java.util.Arrays.asList(null, "Total", new BigDecimal("1234.50")))));
    }

    @Test
    void excelConFechasYNegritas() throws Exception {
        Map<String, String> p = partes(Xlsx.escribir(tabla()));
        assertThat(p).containsKey("xl/styles.xml");
        assertThat(p.get("[Content_Types].xml")).contains("/xl/styles.xml");
        assertThat(p.get("xl/_rels/workbook.xml.rels")).contains("styles.xml");
        String hoja = p.get("xl/worksheets/sheet1.xml");
        // 2027-07-20 es el día 46588 desde 1899-12-30.
        assertThat(hoja).contains("<c r=\"A2\" s=\"1\"><v>46588</v></c>");
        assertThat(hoja).contains("<c r=\"C2\"><v>1234.50</v></c>");
        assertThat(hoja).contains("<c r=\"C3\" s=\"2\"><v>1234.50</v></c>");
        assertThat(hoja).contains("<c r=\"B4\" s=\"2\" t=\"inlineStr\"><is><t xml:space=\"preserve\">Total</t>");
        assertThat(p.get("xl/styles.xml")).contains("numFmtId=\"14\"");
    }

    static Tabla tablaConFormulas() {
        return new Tabla("Clientes", List.of(), List.of("Cliente", "Nota", "Saldo"), List.of("TEXTO", "TEXTO", "DINERO"),
                List.of(new Tabla.Fila(Tabla.DETALLE, List.of("=HYPERLINK(\"http://x\")", "-1+2", new BigDecimal("-15.50"))),
                        new Tabla.Fila(Tabla.DETALLE, List.of("@SUM(A1)", "\tcmd", new BigDecimal("3.00"))),
                        new Tabla.Fila(Tabla.DETALLE, List.of("+51 999", "normal", new BigDecimal("0")))));
    }

    @Test
    void csvNeutralizaFormulasYNoLosNumeros() {
        byte[] csv = Csv.escribir(tablaConFormulas());
        String texto = new String(csv, 3, csv.length - 3, StandardCharsets.UTF_8);
        assertThat(texto.split("\r\n")).containsExactly("Cliente,Nota,Saldo",
                "\"'=HYPERLINK(\"\"http://x\"\")\",'-1+2,-15.50", "'@SUM(A1),'\tcmd,3.00", "'+51 999,normal,0");
    }

    @Test
    void excelEscribeLasFormulasComoTexto() throws Exception {
        String hoja = partes(Xlsx.escribir(tablaConFormulas())).get("xl/worksheets/sheet1.xml");
        assertThat(hoja).doesNotContain("<f>").contains("t=\"inlineStr\"")
                .contains("=HYPERLINK(&quot;http://x&quot;)").contains("<v>-15.50</v>");
    }

    @Test
    void csvConFechaIsoYPuntoDecimal() {
        byte[] csv = Csv.escribir(tabla());
        String texto = new String(csv, 3, csv.length - 3, StandardCharsets.UTF_8);
        assertThat(texto.split("\r\n")).containsExactly("Fecha,Sede,Venta neta", "2027-07-20,Centro,1234.50",
                ",Subtotal Centro,1234.50", ",Total,1234.50");
    }
}
