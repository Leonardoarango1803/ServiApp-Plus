package pe.gestion.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;

import pe.gestion.soporte.PruebaIntegracion;

/** Cambio corregir-hallazgos-altos-seguridad, grupo 2: el registro público comparte el bloqueo del login. */
class BloqueoRegistroTest extends PruebaIntegracion {

    private Map<String, Object> registro(String correo, String clave) {
        String ruc = nuevoRuc();
        return Map.of("ruc", ruc, "razonSocial", "Empresa " + ruc, "rubro", "GENERAL",
                "correoContacto", "contacto" + ruc + "@empresa.test",
                "administrador", Map.of("correo", correo, "nombre", "Admin", "clave", clave), "captchaToken", "ok");
    }

    private long empresasDe(String correo) {
        return (long) filas(CONTROL, "SELECT count(*) AS n FROM plataforma.trabajo_aprovisionamiento t "
                + "JOIN auth.usuario u ON u.id = t.administrador WHERE lower(u.correo) = lower('" + correo + "')")
                .get(0).get("n");
    }

    @Test
    void registroConClaveEquivocadaBloqueaLaCuenta() {
        EmpresaPrueba e = nuevaEmpresa();
        long antes = empresasDe(e.adminCorreo());
        for (int i = 0; i < 5; i++) {
            Respuesta r = post_("/api/v1/registro", null, registro(e.adminCorreo(), "ClaveIncorrecta" + i));
            assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(409);
        }
        Respuesta sexto = post_("/api/v1/registro", null, registro(e.adminCorreo(), CLAVE));
        assertThat(sexto.estado()).as(sexto.cuerpo().toString()).isEqualTo(423);
        assertThat(sexto.texto("codigo")).isEqualTo("CUENTA_BLOQUEADA");
        // El inicio de sesión no revela el bloqueo: responde el 401 genérico aun con la clave correcta.
        assertThat(login(e.adminCorreo(), CLAVE).estado()).isEqualTo(401);
        assertThat(empresasDe(e.adminCorreo())).isEqualTo(antes);
    }

    @Test
    void registroConClaveCorrectaReiniciaElContador() {
        EmpresaPrueba e = nuevaEmpresa();
        for (int i = 0; i < 4; i++) {
            assertThat(post_("/api/v1/registro", null, registro(e.adminCorreo(), "Mala" + i + "xxxxx")).estado())
                    .isEqualTo(409);
        }
        Respuesta ok = post_("/api/v1/registro", null, registro(e.adminCorreo(), CLAVE));
        assertThat(ok.estado()).as(ok.cuerpo().toString()).isEqualTo(202);
        // Tras el reinicio, cuatro fallos más no bloquean.
        for (int i = 0; i < 4; i++) {
            assertThat(login(e.adminCorreo(), "Mala" + i + "yyyyy").estado()).isEqualTo(401);
        }
        assertThat(login(e.adminCorreo(), CLAVE).estado()).isEqualTo(200);
    }

    @Test
    void intentosEnParaleloBloqueanLaCuenta() throws Exception {
        EmpresaPrueba e = nuevaEmpresa();
        ExecutorService hilos = Executors.newFixedThreadPool(10);
        try {
            List<Callable<Integer>> tareas = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                String clave = "Paralela" + i + "xx";
                tareas.add(() -> login(e.adminCorreo(), clave).estado());
            }
            for (Future<Integer> f : hilos.invokeAll(tareas)) {
                assertThat(f.get()).isEqualTo(401);
            }
        } finally {
            hilos.shutdown();
        }
        assertThat(login(e.adminCorreo(), CLAVE).estado()).isEqualTo(401);
    }
}
