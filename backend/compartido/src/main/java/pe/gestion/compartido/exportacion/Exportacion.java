package pe.gestion.compartido.exportacion;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import pe.gestion.compartido.error.ErrorNegocio;

/** Descarga de una tabla como CSV, Excel o PDF según el parámetro {@code formato}. */
public final class Exportacion {

    public static final String CSV = "csv";
    public static final String XLSX = "xlsx";
    public static final String PDF = "pdf";
    private static final Set<String> HOJAS = Set.of(CSV, XLSX);
    private static final Set<String> TODOS = Set.of(CSV, XLSX, PDF);

    private Exportacion() {}

    private static String formato(String formato, Set<String> permitidos) {
        if (formato == null || formato.isBlank()) return null;
        String f = formato.trim().toLowerCase(Locale.ROOT);
        if (!permitidos.contains(f)) {
            throw ErrorNegocio.validacion("formato", "Formato no soportado: " + formato + ". Use "
                    + String.join(", ", permitidos.stream().sorted().toList()));
        }
        return f;
    }

    /** csv o xlsx normalizado, nulo si no se pidió; otro valor es un error de validación. */
    public static String formato(String formato) {
        return formato(formato, HOJAS);
    }

    /** csv, xlsx o pdf normalizado, nulo si no se pidió; otro valor es un error de validación. */
    public static String formatoConPdf(String formato) {
        return formato(formato, TODOS);
    }

    public static ResponseEntity<byte[]> descarga(Tabla tabla, String formato, String archivo) {
        byte[] contenido;
        MediaType tipo;
        switch (formato) {
            case CSV -> {
                contenido = Csv.escribir(tabla);
                tipo = new MediaType("text", "csv", StandardCharsets.UTF_8);
            }
            case PDF -> {
                contenido = Pdf.escribir(tabla);
                tipo = MediaType.APPLICATION_PDF;
            }
            default -> {
                contenido = Xlsx.escribir(tabla);
                tipo = MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            }
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(archivo + "." + formato, StandardCharsets.UTF_8).build().toString())
                .contentType(tipo)
                .body(contenido);
    }
}
