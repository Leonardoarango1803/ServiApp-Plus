package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.plataforma.sedes.SedesServicio;
import pe.gestion.soporte.PruebaIntegracion;

/**
 * Cambios de sedes vigentes al confirmarse (spec plataforma/acceso-sedes): una consulta que corre mientras se quita
 * una sede no deja guardado en memoria el acceso anterior.
 */
class CambiosSedesVigentesTest extends PruebaIntegracion {

    @Autowired
    SedesServicio sedesServicio;

    /** Transacciones de la base de la empresa (el administrador primario). */
    @Autowired
    PlatformTransactionManager transactionManager;

    @Test
    void sedeQuitadaConUnaConsultaEnCurso() throws Exception {
        EmpresaPrueba e = nuevaEmpresa();
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(), Map.of("plan", "PRO"))
                .estado()).isLessThan(300);
        String principal = principal(e);
        Respuesta sede = post_("/api/v1/sedes", e.token(), Map.of("codigo", "NORTE", "nombre", "Sede NORTE"));
        assertThat(sede.estado()).as(sede.cuerpo().toString()).isEqualTo(201);
        String norte = sede.texto("id");

        // Supervisor con todos los permisos salvo el de todas las sedes, asignado a la principal y a NORTE.
        Set<String> permisos = new HashSet<>();
        get_("/api/v1/auth/sesiones/actual", e.token()).cuerpo().path("permisos").forEach(p -> permisos.add(p.asText()));
        permisos.remove("CONFIGURACION:TODAS_LAS_SEDES");
        String rol = post_("/api/v1/roles", e.token(), Map.of("nombre", "Supervisor", "permisos", permisos)).texto("id");
        String correo = "supervisor" + e.ruc() + "@empresa.test";
        Respuesta invitado = invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", "Supervisor",
                "claveTemporal", CLAVE, "roles", Set.of(rol)));
        assertThat(invitado.estado()).as(invitado.cuerpo().toString()).isEqualTo(201);
        String id = invitado.texto("id");
        Respuesta asignada = put_("/api/v1/usuarios/" + id + "/sedes", e.token(),
                Map.of("sedeIds", List.of(principal, norte), "sedePorDefectoId", norte));
        assertThat(asignada.estado()).as(asignada.cuerpo().toString()).isEqualTo(200);
        String supervisor = tokenEmpresa(correo, CLAVE, e.id());

        String ventasNorte = "/api/v1/ventas/resumen?sedeId=" + norte;
        Respuesta antes = get_(ventasNorte, supervisor);
        assertThat(antes.estado()).as(antes.cuerpo().toString()).isEqualTo(200);

        // El administrador le quita NORTE. Antes del commit, el supervisor vuelve a listar las ventas de NORTE: esa
        // consulta lee lo confirmado (todavía con NORTE) y lo guarda en memoria.
        UUID usuario = UUID.fromString(id);
        UUID sedePrincipal = UUID.fromString(principal);
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        ExecutorService hilo = Executors.newSingleThreadExecutor();
        AtomicReference<Respuesta> enCurso = new AtomicReference<>();
        Callable<Respuesta> consulta = () -> get_(ventasNorte, supervisor);
        try {
            ContextoEmpresa.ejecutarComo(e.id(), () -> tx.executeWithoutResult(estado -> {
                sedesServicio.asignar(usuario, List.of(sedePrincipal), sedePrincipal);
                enCurso.set(esperar(hilo.submit(consulta)));
            }));
        } finally {
            hilo.shutdownNow();
        }
        assertThat(enCurso.get().estado()).as("la consulta en curso ve lo confirmado: " + enCurso.get().cuerpo())
                .isEqualTo(200);

        // Confirmado el cambio, la siguiente consulta ya no tiene NORTE.
        Respuesta despues = get_(ventasNorte, supervisor);
        assertThat(despues.estado()).as(despues.cuerpo().toString()).isEqualTo(403);
        assertThat(despues.codigo()).isEqualTo("SEDE_NO_PERMITIDA");
    }

    private String principal(EmpresaPrueba e) {
        for (JsonNode s : get_("/api/v1/sedes?todas=true", e.token()).cuerpo()) {
            if (s.path("principal").asBoolean()) return s.path("id").asText();
        }
        throw new AssertionError("Sin sede principal");
    }

    private static Respuesta esperar(Future<Respuesta> consulta) {
        try {
            return consulta.get(60, TimeUnit.SECONDS);
        } catch (Exception ex) {
            throw new IllegalStateException("La consulta en curso no terminó", ex);
        }
    }
}
