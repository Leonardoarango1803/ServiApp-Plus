package pe.gestion.compartido.api;

import java.util.List;

/**
 * Una fuente de datos para los reportes personalizados: una vista de solo lectura {@code rpt_*} que publica el módulo
 * dueño de los datos, con la descripción de sus campos. La implementa cada módulo; la consume reportes, que solo arma
 * consultas con los nombres de vista y columna declarados aquí.
 */
public interface FuenteReporte {

    String TEXTO = "TEXTO";
    String ENTERO = "ENTERO";
    String DECIMAL = "DECIMAL";
    String DINERO = "DINERO";
    String FECHA = "FECHA";
    String BOOLEANO = "BOOLEANO";

    /** Permiso para ver los campos marcados como costo o ganancia (cambio permiso-costos-y-ganancia). */
    String PERMISO_COSTOS = "INVENTARIO:COSTOS";

    /**
     * Un campo de la fuente. {@code columna} es la columna de la vista (identificador simple, nunca se expone);
     * {@code valores}, los valores posibles de una lista cerrada (vacía si es libre); {@code costo}, si muestra o
     * permite calcular un costo o una ganancia, y entonces solo se entrega con {@link #PERMISO_COSTOS}.
     */
    record Campo(String codigo, String etiqueta, String tipo, String columna, List<String> valores, boolean costo) {

        public Campo(String codigo, String etiqueta, String tipo, String columna, List<String> valores) {
            this(codigo, etiqueta, tipo, columna, valores, false);
        }

        public Campo(String codigo, String etiqueta, String tipo, String columna) {
            this(codigo, etiqueta, tipo, columna, List.of(), false);
        }

        /** El mismo campo, marcado como costo o ganancia. */
        public Campo deCosto() {
            return new Campo(codigo, etiqueta, tipo, columna, valores, true);
        }

        public boolean numerico() {
            return ENTERO.equals(tipo) || DECIMAL.equals(tipo) || DINERO.equals(tipo);
        }
    }

    /** Fuente declarada con valores fijos, para que cada módulo publique las suyas como beans. */
    record Simple(String codigo, String nombre, String grupo, String modulo, String permiso, String vista,
                  String campoFecha, String columnaSede, List<Campo> campos) implements FuenteReporte {}

    String codigo();

    String nombre();

    /** Grupo para mostrar el catálogo: Ventas, Inventario, Compras, Caja, Gastos y cobranzas. */
    String grupo();

    /** Módulo que debe estar activo. */
    String modulo();

    /** Permiso de ver que debe tener el usuario. */
    String permiso();

    /** Vista de solo lectura en la base de la empresa. */
    String vista();

    /** Código del campo de fecha principal; nulo si la fuente es una foto del momento (stock). */
    String campoFecha();

    /**
     * Columna de la vista con la sede de cada fila (identificador simple, nunca se expone), o {@code null} si la fuente
     * es de toda la empresa. Sin valor por defecto a propósito: una fuente nueva no puede quedar sin filtrar por sede por
     * olvido. Las filas con la columna nula son de toda la empresa y las ve quien pueda usar la fuente.
     */
    String columnaSede();

    List<Campo> campos();

    default Campo campo(String codigo) {
        return campos().stream().filter(c -> c.codigo().equals(codigo)).findFirst().orElse(null);
    }
}
