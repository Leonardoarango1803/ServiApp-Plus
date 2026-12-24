package pe.gestion.plataforma.respaldos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;

import pe.gestion.compartido.archivos.AlmacenArchivos;
import pe.gestion.compartido.archivos.AlmacenRespaldos;
import pe.gestion.compartido.persistencia.AdministradorBasesDatos;
import pe.gestion.soporte.PruebaIntegracion;

/** Almacén de respaldos, preparación e intercambio de archivos de una empresa y eliminación de bases. */
@SpringBootTest
@AutoConfigureMockMvc
class AlmacenesRespaldoTest extends PruebaIntegracion {

    @Autowired AlmacenRespaldos respaldos;
    @Autowired AlmacenArchivos archivos;
    @Autowired AdministradorBasesDatos bd;

    @Test
    void escrituraAtomicaLecturaYBorrado() throws Exception {
        String carpeta = UUID.randomUUID().toString();
        String nombre = carpeta + "/" + UUID.randomUUID() + ".resp";
        try (AlmacenRespaldos.Escritura w = respaldos.escribir(nombre)) {
            w.write(new byte[] {1, 2, 3});
            assertThat(respaldos.existe(nombre)).as("no existe hasta cerrarse").isFalse();
        }
        assertThat(respaldos.existe(nombre)).isTrue();
        assertThat(respaldos.tamano(nombre)).isEqualTo(3);
        try (InputStream in = respaldos.leer(nombre)) {
            assertThat(in.readAllBytes()).containsExactly(1, 2, 3);
        }

        String descartado = carpeta + "/descartado.resp";
        AlmacenRespaldos.Escritura w = respaldos.escribir(descartado);
        w.write(new byte[] {9});
        w.descartar();
        w.close();
        assertThat(respaldos.existe(descartado)).isFalse();

        respaldos.eliminar(nombre);
        assertThat(respaldos.existe(nombre)).isFalse();
        respaldos.eliminar(nombre); // idempotente

        try (AlmacenRespaldos.Escritura otro = respaldos.escribir(carpeta + "/otro.resp")) {
            otro.write(1);
        }
        respaldos.eliminarCarpeta(carpeta);
        assertThat(respaldos.existe(carpeta + "/otro.resp")).isFalse();
    }

    @Test
    void nombresInvalidosSeRechazan() {
        for (String malo : new String[] {"../fuera.resp", "/absoluto.resp", "Mayus/x.resp", "a/../../b.resp", "a\\b.resp", ""}) {
            assertThatThrownBy(() -> respaldos.escribir(malo)).as(malo).isInstanceOf(IllegalArgumentException.class);
        }
        assertThatThrownBy(() -> respaldos.eliminarCarpeta("..")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> archivos.descartar(UUID.randomUUID(), "../x")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> archivos.prepararArchivo(UUID.randomUUID(), "prep", "../../x.png",
                new ByteArrayInputStream(new byte[0]))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> bd.eliminar("plataforma_control; DROP")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> bd.eliminar("X")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> bd.eliminar(CONTROL)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> bd.eliminar("postgres")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void preparaActivaRevierteYEliminaLosArchivosDeUnaEmpresa() {
        UUID empresa = UUID.randomUUID();
        String vigente = archivos.guardar(empresa, "productos", "png", new byte[] {1});
        String restaurado = empresa + "/productos/" + UUID.randomUUID() + ".jpg";
        archivos.prepararArchivo(empresa, "restaurando-a", restaurado, new ByteArrayInputStream(new byte[] {2, 2}));
        assertThat(archivos.listar(empresa)).containsExactly(vigente);

        archivos.activarPreparacion(empresa, "restaurando-a", "anterior-a");
        assertThat(archivos.listar(empresa)).containsExactly(restaurado);
        assertThat(archivos.tamano(restaurado)).isEqualTo(2);

        archivos.revertirActivacion(empresa, "restaurando-a", "anterior-a");
        assertThat(archivos.listar(empresa)).containsExactly(vigente);

        archivos.activarPreparacion(empresa, "restaurando-a", "anterior-a");
        archivos.descartar(empresa, "anterior-a");
        assertThat(archivos.listar(empresa)).containsExactly(restaurado);

        // Sin cambio empezado no hay nada que revertir; una empresa sin archivos también puede revertirse.
        UUID sinArchivos = UUID.randomUUID();
        assertThat(archivos.revertirActivacion(sinArchivos, "restaurando-c", "anterior-c")).isFalse();
        String nuevo = sinArchivos + "/productos/" + UUID.randomUUID() + ".png";
        archivos.prepararArchivo(sinArchivos, "restaurando-c", nuevo, new ByteArrayInputStream(new byte[] {4}));
        archivos.activarPreparacion(sinArchivos, "restaurando-c", "anterior-c");
        assertThat(archivos.listar(sinArchivos)).containsExactly(nuevo);
        assertThat(archivos.revertirActivacion(sinArchivos, "restaurando-c", "anterior-c")).isTrue();
        assertThat(archivos.listar(sinArchivos)).isEmpty();
        archivos.eliminarTodo(sinArchivos);

        archivos.prepararArchivo(empresa, "restaurando-b", restaurado, new ByteArrayInputStream(new byte[] {3}));
        archivos.eliminarTodo(empresa);
        assertThat(archivos.listar(empresa)).isEmpty();
        assertThat(archivos.abrir(restaurado)).isEmpty();
    }

    @Test
    void eliminaUnaBaseAunqueTengaConexiones() throws Exception {
        String nombre = "emp_borrar_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        bd.crearSiNoExiste(nombre);
        var c = bd.conectar(nombre);
        bd.eliminar(nombre);
        try {
            c.close(); // el servidor ya cortó la conexión
        } catch (java.sql.SQLException ignorada) {
            // esperado
        }
        assertThat(filas("postgres", "SELECT 1 FROM pg_database WHERE datname = '" + nombre + "'")).isEmpty();
        bd.eliminar(nombre); // idempotente
    }
}
