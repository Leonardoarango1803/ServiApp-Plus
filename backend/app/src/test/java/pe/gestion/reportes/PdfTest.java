package pe.gestion.reportes;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import pe.gestion.compartido.exportacion.Pdf;
import pe.gestion.compartido.exportacion.Tabla;

/** Cambio reportes-personalizados, tarea 4.2: PDF escrito a mano. */
class PdfTest {

    /** El PDF como texto ISO-8859-1 (un carácter por byte), tras verificar su estructura y su tabla xref. */
    static String leer(byte[] pdf) {
        String s = new String(pdf, StandardCharsets.ISO_8859_1);
        assertThat(s).startsWith("%PDF-1.4\n").endsWith("%%EOF\n");
        Matcher m = Pattern.compile("startxref\n(\\d+)\n").matcher(s);
        assertThat(m.find()).isTrue();
        int xref = Integer.parseInt(m.group(1));
        assertThat(s.substring(xref)).startsWith("xref\n0 ");
        String[] lineas = s.substring(xref).split("\n");
        int objetos = Integer.parseInt(lineas[1].split(" ")[1]);
        for (int i = 1; i < objetos; i++) {
            int pos = Integer.parseInt(lineas[2 + i].substring(0, 10));
            assertThat(s.substring(pos)).as("objeto " + i).startsWith(i + " 0 obj\n");
        }
        // Cada stream mide lo que declara.
        Matcher st = Pattern.compile("<< /Length (\\d+) >>\nstream\n").matcher(s);
        while (st.find()) {
            int largo = Integer.parseInt(st.group(1));
            assertThat(s.substring(st.end() + largo)).startsWith("\nendstream");
        }
        return s;
    }

    static List<String> contenidos(String pdf) {
        List<String> r = new ArrayList<>();
        Matcher st = Pattern.compile("<< /Length (\\d+) >>\nstream\n").matcher(pdf);
        while (st.find()) r.add(pdf.substring(st.end(), st.end() + Integer.parseInt(st.group(1))));
        return r;
    }

    static Tabla tabla(int columnas, int filas) {
        List<String> encabezados = new ArrayList<>();
        List<String> tipos = new ArrayList<>();
        for (int c = 0; c < columnas; c++) {
            encabezados.add(c == 0 ? "Categoría" : c == 1 ? "Producto" : "Monto " + c);
            tipos.add(c < 2 ? "TEXTO" : "DINERO");
        }
        List<Tabla.Fila> lista = new ArrayList<>();
        for (int i = 0; i < filas; i++) {
            List<Object> v = new ArrayList<>();
            for (int c = 0; c < columnas; c++) {
                v.add(c == 0 ? "Niños" : c == 1 ? "Pantalón " + i : new BigDecimal("1234.5"));
            }
            lista.add(new Tabla.Fila(Tabla.DETALLE, v));
        }
        List<Object> total = new ArrayList<>(Collections.nCopies(columnas, null));
        total.set(0, "Total");
        lista.add(new Tabla.Fila(Tabla.TOTAL, total));
        return new Tabla("Ventas de ¿qué? ¡todo!", List.of("Fecha: del 2027-06-01 al 2027-06-30 (mes anterior)",
                "Generado el 2027-07-20 10:15"), encabezados, tipos, lista);
    }

    @Test
    void verticalConVariasPaginasYEncabezadoRepetido() {
        String pdf = leer(Pdf.escribir(tabla(3, 150)));
        assertThat(pdf).contains("/MediaBox [0 0 595 842]").contains("/BaseFont /Helvetica-Bold")
                .contains("/Encoding /WinAnsiEncoding");
        List<String> paginas = contenidos(pdf);
        assertThat(paginas).hasSizeGreaterThan(1);
        for (int i = 0; i < paginas.size(); i++) {
            String p = paginas.get(i);
            assertThat(p).contains("(Categor\u00EDa) Tj").contains("(P\u00E1gina " + (i + 1) + " de " + paginas.size()
                    + ") Tj");
        }
        assertThat(paginas.get(0)).contains("(Ventas de \u00BFqu\u00E9? \u00A1todo!) Tj")
                .contains("(Fecha: del 2027-06-01 al 2027-06-30 \\(mes anterior\\)) Tj");
        assertThat(paginas.get(1)).doesNotContain("Ventas de");
        assertThat(paginas.get(paginas.size() - 1)).contains("(Total) Tj");
        // Tildes y eñes en WinAnsi, montos con 2 decimales.
        assertThat(pdf).contains("(Ni\u00F1os) Tj").contains("(Pantal\u00F3n 0) Tj")
                .contains("(1,234.50) Tj");
    }

    @Test
    void horizontalDesdeSieteColumnasYRecorte() {
        Tabla t = tabla(7, 3);
        List<Tabla.Fila> filas = new ArrayList<>(t.filas());
        List<Object> larga = new ArrayList<>(filas.get(0).valores());
        larga.set(1, "Pantalón con un nombre larguísimo que no entra ".repeat(6) + "de ninguna manera en su columna de la tabla");
        filas.set(0, new Tabla.Fila(Tabla.DETALLE, larga));
        String pdf = leer(Pdf.escribir(new Tabla(t.nombre(), t.lineas(), t.encabezados(), t.tipos(), filas)));
        assertThat(pdf).contains("/MediaBox [0 0 842 595]");
        assertThat(pdf).contains("\u0085) Tj").doesNotContain("de la tabla) Tj");
        assertThat(contenidos(pdf)).hasSize(1);
        assertThat(pdf).contains("(P\u00E1gina 1 de 1) Tj");
        // Un carácter fuera de WinAnsi se escribe como "?".
        String otro = leer(Pdf.escribir(new Tabla("Chino 中", List.of(), List.of("A"), null,
                List.of(new Tabla.Fila(Tabla.DETALLE, List.of("x"))))));
        assertThat(otro).contains("(Chino ?) Tj");
    }
}
