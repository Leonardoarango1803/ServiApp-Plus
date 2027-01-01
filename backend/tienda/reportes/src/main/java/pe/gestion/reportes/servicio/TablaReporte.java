package pe.gestion.reportes.servicio;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import pe.gestion.compartido.exportacion.Tabla;
import pe.gestion.reportes.consulta.DescripcionFiltros;
import pe.gestion.reportes.servicio.EjecucionReportes.ColumnaResultado;
import pe.gestion.reportes.servicio.EjecucionReportes.Fila;
import pe.gestion.reportes.servicio.EjecucionReportes.Resultado;
import pe.gestion.reportes.servicio.ReportesServicio.ParaExportar;

/**
 * Tabla de exportación de un reporte: encabezado con las etiquetas, las filas, "Subtotal &lt;grupo&gt;" tras cada
 * grupo del primer nivel y "Total" al final; para el PDF, además, los filtros resueltos y la fecha de generación.
 */
public final class TablaReporte {

    private static final DateTimeFormatter GENERADO = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private TablaReporte() {}

    public static Tabla tabla(ParaExportar p, LocalDateTime ahora) {
        Resultado r = p.resultado();
        List<ColumnaResultado> columnas = r.columnas();
        List<String> lineas = new ArrayList<>(DescripcionFiltros.describir(p.fuente(), p.filtros(),
                ahora.toLocalDate()));
        if (r.costosOcultos()) lineas.add("Sin costos ni ganancia");
        lineas.add("Generado el " + ahora.format(GENERADO));

        List<String> agrupar = p.definicion().agruparSeguro();
        int etiqueta = agrupar.isEmpty() ? 0 : indice(columnas, agrupar.get(0));
        List<Tabla.Fila> filas = new ArrayList<>();
        for (Fila f : r.filas()) {
            List<Object> valores = new ArrayList<>(f.valores());
            if (EjecucionReportes.SUBTOTAL.equals(f.nivel())) {
                valores.set(etiqueta, "Subtotal " + (valores.get(etiqueta) == null ? "(vacío)" : valores.get(etiqueta)));
                filas.add(new Tabla.Fila(Tabla.SUBTOTAL, valores));
            } else if (EjecucionReportes.TOTAL.equals(f.nivel())) {
                valores.set(etiqueta, "Total");
                filas.add(new Tabla.Fila(Tabla.TOTAL, valores));
            } else {
                filas.add(new Tabla.Fila(Tabla.DETALLE, valores));
            }
        }
        if (agrupar.isEmpty() && r.totales() != null) {
            List<Object> totales = new ArrayList<>(r.totales());
            int libre = totales.indexOf(null);
            if (libre >= 0) totales.set(libre, "Total");
            filas.add(new Tabla.Fila(Tabla.TOTAL, totales));
        }
        return new Tabla(p.nombre(), lineas, columnas.stream().map(ColumnaResultado::etiqueta).toList(),
                columnas.stream().map(ColumnaResultado::tipo).toList(), filas);
    }

    /** Nombre del archivo: el del reporte, sin caracteres que los sistemas de archivos rechazan, y la fecha. */
    public static String archivo(String nombre, LocalDateTime ahora) {
        String limpio = nombre.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", " ").replaceAll("\\s+", " ").trim();
        return (limpio.isEmpty() ? "reporte" : limpio) + " " + ahora.toLocalDate();
    }

    private static int indice(List<ColumnaResultado> columnas, String codigo) {
        for (int i = 0; i < columnas.size(); i++) if (columnas.get(i).codigo().equals(codigo)) return i;
        return 0;
    }
}
