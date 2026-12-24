package pe.gestion.compartido.exportacion;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * PDF 1.4 de una tabla, escrito a mano y sin librerías: fuentes estándar Helvetica y Helvetica-Bold con
 * WinAnsiEncoding (tildes, eñes, ¿, ¡ y "…"), A4 vertical hasta 6 columnas y horizontal desde 7, letra de 8 puntos,
 * título y líneas de encabezado en la primera página, encabezado de la tabla repetido en cada página y "Página n de m".
 * Los caracteres fuera de WinAnsi se escriben como "?".
 */
public final class Pdf {

    static final float MARGEN = 36f;
    static final float LETRA = 8f;
    static final float LETRA_TITULO = 12f;
    static final float ALTO_FILA = 11f;
    static final float RELLENO = 3f;
    static final int MAX_COLUMNAS_VERTICAL = 6;
    static final char ELIPSIS = '…';

    private Pdf() {}

    // ---------- Anchos (unidades de 1/1000 del tamaño de letra) ----------

    private static final int[] HELVETICA = new int[256];
    private static final int[] HELVETICA_NEGRITA = new int[256];

    static {
        int[] normal = {278, 278, 355, 556, 556, 889, 667, 191, 333, 333, 389, 584, 278, 333, 278, 278,
                556, 556, 556, 556, 556, 556, 556, 556, 556, 556, 278, 278, 584, 584, 584, 556,
                1015, 667, 667, 722, 722, 667, 611, 778, 722, 278, 500, 667, 556, 833, 722, 778,
                667, 778, 722, 667, 611, 722, 667, 944, 667, 667, 611, 278, 278, 278, 469, 556,
                333, 556, 556, 500, 556, 556, 278, 556, 556, 222, 222, 500, 222, 833, 556, 556,
                556, 556, 333, 500, 278, 556, 500, 722, 500, 500, 500, 334, 260, 334, 584};
        int[] negrita = {278, 333, 474, 556, 556, 889, 722, 238, 333, 333, 389, 584, 278, 333, 278, 278,
                556, 556, 556, 556, 556, 556, 556, 556, 556, 556, 333, 333, 584, 584, 584, 611,
                975, 722, 722, 722, 722, 667, 611, 778, 722, 278, 556, 722, 611, 833, 722, 778,
                667, 778, 722, 667, 611, 722, 667, 944, 667, 667, 611, 333, 278, 333, 584, 556,
                333, 556, 611, 556, 611, 556, 333, 611, 611, 278, 278, 556, 278, 889, 611, 611,
                611, 611, 389, 556, 333, 611, 556, 778, 556, 556, 500, 389, 280, 389, 584};
        Arrays.fill(HELVETICA, 556);
        Arrays.fill(HELVETICA_NEGRITA, 556);
        System.arraycopy(normal, 0, HELVETICA, 32, normal.length);
        System.arraycopy(negrita, 0, HELVETICA_NEGRITA, 32, negrita.length);
        // 0x80-0x9F
        int[] altosNormal = {556, 0, 222, 556, 333, 1000, 556, 556, 333, 1000, 667, 333, 1000, 0, 611, 0,
                0, 222, 222, 333, 333, 350, 556, 1000, 333, 1000, 500, 333, 944, 0, 500, 667};
        int[] altosNegrita = {556, 0, 278, 556, 500, 1000, 556, 556, 333, 1000, 667, 333, 1000, 0, 611, 0,
                0, 278, 278, 500, 500, 350, 556, 1000, 333, 1000, 556, 333, 944, 0, 500, 667};
        System.arraycopy(altosNormal, 0, HELVETICA, 0x80, 32);
        System.arraycopy(altosNegrita, 0, HELVETICA_NEGRITA, 0x80, 32);
        // 0xA0-0xBF
        int[] latinNormal = {278, 333, 556, 556, 556, 556, 260, 556, 333, 737, 370, 556, 584, 333, 737, 333,
                400, 584, 333, 333, 333, 556, 537, 278, 333, 333, 365, 556, 834, 834, 834, 611};
        int[] latinNegrita = {278, 333, 556, 556, 556, 556, 280, 556, 333, 737, 370, 556, 584, 333, 737, 333,
                400, 584, 333, 333, 333, 611, 556, 278, 333, 333, 365, 556, 834, 834, 834, 611};
        System.arraycopy(latinNormal, 0, HELVETICA, 0xA0, 32);
        System.arraycopy(latinNegrita, 0, HELVETICA_NEGRITA, 0xA0, 32);
        // 0xC0-0xFF
        int[] letrasNormal = {667, 667, 667, 667, 667, 667, 1000, 722, 667, 667, 667, 667, 278, 278, 278, 278,
                722, 722, 778, 778, 778, 778, 778, 584, 778, 722, 722, 722, 722, 667, 667, 611,
                556, 556, 556, 556, 556, 556, 889, 500, 556, 556, 556, 556, 278, 278, 278, 278,
                556, 556, 556, 556, 556, 556, 556, 584, 611, 556, 556, 556, 556, 500, 556, 500};
        int[] letrasNegrita = {722, 722, 722, 722, 722, 722, 1000, 722, 667, 667, 667, 667, 278, 278, 278, 278,
                722, 722, 778, 778, 778, 778, 778, 584, 778, 722, 722, 722, 722, 667, 667, 611,
                556, 556, 556, 556, 556, 556, 889, 556, 556, 556, 556, 556, 278, 278, 278, 278,
                611, 611, 611, 611, 611, 611, 611, 584, 611, 611, 611, 611, 611, 556, 611, 556};
        System.arraycopy(letrasNormal, 0, HELVETICA, 0xC0, 64);
        System.arraycopy(letrasNegrita, 0, HELVETICA_NEGRITA, 0xC0, 64);
    }

