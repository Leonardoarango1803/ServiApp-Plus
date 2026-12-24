package pe.gestion.compartido.exportacion;

import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** CSV en UTF-8 con BOM, separado por comas, con punto decimal y fechas AAAA-MM-DD. */
public final class Csv {

    private static final byte[] BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

    private Csv() {}

    static String celda(Object v) {
        if (v == null) return "";
        // Solo los textos se neutralizan: un monto o una cantidad negativa se escribe tal cual.
        String s = v instanceof BigDecimal b ? b.toPlainString()
                : v instanceof String t ? Neutralizar.texto(t) : v.toString();
        if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) {
            return '"' + s.replace("\"", "\"\"") + '"';
        }
        return s;
    }

    private static void fila(Appendable sb, List<?> valores) throws IOException {
        for (int i = 0; i < valores.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(celda(valores.get(i)));
        }
        sb.append("\r\n");
    }

    public static byte[] escribir(Tabla t) {
        StringBuilder sb = new StringBuilder();
        try {
            fila(sb, t.encabezados());
            for (Tabla.Fila f : t.filas()) fila(sb, f.valores());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(BOM);
        out.writeBytes(sb.toString().getBytes(StandardCharsets.UTF_8));
        return out.toByteArray();
    }

    /**
     * Abre un CSV que se escribe por flujo, fila a fila, sin armar el archivo entero en memoria: escribe el BOM y
     * devuelve un escritor para {@link #fila(Writer, List)}. Quien lo abre debe vaciarlo ({@code flush}) al terminar.
     */
    public static Writer abrir(OutputStream out) throws IOException {
        out.write(BOM);
        return new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8));
    }

    /** Escribe una fila con las mismas reglas que {@link #escribir(Tabla)}, incluida la neutralización de fórmulas. */
    public static void fila(Writer escritor, List<?> valores) throws IOException {
        fila((Appendable) escritor, valores);
    }
}
