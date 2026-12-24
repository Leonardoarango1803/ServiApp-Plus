package pe.gestion.compartido.archivos;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Respaldos en disco bajo {@code app.respaldos.directorio}; conviene montarlo en otro volumen que la base. Carpetas
 * 0700 y archivos 0600, solo para el usuario del servicio ({@link CarpetaPrivada}).
 */
@Component
class AlmacenRespaldosDisco implements AlmacenRespaldos {

    private static final Pattern NOMBRE = Pattern.compile("^[a-z0-9-]+(/[a-z0-9-]+)*(\\.[a-z]{2,4})?$");

    private final Path raiz;

    AlmacenRespaldosDisco(@Value("${app.respaldos.directorio:${java.io.tmpdir}/gestion-respaldos}") String dir) {
        this.raiz = CarpetaPrivada.preparar(Path.of(dir));
    }

    private Path resolver(String nombre) {
        if (nombre == null || !NOMBRE.matcher(nombre).matches()) {
            throw new IllegalArgumentException("Nombre de respaldo inválido: " + nombre);
        }
        Path p = raiz.resolve(nombre).normalize();
        if (!p.startsWith(raiz) || p.equals(raiz)) throw new IllegalArgumentException("Ruta fuera del almacén");
        return p;
    }

    @Override
    public Escritura escribir(String nombre) {
        Path destino = resolver(nombre);
        Path parcial = destino.resolveSibling(destino.getFileName() + ".parcial");
        try {
            CarpetaPrivada.crearCarpetas(destino.getParent());
            OutputStream out = CarpetaPrivada.escribir(parcial);
            return new Escritura() {
                private boolean cerrado;

                @Override
                public void write(int b) throws IOException {
                    out.write(b);
                }

                @Override
                public void write(byte[] b, int desde, int largo) throws IOException {
                    out.write(b, desde, largo);
                }

                @Override
                public void flush() throws IOException {
                    out.flush();
                }

                @Override
                public void close() throws IOException {
                    if (cerrado) return;
                    cerrado = true;
                    out.close();
                    Files.move(parcial, destino, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                }

                @Override
                public void descartar() {
                    if (cerrado) return;
                    cerrado = true;
                    try {
                        out.close();
                        Files.deleteIfExists(parcial);
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                }
            };
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo crear el respaldo " + nombre, e);
        }
    }

    @Override
    public InputStream leer(String nombre) {
        try {
            return Files.newInputStream(resolver(nombre));
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer el respaldo " + nombre, e);
        }
    }

    @Override
    public boolean existe(String nombre) {
        return Files.isRegularFile(resolver(nombre));
    }

    @Override
    public long tamano(String nombre) {
        try {
            return Files.size(resolver(nombre));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void eliminar(String nombre) {
        Path p = resolver(nombre);
        try {
            Files.deleteIfExists(p);
            Files.deleteIfExists(p.resolveSibling(p.getFileName() + ".parcial"));
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo borrar el respaldo " + nombre, e);
        }
    }

    @Override
    public void eliminarCarpeta(String carpeta) {
        Carpetas.borrar(resolver(carpeta));
    }
}
