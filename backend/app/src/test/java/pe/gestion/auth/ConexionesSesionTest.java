package pe.gestion.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import pe.gestion.soporte.PruebaIntegracion;

/**
 * Cambio proteger-usuarios-y-roles: gestionar usuarios retiene una conexión de la empresa y pide una de control. Entrar
 * a la empresa y renovar la sesión a la vez no deben pedirlas en el orden contrario, porque se quedarían esperando
 * entre sí hasta agotar el tiempo de conexión, y el pool de control es de todas las empresas.
 */
class ConexionesSesionTest extends PruebaIntegracion {

    @Test
    void gestionarUsuariosYEntrarALaVezNoSeBloquean() throws Exception {
        EmpresaPrueba e = nuevaEmpresa();
        String cajero = post_("/api/v1/roles", e.token(), Map.of("nombre", "Cajero",
                "permisos", Set.of("VENTAS:VER"))).texto("id");
        String persona = invitarYAceptar(e.token(), Map.of("correo", "persona" + UUID.randomUUID().toString()
                .substring(0, 8) + "@empresa.test", "nombre", "Persona", "roles", Set.of(cajero))).texto("id");
        String acceso = login(e.adminCorreo(), CLAVE).texto("tokenAcceso");
        List<String> renovaciones = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            renovaciones.add(put_("/api/v1/auth/sesiones/actual/empresa", acceso, Map.of("empresaId", e.id()))
                    .texto("tokenRenovacion"));
        }

        ExecutorService hilos = Executors.newCachedThreadPool();
        List<Future<Respuesta>> futuros = new ArrayList<>();
        long inicio;
        // Se retiene el rol Administrador hasta que las desactivaciones ocupen todas las conexiones de la empresa y las
        // sesiones estén esperando: así el orden que las cruza se da siempre.
        try (Connection c = DriverManager.getConnection(urlBase(baseDe(e.id())), "postgres", "")) {
            c.setAutoCommit(false);
            c.createStatement().execute("SELECT 1 FROM rol WHERE nombre = 'Administrador' FOR UPDATE");
            for (int i = 0; i < 8; i++) {
                futuros.add(hilos.submit(() -> patch_("/api/v1/usuarios/" + persona + "/estado", e.token(),
                        Map.of("activo", false))));
            }
            TimeUnit.SECONDS.sleep(2);
            for (String renovacion : renovaciones) {
                futuros.add(hilos.submit(() -> put_("/api/v1/auth/sesiones/actual/empresa", acceso,
                        Map.of("empresaId", e.id()))));
                futuros.add(hilos.submit(() -> post_("/api/v1/auth/sesiones/renovacion", null,
                        Map.of("tokenRenovacion", renovacion))));
            }
            TimeUnit.SECONDS.sleep(2);
            assertThat(futuros).as("todas esperan").noneMatch(Future::isDone);
            c.rollback();
            inicio = System.nanoTime();
        }
        List<Respuesta> respuestas = new ArrayList<>();
        for (Future<Respuesta> f : futuros) {
            respuestas.add(f.get(120, TimeUnit.SECONDS));
        }
        hilos.shutdownNow();
        long segundos = TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - inicio);

        assertThat(respuestas).as(respuestas.toString()).allMatch(r -> r.estado() < 300);
        assertThat(segundos).as("sin esperar el tiempo máximo de conexión (30 s)").isLessThan(15);
    }
}
