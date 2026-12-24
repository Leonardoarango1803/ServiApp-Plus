package pe.gestion.compartido.archivos;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.channels.Channels;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFileAttributes;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.nio.file.attribute.UserPrincipal;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Carpetas y archivos en disco solo para el usuario del servicio: carpetas 0700 y archivos 0600.
 *
 * <p>{@link #preparar} se llama al construir cada almacén en disco. Una carpeta raíz que es un enlace simbólico o que
 * pertenece a otro usuario impide arrancar; una propia con permisos de grupo u otros se deja en 0700 con un aviso. En
 * un sistema de archivos sin permisos POSIX (Windows en desarrollo) se omiten los permisos con un aviso.
 */
public final class CarpetaPrivada {

    private static final Logger log = LoggerFactory.getLogger(CarpetaPrivada.class);

    /** Permisos de las carpetas: solo el usuario del servicio (0700). */
    public static final Set<PosixFilePermission> PERMISOS_CARPETA = PosixFilePermissions.fromString("rwx------");

    /** Permisos de los archivos: lectura y escritura solo para el usuario del servicio (0600). */
    public static final Set<PosixFilePermission> PERMISOS_ARCHIVO = PosixFilePermissions.fromString("rw-------");

    private static final Set<PosixFilePermission> DE_GRUPO_U_OTROS = EnumSet.of(
            PosixFilePermission.GROUP_READ, PosixFilePermission.GROUP_WRITE, PosixFilePermission.GROUP_EXECUTE,
            PosixFilePermission.OTHERS_READ, PosixFilePermission.OTHERS_WRITE, PosixFilePermission.OTHERS_EXECUTE);

    /** Problemas de una carpeta raíz que ya existe. */
    public enum Problema {
        /** Es un enlace simbólico: impide arrancar. */
        ENLACE,
        /** Pertenece a otro usuario: impide arrancar. */
        OTRO_DUENO,
        /** Es del servicio, pero el grupo u otros tienen algún permiso: se deja en 0700. */
        PERMISOS_ABIERTOS
    }

    private CarpetaPrivada() {}

    /**
     * Problemas de una carpeta existente según sus atributos, leídos sin seguir enlaces. Un enlace solo informa
     * {@link Problema#ENLACE}, porque el dueño y los permisos que se leen son los del enlace.
     */
    public static Set<Problema> problemas(boolean esEnlace, boolean esDelServicio, Set<PosixFilePermission> permisos) {
        if (esEnlace) {
            return EnumSet.of(Problema.ENLACE);
        }
        Set<Problema> problemas = EnumSet.noneOf(Problema.class);
        if (!esDelServicio) {
            problemas.add(Problema.OTRO_DUENO);
        }
        if (permisos != null && permisos.stream().anyMatch(DE_GRUPO_U_OTROS::contains)) {
            problemas.add(Problema.PERMISOS_ABIERTOS);
        }
        return problemas;
    }

    /**
     * Crea la carpeta raíz si falta (0700; las carpetas padre con los permisos por defecto) o comprueba la existente.
     * Devuelve la ruta absoluta y normalizada.
     *
     * @throws IllegalStateException si la carpeta es un enlace simbólico, pertenece a otro usuario o no es una carpeta
     */
    public static Path preparar(Path raiz) {
        Path carpeta = raiz.toAbsolutePath().normalize();
        try {
            if (!posix(carpeta)) {
                Files.createDirectories(carpeta);
                log.warn("El sistema de archivos de {} no tiene permisos POSIX: no se pudo restringir la carpeta al "
                        + "usuario del servicio", carpeta);
                return carpeta;
            }
            if (!Files.exists(carpeta, LinkOption.NOFOLLOW_LINKS)) {
                if (carpeta.getParent() != null) {
                    Files.createDirectories(carpeta.getParent());
                }
                try {
                    Files.createDirectory(carpeta, PosixFilePermissions.asFileAttribute(PERMISOS_CARPETA));
                } catch (FileAlreadyExistsException e) {
                    // Otro proceso la creó a la vez: se comprueba como cualquier carpeta existente.
                }
            }
            comprobar(carpeta);
            return carpeta;
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo preparar la carpeta " + carpeta, e);
        }
    }

    private static void comprobar(Path carpeta) throws IOException {
        PosixFileAttributes atributos = Files.readAttributes(carpeta, PosixFileAttributes.class,
                LinkOption.NOFOLLOW_LINKS);
        Set<Problema> problemas = problemas(atributos.isSymbolicLink(),
                usuarioDelServicio(carpeta).equals(atributos.owner()), atributos.permissions());
        if (problemas.contains(Problema.ENLACE)) {
            throw new IllegalStateException("La carpeta " + carpeta + " es un enlace simbólico; configure una carpeta "
                    + "real del usuario del servicio");
        }
        if (problemas.contains(Problema.OTRO_DUENO)) {
            throw new IllegalStateException("La carpeta " + carpeta + " pertenece a otro usuario ("
                    + atributos.owner().getName() + "); bórrela o configure otra carpeta");
        }
        if (!atributos.isDirectory()) {
            throw new IllegalStateException("La ruta " + carpeta + " no es una carpeta");
        }
        if (problemas.contains(Problema.PERMISOS_ABIERTOS)) {
            Files.setPosixFilePermissions(carpeta, PERMISOS_CARPETA);
            log.warn("La carpeta {} tenía permisos {}: se dejó en 0700, solo para el usuario del servicio", carpeta,
                    PosixFilePermissions.toString(atributos.permissions()));
        }
    }

    /**
     * Usuario con que corre el servicio: el dueño de un archivo temporal que crea el propio proceso. No depende de que
     * el usuario tenga nombre (un contenedor puede correr con un UID sin entrada en passwd).
     */
    private static UserPrincipal usuarioDelServicio(Path carpeta) throws IOException {
        Path prueba = Files.createTempFile(".duenio-", ".tmp");
        try {
            return Files.getOwner(prueba, LinkOption.NOFOLLOW_LINKS);
        } finally {
            Files.deleteIfExists(prueba);
        }
    }

    /** El sistema de archivos de la ruta admite permisos POSIX. */
    static boolean posix(Path ruta) {
        return ruta.getFileSystem().supportedFileAttributeViews().contains("posix");
    }

    /** Crea la carpeta y las que falten hasta ella con 0700 (sin permisos POSIX, con los de por defecto). */
    public static void crearCarpetas(Path carpeta) throws IOException {
        if (posix(carpeta)) {
            Files.createDirectories(carpeta, PosixFilePermissions.asFileAttribute(PERMISOS_CARPETA));
        } else {
            Files.createDirectories(carpeta);
        }
    }

    /**
     * Abre un archivo para escribir; si se crea, nace con 0600. Sin opciones, crea o trunca, como
     * {@link Files#newOutputStream}.
     */
    public static OutputStream escribir(Path archivo, OpenOption... opciones) throws IOException {
        Set<OpenOption> abrir = new HashSet<>();
        if (opciones.length == 0) {
            abrir.add(StandardOpenOption.CREATE);
            abrir.add(StandardOpenOption.TRUNCATE_EXISTING);
        } else {
            abrir.addAll(Arrays.asList(opciones));
        }
        abrir.add(StandardOpenOption.WRITE);
        FileAttribute<?>[] atributos = posix(archivo)
                ? new FileAttribute<?>[] {PosixFilePermissions.asFileAttribute(PERMISOS_ARCHIVO)}
                : new FileAttribute<?>[0];
        return Channels.newOutputStream(Files.newByteChannel(archivo, abrir, atributos));
    }
}
