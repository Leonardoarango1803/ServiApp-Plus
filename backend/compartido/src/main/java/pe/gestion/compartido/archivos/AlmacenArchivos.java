package pe.gestion.compartido.archivos;

import java.io.InputStream;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Almacenamiento de archivos de las empresas (fotos de productos, logo y banners de la tienda web). La ruta la arma
 * el servidor con la empresa, la carpeta y un identificador aleatorio; nunca con el nombre que manda el cliente.
 */
public interface AlmacenArchivos {

    /** Guarda el contenido y devuelve su ruta relativa, {@code <empresa>/<carpeta>/<uuid>.<extension>}. */
    String guardar(UUID empresaId, String carpeta, String extension, byte[] contenido);

    /** Contenido del archivo, si existe. */
    Optional<byte[]> abrir(String ruta);

    /** Borra el archivo; no falla si no existe. */
    void eliminar(String ruta);

    // ---- Carpeta completa de una empresa: respaldo, restauración y eliminación ----

    /** Rutas de todos los archivos de la empresa, ordenadas. */
    List<String> listar(UUID empresaId);

    /** Tamaño en bytes del archivo, o -1 si no existe. */
    long tamano(String ruta);

    /**
     * Guarda un archivo de la empresa en una carpeta de preparación ({@code <empresa>.<preparacion>}), sin tocar los
     * archivos vigentes. La ruta es la que tenía el archivo, {@code <empresa>/<carpeta>/<uuid>.<ext>}.
     */
    void prepararArchivo(UUID empresaId, String preparacion, String ruta, InputStream contenido);

    /**
     * Pone la preparación como carpeta vigente de la empresa y deja la vigente como {@code <empresa>.<anterior>}. Sin
     * preparación (respaldo sin archivos), la empresa queda sin archivos. La carpeta anterior se crea siempre (vacía si
     * la empresa no tenía archivos): su existencia marca que el cambio empezó.
     */
    void activarPreparacion(UUID empresaId, String preparacion, String anterior);

    /**
     * Deshace {@link #activarPreparacion}, también uno interrumpido a la mitad: la anterior vuelve a ser la vigente y lo
     * que estaba vigente queda como preparación. Si el cambio no empezó (no hay carpeta anterior) no hace nada y
     * devuelve falso.
     */
    boolean revertirActivacion(UUID empresaId, String preparacion, String anterior);

    /** Borra la carpeta {@code <empresa>.<sufijo>}; no falla si no existe. */
    void descartar(UUID empresaId, String sufijo);

    /** Borra la carpeta de la empresa y todas sus carpetas de preparación o anteriores. */
    void eliminarTodo(UUID empresaId);
}
