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

    /**
     * Un campo de la fuente. {@code columna} es la columna de la vista (identificador simple, nunca se expone);
     * {@code valores}, los valores posibles de una lista cerrada (vacía si es libre).
     */
    record Campo(String codigo, String etiqueta, String tipo, String columna, List<String> valores) {

        public Campo(String codigo, String etiqueta, String tipo, String columna) {
            this(codigo, etiqueta, tipo, columna, List.of());
        }

        public boolean numerico() {
            return ENTERO.equals(tipo) || DECIMAL.equals(tipo) || DINERO.equals(tipo);
        }
    }

    /** Fuente declarada con valores fijos, para que cada módulo publique las suyas como beans. */
    record Simple(String codigo, String nombre, String grupo, String modulo, String permiso, String vista,
                  String campoFecha, List<Campo> campos) implements FuenteReporte {}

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

    List<Campo> campos();

    default Campo campo(String codigo) {
        return campos().stream().filter(c -> c.codigo().equals(codigo)).findFirst().orElse(null);
    }
}
