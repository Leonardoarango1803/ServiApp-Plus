package pe.gestion.compartido.archivos;

import java.io.InputStream;
import java.io.OutputStream;

/**
 * Almacén de respaldos y exportaciones, separado del de archivos de las empresas: otra retención, otro tamaño y, más
 * adelante, otro destino. Los nombres son rutas relativas en minúsculas, como {@code <empresa>/<respaldo>.resp}.
 */
public interface AlmacenRespaldos {

    /** Escritura en curso: queda visible con su nombre al cerrarla; {@link #descartar()} la abandona sin dejar rastro. */
    abstract class Escritura extends OutputStream {
        public abstract void descartar();
    }

    /** Abre el archivo para escribirlo. */
    Escritura escribir(String nombre);

    InputStream leer(String nombre);

    boolean existe(String nombre);

    long tamano(String nombre);

    /** Borra el archivo; no falla si no existe. */
    void eliminar(String nombre);

    /** Borra una carpeta con todo su contenido; no falla si no existe. */
    void eliminarCarpeta(String carpeta);
}