    /** Código WinAnsi de un carácter, o '?' si no tiene. */
    static int winAnsi(char c) {
        if (c >= 0x20 && c <= 0x7E) return c;
        if (c >= 0xA0 && c <= 0xFF) return c;
        return switch (c) {
            case '€' -> 0x80;
            case '‚' -> 0x82;
            case 'ƒ' -> 0x83;
            case '„' -> 0x84;
            case '…' -> 0x85;
            case '†' -> 0x86;
            case '‡' -> 0x87;
            case 'ˆ' -> 0x88;
            case '‰' -> 0x89;
            case 'Š' -> 0x8A;
            case '‹' -> 0x8B;
            case 'Œ' -> 0x8C;
            case 'Ž' -> 0x8E;
            case '‘' -> 0x91;
            case '’' -> 0x92;
            case '“' -> 0x93;
            case '”' -> 0x94;
            case '•' -> 0x95;
            case '–' -> 0x96;
            case '—' -> 0x97;
            case '˜' -> 0x98;
            case '™' -> 0x99;
            case 'š' -> 0x9A;
            case '›' -> 0x9B;
            case 'œ' -> 0x9C;
            case 'ž' -> 0x9E;
            case 'Ÿ' -> 0x9F;
            case '\t', '\n', '\r' -> ' ';
            default -> '?';
        };
    }

    static float ancho(String texto, boolean negrita, float letra) {
        int[] tabla = negrita ? HELVETICA_NEGRITA : HELVETICA;
        int total = 0;
        for (int i = 0; i < texto.length(); i++) total += tabla[winAnsi(texto.charAt(i))];
        return total * letra / 1000f;
    }

    /** El texto recortado con "…" para que entre en el ancho. */
    static String recortar(String texto, float maximo, boolean negrita) {
        if (ancho(texto, negrita, LETRA) <= maximo) return texto;
        String elipsis = String.valueOf(ELIPSIS);
        int fin = texto.length();
        while (fin > 0 && ancho(texto.substring(0, fin) + elipsis, negrita, LETRA) > maximo) fin--;
        return texto.substring(0, fin) + elipsis;
    }

    // ---------- Formato de celdas ----------

