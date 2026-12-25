package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

/**
 * Límites del plan con solicitudes en paralelo (spec plataforma/planes-modulos, "Creaciones en paralelo" e
 * "Invitaciones en paralelo"): con un solo lugar libre, solo una de las creaciones simultáneas pasa.
 */
class LimitesConcurrentesTest extends PruebaBackoffice {

    @Test
    void sedesEnParaleloConUnLugarLibre() throws Exception {
        EmpresaPrueba e = empresaConPlan(planPropio(new BigDecimal("50"), null, Map.of("SEDES", 3)));
        // La principal y una más: queda un lugar.
        Respuesta segunda = post_("/api/v1/sedes", e.token(), Map.of("codigo", "NORTE", "nombre", "Sede NORTE"));
        assertThat(segunda.estado()).as(segunda.cuerpo().toString()).isEqualTo(201);
        assertThat(sedesActivas(e)).isEqualTo(2);

        List<Callable<Respuesta>> tareas = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            String codigo = "PAR" + i;
            tareas.add(() -> post_("/api/v1/sedes", e.token(), Map.of("codigo", codigo, "nombre", "Sede " + codigo)));
        }
        List<Respuesta> respuestas = enParalelo(tareas);

        assertThat(respuestas).extracting(Respuesta::estado).as(cuerpos(respuestas))
                .containsExactlyInAnyOrder(201, 422, 422, 422, 422);
        assertThat(respuestas).filteredOn(r -> r.estado() == 422).extracting(Respuesta::codigo)
                .containsOnly("LIMITE_PLAN");
        assertThat(sedesActivas(e)).isEqualTo(3);
    }

    @Test
    void invitacionesEnParaleloConUnLugarLibre() throws Exception {
        EmpresaPrueba e = empresaConPlan(planPropio(new BigDecimal("50"), null, Map.of("USUARIOS", 3)));
        Set<String> roles = rolMinimo(e.token());
        // El administrador y un usuario que aceptó: queda un lugar.
        Respuesta segundo = invitarYAceptar(e.token(), Map.of("correo", correoNuevo("activo"), "nombre", "Activo",
                "roles", roles));
        assertThat(segundo.estado()).as(segundo.cuerpo().toString()).isEqualTo(201);
        assertThat(ocupados(e)).isEqualTo(2);

        List<Callable<Respuesta>> tareas = new ArrayList<>();
        for (int i = 1; i <= 4; i++) {
            String correo = correoNuevo("paralelo" + i);
            tareas.add(() -> post_("/api/v1/usuarios", e.token(), Map.of("correo", correo, "nombre", "Invitado",
                    "roles", roles)));
        }
        List<Respuesta> respuestas = enParalelo(tareas);

        assertThat(respuestas).extracting(Respuesta::estado).as(cuerpos(respuestas))
                .containsExactlyInAnyOrder(201, 422, 422, 422);
        assertThat(respuestas).filteredOn(r -> r.estado() == 422).extracting(Respuesta::codigo)
                .containsOnly("LIMITE_PLAN");
        assertThat(ocupados(e)).isEqualTo(3);
    }

    // ---------- Ayudas ----------

    /** Ejecuta las tareas a la vez: todas esperan la misma señal de salida. */
    private static List<Respuesta> enParalelo(List<Callable<Respuesta>> tareas) throws Exception {
        ExecutorService hilos = Executors.newFixedThreadPool(tareas.size());
        CountDownLatch salida = new CountDownLatch(1);
        try {
            List<Future<Respuesta>> futuros = new ArrayList<>();
            for (Callable<Respuesta> tarea : tareas) {
                Callable<Respuesta> enEspera = () -> {
                    salida.await();
                    return tarea.call();
                };
                futuros.add(hilos.submit(enEspera));
            }
            salida.countDown();
            List<Respuesta> respuestas = new ArrayList<>();
            for (Future<Respuesta> f : futuros) {
                respuestas.add(f.get(60, TimeUnit.SECONDS));
            }
            return respuestas;
        } finally {
            hilos.shutdownNow();
        }
    }

    private static String cuerpos(List<Respuesta> respuestas) {
        return respuestas.stream().map(r -> r.estado() + " " + r.cuerpo()).toList().toString();
    }

    private static String correoNuevo(String prefijo) {
        return prefijo + UUID.randomUUID().toString().substring(0, 8) + "@empresa.test";
    }

    private static long sedesActivas(EmpresaPrueba e) {
        return ((Number) filas(baseDe(e.id()), "SELECT count(*) AS n FROM sede WHERE activo").get(0).get("n"))
                .longValue();
    }

    /** Membresías que ocupan un lugar del plan: activas e invitaciones pendientes. */
    private static long ocupados(EmpresaPrueba e) {
        return ((Number) filas(CONTROL, "SELECT count(*) AS n FROM auth.membresia WHERE empresa_id = '" + e.id()
                + "' AND (activo OR pendiente)").get(0).get("n")).longValue();
    }
}
