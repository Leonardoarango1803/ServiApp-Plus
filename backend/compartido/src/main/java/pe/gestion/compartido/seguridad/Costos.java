package pe.gestion.compartido.seguridad;

/** Permiso para ver los costos y la ganancia, en los reportes, los indicadores y el inventario. */
public final class Costos {

    public static final String PERMISO = "INVENTARIO:COSTOS";

    /** Poner costos y precios: abre el costo de la ficha, que es lo que esa persona escribe. */
    private static final String PONER = "INVENTARIO:PRECIOS";

    private Costos() {}

    /** Si el usuario actual puede ver costos y ganancia. */
    public static boolean visibles() {
        return UsuarioActual.permisos().contains(PERMISO);
    }

    /** Si puede ver el costo y el margen en la ficha de un producto o un modelo. No abre el kárdex ni los traslados. */
    public static boolean visiblesEnFicha() {
        return visibles() || UsuarioActual.permisos().contains(PONER);
    }
}
