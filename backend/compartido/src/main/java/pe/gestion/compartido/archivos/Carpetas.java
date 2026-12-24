package pe.gestion.compartido.archivos;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

/** Operaciones sobre carpetas completas. */
final class Carpetas {

    private Carpetas() {}

    /** Borra la carpeta con todo su contenido; no falla si no existe. */
    static void borrar(Path carpeta) {
        if (!Files.exists(carpeta)) return;
        try (Stream<Path> todo = Files.walk(carpeta)) {
            for (Path p : todo.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(p);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo borrar " + carpeta, e);
        }
    }
}
