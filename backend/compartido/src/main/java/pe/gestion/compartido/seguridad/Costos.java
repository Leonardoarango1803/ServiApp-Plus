package pe.gestion.compartido.seguridad;

/** Permiso para ver los costos y la ganancia, que usan los reportes y los indicadores al costo. */
public final class Costos {

    public static final String PERMISO = "INVENTARIO:COSTOS";

    private Costos() {}

    /** Si el usuario actual puede ver costos y ganancia. */
    public static boolean visibles() {
        return UsuarioActual.permisos().contains(PERMISO);
    }
}
