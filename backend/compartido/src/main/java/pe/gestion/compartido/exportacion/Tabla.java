package pe.gestion.compartido.exportacion;

import java.util.ArrayList;
import java.util.List;

/**
 * Datos de un archivo exportado: título, líneas de encabezado (filtros aplicados, fecha de generación), columnas con su
 * tipo y filas marcadas como detalle, subtotal o total.
 *
 * @param tipos tipo de cada columna ({@code TEXTO}, {@code ENTERO}, {@code DECIMAL}, {@code DINERO}, {@code FECHA},
 *              {@code BOOLEANO}); nulo para deducirlo del valor
 */
public record Tabla(String nombre, List<String> lineas, List<String> encabezados, List<String> tipos,
                    List<Fila> filas) {

    public static final String DETALLE = "DETALLE";
    public static final String SUBTOTAL = "SUBTOTAL";
    public static final String TOTAL = "TOTAL";

    public record Fila(String nivel, List<Object> valores) {

        public boolean resaltada() {
            return !DETALLE.equals(nivel);
        }
    }

    /** Tabla simple: filas de detalle y una fila de totales opcional (nula si no hay). */
    public Tabla(String nombre, List<String> encabezados, List<List<Object>> filas, List<Object> totales) {
        this(nombre, List.of(), encabezados, null, conTotales(filas, totales));
    }

    private static List<Fila> conTotales(List<List<Object>> filas, List<Object> totales) {
        List<Fila> resultado = new ArrayList<>();
        filas.forEach(f -> resultado.add(new Fila(DETALLE, f)));
        if (totales != null) resultado.add(new Fila(TOTAL, totales));
        return resultado;
    }

    public String tipo(int columna) {
        return tipos == null || columna >= tipos.size() ? null : tipos.get(columna);
    }
}
