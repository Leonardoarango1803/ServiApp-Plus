package pe.gestion.compartido.archivos;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Archivos en disco bajo {@code app.archivos.dir} (variable {@code ARCHIVOS_DIR}). Carpetas 0700 y archivos 0600, solo
 * para el usuario del servicio ({@link CarpetaPrivada}).
 */
@Component
class AlmacenArchivosDisco implements AlmacenArchivos {

    private static final Pattern CARPETA = Pattern.compile("^[a-z]+(/[a-z]+)*$");
    private static final Pattern EXTENSION = Pattern.compile("^[a-z0-9]{1,5}$");
    private static final Pattern RUTA = Pattern.compile(
            "^[0-9a-f-]{36}(/[a-z]+)+/[0-9a-f-]{36}\\.[a-z0-9]{1,5}$");

    private final Path raiz;

    AlmacenArchivosDisco(@Value("${app.archivos.dir:${java.io.tmpdir}/gestion-archivos}") String dir) {
        this.raiz = CarpetaPrivada.preparar(Path.of(dir));
    }

    @Override
    public String guardar(UUID empresaId, String carpeta, String extension, byte[] contenido) {
        if (!CARPETA.matcher(carpeta).matches() || !EXTENSION.matcher(extension).matches()) {
            throw new IllegalArgumentException("Carpeta o extensión inválida");
        }
        String ruta = empresaId + "/" + carpeta + "/" + UUID.randomUUID() + "." + extension;
        Path destino = resolver(ruta);
        try {
            CarpetaPrivada.crearCarpetas(destino.getParent());
            try (OutputStream out = CarpetaPrivada.escribir(destino, StandardOpenOption.CREATE_NEW)) {
                out.write(contenido);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo guardar el archivo", e);
        }
        return ruta;
    }

    @Override
    public Optional<byte[]> abrir(String ruta) {
        if (ruta == null || !RUTA.matcher(ruta).matches()) return Optional.empty();
        Path origen = resolver(ruta);
        try {
            return Files.isRegularFile(origen) ? Optional.of(Files.readAllBytes(origen)) : Optional.empty();
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer el archivo", e);
        }
    }

    @Override
    public void eliminar(String ruta) {
        if (ruta == null || !RUTA.matcher(ruta).matches()) return;
        try {
            Files.deleteIfExists(resolver(ruta));
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo borrar el archivo", e);
        }
    }

    private static final Pattern SUFIJO = Pattern.compile("^[a-z0-9-]{1,60}$");

    private Path carpeta(UUID empresaId) {
        return resolver(empresaId.toString());
    }

    private Path carpeta(UUID empresaId, String sufijo) {
        if (sufijo == null || !SUFIJO.matcher(sufijo).matches()) {
            throw new IllegalArgumentException("Sufijo de carpeta inválido: " + sufijo);
        }
        return resolver(empresaId + "." + sufijo);
    }

    @Override
    public List<String> listar(UUID empresaId) {
        Path base = carpeta(empresaId);
        if (!Files.isDirectory(base)) return List.of();
        try (Stream<Path> todo = Files.walk(base)) {
            return todo.filter(Files::isRegularFile)
                    .map(p -> raiz.relativize(p).toString().replace('\\', '/'))
                    .filter(r -> RUTA.matcher(r).matches())
                    .sorted()
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudieron listar los archivos de la empresa", e);
        }
    }

    @Override
    public long tamano(String ruta) {
        if (ruta == null || !RUTA.matcher(ruta).matches()) return -1;
        try {
            Path p = resolver(ruta);
            return Files.isRegularFile(p) ? Files.size(p) : -1;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void prepararArchivo(UUID empresaId, String preparacion, String ruta, InputStream contenido) {
        String prefijo = empresaId + "/";
        if (ruta == null || !RUTA.matcher(ruta).matches() || !ruta.startsWith(prefijo)) {
            throw new IllegalArgumentException("Ruta de archivo inválida: " + ruta);
        }
        Path base = carpeta(empresaId, preparacion);
        Path destino = base.resolve(ruta.substring(prefijo.length())).normalize();
        if (!destino.startsWith(base)) throw new IllegalArgumentException("Ruta fuera de la preparación");
        try {
            CarpetaPrivada.crearCarpetas(destino.getParent());
            // Como REPLACE_EXISTING: el archivo se crea de nuevo, con 0600.
            Files.deleteIfExists(destino);
            try (OutputStream out = CarpetaPrivada.escribir(destino, StandardOpenOption.CREATE_NEW)) {
                contenido.transferTo(out);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo preparar el archivo " + ruta, e);
        }
    }

    @Override
    public void activarPreparacion(UUID empresaId, String preparacion, String anterior) {
        Path vigente = carpeta(empresaId);
        Path prep = carpeta(empresaId, preparacion);
        Path ant = carpeta(empresaId, anterior);
        try {
            Carpetas.borrar(ant);
            if (Files.exists(vigente)) {
                Files.move(vigente, ant, StandardCopyOption.ATOMIC_MOVE);
            } else {
                CarpetaPrivada.crearCarpetas(ant);
            }
            if (Files.exists(prep)) Files.move(prep, vigente, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudieron cambiar los archivos de la empresa", e);
        }
    }

    @Override
    public boolean revertirActivacion(UUID empresaId, String preparacion, String anterior) {
        Path vigente = carpeta(empresaId);
        Path prep = carpeta(empresaId, preparacion);
        Path ant = carpeta(empresaId, anterior);
        if (!Files.isDirectory(ant)) return false;
        try {
            Carpetas.borrar(prep);
            if (Files.exists(vigente)) Files.move(vigente, prep, StandardCopyOption.ATOMIC_MOVE);
            Files.move(ant, vigente, StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudieron devolver los archivos de la empresa", e);
        }
    }

    @Override
    public void descartar(UUID empresaId, String sufijo) {
        Carpetas.borrar(carpeta(empresaId, sufijo));
    }

    @Override
    public void eliminarTodo(UUID empresaId) {
        Carpetas.borrar(carpeta(empresaId));
        if (!Files.isDirectory(raiz)) return;
        String prefijo = empresaId + ".";
        try (Stream<Path> hijos = Files.list(raiz)) {
            for (Path p : hijos.filter(p -> p.getFileName().toString().startsWith(prefijo)).toList()) {
                Carpetas.borrar(p);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudieron borrar los archivos de la empresa", e);
        }
    }

    private Path resolver(String ruta) {
        Path p = raiz.resolve(ruta).normalize();
        if (!p.startsWith(raiz)) throw new IllegalArgumentException("Ruta fuera del almacenamiento");
        return p;
    }
}
