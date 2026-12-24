package pe.gestion.compartido.exportacion;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Libro de Excel de una hoja escrito a mano (SpreadsheetML mínimo), sin librerías. Números como números, fechas como
 * número de serie con formato de fecha y filas de subtotal y total en negrita.
 */
public final class Xlsx {

    private static final String XML = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n";
    private static final String NS = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private static final String REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    private static final String PKG_REL = "http://schemas.openxmlformats.org/package/2006/relationships";
    private static final LocalDate EPOCA = LocalDate.of(1899, 12, 30);
    /** Estilos: 0 normal, 1 fecha, 2 negrita, 3 fecha en negrita. */
    private static final String ESTILOS = XML + "<styleSheet xmlns=\"" + NS + "\">"
            + "<fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font>"
            + "<font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts>"
            + "<fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill>"
            + "<fill><patternFill patternType=\"gray125\"/></fill></fills>"
            + "<borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders>"
            + "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>"
            + "<cellXfs count=\"4\">"
            + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>"
            + "<xf numFmtId=\"14\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\"/>"
            + "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\"/>"
            + "<xf numFmtId=\"14\" fontId=\"1\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\" applyFont=\"1\"/>"
            + "</cellXfs></styleSheet>";

    private Xlsx() {}

    static String columna(int indice) {
        StringBuilder sb = new StringBuilder();
        int n = indice + 1;
        while (n > 0) {
            int r = (n - 1) % 26;
            sb.insert(0, (char) ('A' + r));
            n = (n - 1) / 26;
        }
        return sb.toString();
    }

    static String escapar(String s) {
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) {
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                default -> {
                    if (c >= 0x20 || c == '\t' || c == '\n' || c == '\r') sb.append(c);
                }
            }
        }
        return sb.toString();
    }

    /** Número de serie de Excel de una fecha (días desde 1899-12-30). */
    static long serie(LocalDate fecha) {
        return ChronoUnit.DAYS.between(EPOCA, fecha);
    }

    private static void fila(StringBuilder sb, int numero, List<?> valores, boolean negrita) {
        sb.append("<row r=\"").append(numero).append("\">");
        for (int i = 0; i < valores.size(); i++) {
            Object v = valores.get(i);
            if (v == null) continue;
            String ref = columna(i) + numero;
            if (v instanceof LocalDate f) {
                sb.append("<c r=\"").append(ref).append("\" s=\"").append(negrita ? 3 : 1).append("\"><v>")
                        .append(serie(f)).append("</v></c>");
                continue;
            }
            String estilo = negrita ? " s=\"2\"" : "";
            if (v instanceof Number n) {
                String num = n instanceof BigDecimal b ? b.toPlainString() : n.toString();
                sb.append("<c r=\"").append(ref).append('"').append(estilo).append("><v>").append(num)
                        .append("</v></c>");
            } else {
                sb.append("<c r=\"").append(ref).append('"').append(estilo)
                        .append(" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                        .append(escapar(v.toString())).append("</t></is></c>");
            }
        }
        sb.append("</row>");
    }

    static String nombreHoja(String nombre) {
        String n = nombre == null || nombre.isBlank() ? "Hoja1" : nombre.replaceAll("[\\[\\]:*?/\\\\]", " ").trim();
        return n.length() > 31 ? n.substring(0, 31) : n;
    }

    public static byte[] escribir(Tabla t) {
        StringBuilder hoja = new StringBuilder(XML).append("<worksheet xmlns=\"").append(NS).append("\"><sheetData>");
        int numero = 1;
        fila(hoja, numero++, t.encabezados(), true);
        for (Tabla.Fila f : t.filas()) fila(hoja, numero++, f.valores(), f.resaltada());
        hoja.append("</sheetData></worksheet>");

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            parte(zip, "[Content_Types].xml", XML
                    + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                    + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                    + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                    + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
                    + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
                    + "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>"
                    + "</Types>");
            parte(zip, "_rels/.rels", XML + "<Relationships xmlns=\"" + PKG_REL + "\">"
                    + "<Relationship Id=\"rId1\" Type=\"" + REL + "/officeDocument\" Target=\"xl/workbook.xml\"/>"
                    + "</Relationships>");
            parte(zip, "xl/workbook.xml", XML + "<workbook xmlns=\"" + NS + "\" xmlns:r=\"" + REL + "\"><sheets>"
                    + "<sheet name=\"" + escapar(nombreHoja(t.nombre())) + "\" sheetId=\"1\" r:id=\"rId1\"/>"
                    + "</sheets></workbook>");
            parte(zip, "xl/_rels/workbook.xml.rels", XML + "<Relationships xmlns=\"" + PKG_REL + "\">"
                    + "<Relationship Id=\"rId1\" Type=\"" + REL + "/worksheet\" Target=\"worksheets/sheet1.xml\"/>"
                    + "<Relationship Id=\"rId2\" Type=\"" + REL + "/styles\" Target=\"styles.xml\"/>"
                    + "</Relationships>");
            parte(zip, "xl/styles.xml", ESTILOS);
            parte(zip, "xl/worksheets/sheet1.xml", hoja.toString());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    private static void parte(ZipOutputStream zip, String nombre, String contenido) throws IOException {
        zip.putNextEntry(new ZipEntry(nombre));
        zip.write(contenido.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
