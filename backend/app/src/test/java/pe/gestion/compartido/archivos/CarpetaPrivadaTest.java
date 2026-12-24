package pe.gestion.compartido.archivos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

import pe.gestion.compartido.archivos.CarpetaPrivada.Problema;

/** Cambio corregir-hallazgos-bajos-seguridad, tarea 8.2: carpetas y archivos solo para el usuario del servicio. */
class CarpetaPrivadaTest {

    @TempDir Path temporal;

    /** Avisos que registra {@link CarpetaPrivada} mientras corre la acción. */
    private static <T> List<String> avisos(Supplier<T> accion) {
        Logger logger = (Logger) LoggerFactory.getLogger(CarpetaPrivada.class);
        ListAppender<ILoggingEvent> eventos = new ListAppender<>();
        eventos.start();
        logger.addAppender(eventos);
        try {
            accion.get();
        } finally {
            logger.detachAppender(eventos);
        }
        return eventos.list.stream().filter(e -> e.getLevel() == Level.WARN)
                .map(ILoggingEvent::getFormattedMessage).toList();
    }

    // ---- Función pura ----

    @Test
    void carpetaPropiaCerradaNoTieneProblemas() {
        assertThat(CarpetaPrivada.problemas(false, true, PosixFilePermissions.fromString("rwx------"))).isEmpty();
    }

    @Test
    void carpetaPropiaAbiertaAOtrosSeAjusta() {
        assertThat(CarpetaPrivada.problemas(false, true, PosixFilePermissions.fromString("rwxr-xr-x")))
                .containsExactly(Problema.PERMISOS_ABIERTOS);
        assertThat(CarpetaPrivada.problemas(false, true, PosixFilePermissions.fromString("rwx---r--")))
                .containsExactly(Problema.PERMISOS_ABIERTOS);
        assertThat(CarpetaPrivada.problemas(false, true, PosixFilePermissions.fromString("rwx-w----")))
                .containsExactly(Problema.PERMISOS_ABIERTOS);
    }

    @Test
    void carpetaDeOtroUsuarioImpideArrancar() {
        assertThat(CarpetaPrivada.problemas(false, false, PosixFilePermissions.fromString("rwx------")))
                .containsExactly(Problema.OTRO_DUENO);
        assertThat(CarpetaPrivada.problemas(false, false, PosixFilePermissions.fromString("rwxr-xr-x")))
                .containsExactlyInAnyOrder(Problema.OTRO_DUENO, Problema.PERMISOS_ABIERTOS);
    }

    @Test
    void enlaceSimbolicoImpideArrancar() {
        // Dueño y permisos son los del enlace: no cuentan.
        assertThat(CarpetaPrivada.problemas(true, true, PosixFilePermissions.fromString("rwxrwxrwx")))
                .containsExactly(Problema.ENLACE);
        assertThat(CarpetaPrivada.problemas(true, false, PosixFilePermissions.fromString("rwx------")))
                .containsExactly(Problema.ENLACE);
    }

    // ---- Disco ----

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void enWindowsArrancaConAvisoYGuardaIgual() throws Exception {
        Path raiz = temporal.resolve("gestion-respaldos");
        List<String> avisos = avisos(() -> CarpetaPrivada.preparar(raiz));
        assertThat(Files.isDirectory(raiz)).isTrue();
        assertThat(avisos).singleElement().asString().contains("POSIX").contains(raiz.toString());

        // Los almacenes también arrancan y guardan sin permisos POSIX.
        AlmacenArchivosDisco archivos = new AlmacenArchivosDisco(temporal.resolve("gestion-archivos").toString());
        String ruta = archivos.guardar(UUID.randomUUID(), "fotos", "png", new byte[] {1, 2, 3});
        assertThat(archivos.abrir(ruta)).hasValueSatisfying(b -> assertThat(b).isEqualTo(new byte[] {1, 2, 3}));
        AlmacenRespaldosDisco respaldos = new AlmacenRespaldosDisco(raiz.toString());
        try (AlmacenRespaldos.Escritura w = respaldos.escribir("empresa/respaldo.resp")) {
            w.write("datos".getBytes(StandardCharsets.UTF_8));
        }
        assertThat(respaldos.existe("empresa/respaldo.resp")).isTrue();
    }

    @Test
    @EnabledOnOs({OS.LINUX, OS.MAC})
    void enPosixCreaLaCarpetaYLosArchivosSoloParaElServicio() throws Exception {
        Path raiz = temporal.resolve("nueva").resolve("gestion-respaldos");
        assertThat(avisos(() -> CarpetaPrivada.preparar(raiz))).isEmpty();
        assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(raiz))).isEqualTo("rwx------");

        Path sub = raiz.resolve("empresa").resolve("2026");
        CarpetaPrivada.crearCarpetas(sub);
        assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(sub))).isEqualTo("rwx------");
        assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(sub.getParent())))
                .isEqualTo("rwx------");
        Path archivo = sub.resolve("respaldo.resp");
        try (OutputStream out = CarpetaPrivada.escribir(archivo)) {
            out.write(1);
        }
        assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(archivo))).isEqualTo("rw-------");
    }

    @Test
    @EnabledOnOs({OS.LINUX, OS.MAC})
    void enPosixCierraLaCarpetaPropiaAbiertaConAviso() throws Exception {
        Path raiz = Files.createDirectory(temporal.resolve("abierta"));
        Files.setPosixFilePermissions(raiz, PosixFilePermissions.fromString("rwxr-xr-x"));
        List<String> avisos = avisos(() -> CarpetaPrivada.preparar(raiz));
        assertThat(avisos).singleElement().asString().contains(raiz.toString()).contains("0700");
        assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(raiz))).isEqualTo("rwx------");
    }

    @Test
    @EnabledOnOs({OS.LINUX, OS.MAC})
    void enPosixUnEnlaceImpideArrancar() throws Exception {
        Path destino = Files.createDirectory(temporal.resolve("otra"));
        Path enlace = Files.createSymbolicLink(temporal.resolve("gestion-archivos"), destino);
        assertThatThrownBy(() -> CarpetaPrivada.preparar(enlace))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(enlace.toString())
                .hasMessageContaining("enlace simbólico");
    }
}