    private static final DecimalFormat MONTO = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));

    static String celda(Object v, String tipo) {
        if (v == null) return "";
        if (v instanceof BigDecimal b) {
            if ("DINERO".equals(tipo) || (tipo == null && b.scale() == 2)) {
                synchronized (MONTO) {
                    return MONTO.format(b.setScale(2, RoundingMode.HALF_UP));
                }
            }
            return b.stripTrailingZeros().scale() <= 0 ? b.setScale(0, RoundingMode.UNNECESSARY).toPlainString()
                    : b.stripTrailingZeros().toPlainString();
        }
        if (v instanceof Boolean b) return b ? "Sí" : "No";
        if (v instanceof LocalDate f) return f.toString();
        return v.toString();
    }

    // ---------- Documento ----------

    private record Pagina(int desde, int hasta) {}

    public static byte[] escribir(Tabla t) {
        int columnas = t.encabezados().size();
        boolean horizontal = columnas > MAX_COLUMNAS_VERTICAL;
        float anchoPagina = horizontal ? 842f : 595f;
        float altoPagina = horizontal ? 595f : 842f;
        float[] anchos = anchos(t, anchoPagina - 2 * MARGEN);
        boolean[] derecha = new boolean[columnas];
        for (int c = 0; c < columnas; c++) {
            int col = c;
            String tipo = t.tipo(c);
            derecha[c] = tipo != null ? List.of("ENTERO", "DECIMAL", "DINERO").contains(tipo)
                    : t.filas().stream().anyMatch(f -> col < f.valores().size()
                            && f.valores().get(col) instanceof Number);
        }

        // Primero se paginan las filas para conocer el total de páginas.
        float cabecera = LETRA_TITULO + 8 + t.lineas().size() * ALTO_FILA + (t.lineas().isEmpty() ? 0 : 6);
        float utilPrimera = altoPagina - 2 * MARGEN - 14 - cabecera - ALTO_FILA;
        float utilOtras = altoPagina - 2 * MARGEN - 14 - ALTO_FILA;
        int porPrimera = Math.max(1, (int) (utilPrimera / ALTO_FILA));
        int porOtras = Math.max(1, (int) (utilOtras / ALTO_FILA));
        List<Pagina> paginas = new ArrayList<>();
        int n = t.filas().size();
        paginas.add(new Pagina(0, Math.min(n, porPrimera)));
        int i = Math.min(n, porPrimera);
        while (i < n) {
            paginas.add(new Pagina(i, Math.min(n, i + porOtras)));
            i += porOtras;
        }

        List<byte[]> contenidos = new ArrayList<>();
        for (int p = 0; p < paginas.size(); p++) {
            contenidos.add(pagina(t, paginas.get(p), p, paginas.size(), anchos, derecha, anchoPagina, altoPagina));
        }
        return documento(contenidos, anchoPagina, altoPagina);
    }

    private static float[] anchos(Tabla t, float disponible) {
        int columnas = t.encabezados().size();
        float[] natural = new float[columnas];
        for (int c = 0; c < columnas; c++) {
            natural[c] = ancho(t.encabezados().get(c), true, LETRA);
            for (Tabla.Fila f : t.filas()) {
                if (c >= f.valores().size()) continue;
                natural[c] = Math.max(natural[c], ancho(celda(f.valores().get(c), t.tipo(c)), f.resaltada(), LETRA));
            }
            natural[c] += 2 * RELLENO;
        }
        // Reparto justo: las columnas angostas toman lo que necesitan y las demás comparten el resto.
        float[] anchos = new float[columnas];
        Integer[] orden = new Integer[columnas];
        for (int c = 0; c < columnas; c++) orden[c] = c;
        Arrays.sort(orden, (a, b) -> Float.compare(natural[a], natural[b]));
        float resto = disponible;
        int quedan = columnas;
        for (int k = 0; k < columnas; k++) {
            int c = orden[k];
            float parte = resto / quedan;
            anchos[c] = Math.min(natural[c], parte);
            resto -= anchos[c];
            quedan--;
        }
        return anchos;
    }

    private static byte[] pagina(Tabla t, Pagina p, int indice, int total, float[] anchos, boolean[] derecha,
                                 float anchoPagina, float altoPagina) {
        StringBuilder s = new StringBuilder();
        float y = altoPagina - MARGEN;
        if (indice == 0) {
            y -= LETRA_TITULO;
            texto(s, "F2", LETRA_TITULO, MARGEN, y, t.nombre() == null ? "" : t.nombre());
            y -= 8;
            for (String linea : t.lineas()) {
                y -= ALTO_FILA;
                texto(s, "F1", LETRA, MARGEN, y, recortar(linea, anchoPagina - 2 * MARGEN, false));
            }
            if (!t.lineas().isEmpty()) y -= 6;
        }
        // Encabezado de la tabla.
        y -= ALTO_FILA;
        fila(s, t.encabezados(), null, true, y, anchos, derecha, true);
        float ancho = 0;
        for (float a : anchos) ancho += a;
        s.append("0.5 w ").append(f(MARGEN)).append(' ').append(f(y - 3)).append(" m ")
                .append(f(MARGEN + ancho)).append(' ').append(f(y - 3)).append(" l S\n");
        for (int r = p.desde(); r < p.hasta(); r++) {
            Tabla.Fila fila = t.filas().get(r);
            y -= ALTO_FILA;
            if (fila.resaltada()) {
                s.append("0.3 w ").append(f(MARGEN)).append(' ').append(f(y + ALTO_FILA - 3)).append(" m ")
                        .append(f(MARGEN + ancho)).append(' ').append(f(y + ALTO_FILA - 3)).append(" l S\n");
            }
            fila(s, fila.valores(), t, fila.resaltada(), y, anchos, derecha, false);
        }
        String pie = "Página " + (indice + 1) + " de " + total;
        texto(s, "F1", LETRA, (anchoPagina - ancho(pie, false, LETRA)) / 2, MARGEN / 2, pie);
        return s.toString().getBytes(StandardCharsets.ISO_8859_1);
    }

    private static void fila(StringBuilder s, List<?> valores, Tabla t, boolean negrita, float y, float[] anchos,
                             boolean[] derecha, boolean encabezado) {
        float x = MARGEN;
        for (int c = 0; c < anchos.length; c++) {
            Object v = c < valores.size() ? valores.get(c) : null;
            String texto = encabezado ? String.valueOf(v) : celda(v, t.tipo(c));
            texto = recortar(texto, anchos[c] - 2 * RELLENO, negrita);
            float tx = derecha[c] && (encabezado || v instanceof Number)
                    ? x + anchos[c] - RELLENO - ancho(texto, negrita, LETRA) : x + RELLENO;
            if (!texto.isEmpty()) texto(s, negrita ? "F2" : "F1", LETRA, tx, y, texto);
            x += anchos[c];
        }
    }

    private static void texto(StringBuilder s, String fuente, float letra, float x, float y, String texto) {
        s.append("BT /").append(fuente).append(' ').append(f(letra)).append(" Tf ").append(f(x)).append(' ')
                .append(f(y)).append(" Td (");
        for (int i = 0; i < texto.length(); i++) {
            int c = winAnsi(texto.charAt(i));
            if (c == '(' || c == ')' || c == '\\') s.append('\\');
            s.append((char) c);
        }
        s.append(") Tj ET\n");
    }

    private static String f(float v) {
        return String.format(Locale.US, "%.2f", v);
    }

    private static byte[] documento(List<byte[]> contenidos, float ancho, float alto) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        List<Integer> posiciones = new ArrayList<>();
        escribir(out, "%PDF-1.4\n%âãÏÓ\n");
        int paginas = contenidos.size();
        // 1 catálogo, 2 páginas, 3 Helvetica, 4 Helvetica-Bold, luego por página: página y contenido.
        StringBuilder kids = new StringBuilder();
        for (int p = 0; p < paginas; p++) kids.append(5 + 2 * p).append(" 0 R ");
        objeto(out, posiciones, 1, "<< /Type /Catalog /Pages 2 0 R >>");
        objeto(out, posiciones, 2, "<< /Type /Pages /Kids [" + kids.toString().trim() + "] /Count " + paginas + " >>");
        objeto(out, posiciones, 3, "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>");
        objeto(out, posiciones, 4,
                "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>");
        for (int p = 0; p < paginas; p++) {
            int pagina = 5 + 2 * p;
            objeto(out, posiciones, pagina, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 " + (int) ancho + " "
                    + (int) alto + "] /Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents " + (pagina + 1)
                    + " 0 R >>");
            byte[] c = contenidos.get(p);
            posiciones.add(out.size());
            escribir(out, (pagina + 1) + " 0 obj\n<< /Length " + c.length + " >>\nstream\n");
            out.writeBytes(c);
            escribir(out, "\nendstream\nendobj\n");
        }
        int xref = out.size();
        StringBuilder x = new StringBuilder("xref\n0 " + (posiciones.size() + 1) + "\n0000000000 65535 f \n");
        for (int pos : posiciones) x.append(String.format("%010d 00000 n \n", pos));
        x.append("trailer\n<< /Size ").append(posiciones.size() + 1).append(" /Root 1 0 R >>\nstartxref\n")
                .append(xref).append("\n%%EOF\n");
        escribir(out, x.toString());
        return out.toByteArray();
    }

    private static void objeto(ByteArrayOutputStream out, List<Integer> posiciones, int numero, String cuerpo) {
        posiciones.add(out.size());
        escribir(out, numero + " 0 obj\n" + cuerpo + "\nendobj\n");
    }

    private static void escribir(ByteArrayOutputStream out, String s) {
        out.writeBytes(s.getBytes(StandardCharsets.ISO_8859_1));
    }
}
