package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

/** Tareas 2.4 y 3.1: escenarios modificados y nuevos del spec plataforma/planes-modulos. */
class PlanesEdicionTest extends PruebaBackoffice {

    private static final Set<String> MODULOS = Set.of("CONFIGURACION", "INVENTARIO", "ALMACENES", "VENTAS");

    private Respuesta editar(String plan, Object precio, Set<String> modulos, Map<String, Integer> limites) {
        return put_("/api/v1/plataforma/planes/" + plan, tokenOperador(), Map.of("nombre", "Plan " + plan,
                "precio", precio, "modulos", modulos, "limites", limites));
    }

    private Respuesta sede(EmpresaPrueba e, String codigo) {
        return post_("/api/v1/sedes", e.token(), Map.of("codigo", codigo, "nombre", "Sede " + codigo));
    }

    @Test
    void limiteDeSedes() {
        String plan = planPropio(new BigDecimal("10.00"), null, Map.of("SEDES", 1));
        EmpresaPrueba e = nuevaEmpresa();
        assertThat(sede(e, "S2").estado()).isEqualTo(201);
        pagar(e.id(), plan, 10.00);
        Respuesta r = sede(e, "S3");
        assertThat(r.estado()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("LIMITE_PLAN");
        assertThat(r.texto("recurso")).isEqualTo("SEDES");
        assertThat(r.cuerpo().path("maximo").asInt()).isEqualTo(1);
        // Conserva sus dos sedes
        assertThat(get_("/api/v1/sedes", e.token()).cuerpo()).hasSize(2);
    }

    @Test
    void limiteBajadoPorDebajoDelUso() {
        String plan = planPropio(new BigDecimal("10.00"), null, Map.of("PRODUCTOS", 3));
        EmpresaPrueba e = nuevaEmpresa();
        for (int i = 0; i < 5; i++) crearProducto(e.token(), "L-" + i);
        pagar(e.id(), plan, 10.00);
        assertThat(get_("/api/v1/productos", e.token()).estado()).isEqualTo(200);
        Respuesta r = post_("/api/v1/productos", e.token(), Map.of("codigo", "L-6", "nombre", "x", "unidad", "UND",
                "costo", 1, "precio", 2));
        assertThat(r.codigo()).isEqualTo("LIMITE_PLAN");
    }

    @Test
    void editarPrecioYModulosDeUnPlan() {
        String plan = planPropio(new BigDecimal("49.90"), null, Map.of());
        EmpresaPrueba e = nuevaEmpresa();
        pagar(e.id(), plan, 49.90);
        LocalDate fin = finSuscripcion(e.id());

        Set<String> conCompras = new java.util.HashSet<>(MODULOS);
        conCompras.add("COMPRAS");
        Respuesta editado = editar(plan, 59.90, conCompras, Map.of());
        assertThat(editado.estado()).as(editado.cuerpo().toString()).isEqualTo(200);
        assertThat(editado.decimal("precio")).isEqualByComparingTo("59.90");

        // La empresa conserva su precio y sus módulos en el período vigente
        assertThat(ficha(e.id()).cuerpo().path("suscripcion").path("precio").decimalValue()).isEqualByComparingTo("49.90");
        assertThat(get_("/api/v1/plataforma/empresas/" + e.id() + "/modulos", tokenOperador()).cuerpo()
                .findValuesAsText("modulo")).doesNotContain("COMPRAS");
        // La renovación espera el precio nuevo
        Respuesta renovacion = pagar(e.id(), tokenOperador(), plan, 49.90, null, null);
        assertThat(renovacion.estado()).isEqualTo(400);
        assertThat(renovacion.cuerpo().toString()).contains("59.90");
        Respuesta ok = pagar(e.id(), plan, 59.90);
        assertThat(ok.texto("desde")).isEqualTo(fin.plusDays(1).toString());
        retrocederSuscripcion(e.id(), ChronoUnit.DAYS.between(LocalDate.now(), fin) + 1);
        vencimientos();
        assertThat(get_("/api/v1/plataforma/empresas/" + e.id() + "/modulos", tokenOperador()).cuerpo()
                .findValuesAsText("modulo")).contains("COMPRAS");

        // Una asignación nueva lo incluye de inmediato
        EmpresaPrueba f = nuevaEmpresa();
        post_("/api/v1/plataforma/empresas/" + f.id() + "/plan", tokenOperador(), Map.of("plan", plan));
        assertThat(get_("/api/v1/plataforma/empresas/" + f.id() + "/modulos", tokenOperador()).cuerpo()
                .findValuesAsText("modulo")).contains("COMPRAS");

        // Validaciones
        assertThat(editar(plan, -1, MODULOS, Map.of()).estado()).isEqualTo(400);
        assertThat(editar(plan, 10, MODULOS, Map.of("CLIENTES", 3)).estado()).isEqualTo(400);
        assertThat(editar(plan, 10, Set.of("COMPRAS"), Map.of()).codigo()).isEqualTo("DEPENDENCIA_FALTANTE");
    }

    @Test
    void planDesactivado() {
        String plan = planPropio(new BigDecimal("15.00"), null, Map.of());
        EmpresaPrueba conPlan = nuevaEmpresa();
        pagar(conPlan.id(), plan, 15.00);
        Respuesta des = patch_("/api/v1/plataforma/planes/" + plan + "/estado", tokenOperador(), Map.of("activo", false));
        assertThat(des.cuerpo().path("activo").asBoolean()).isFalse();

        EmpresaPrueba otra = empresaConPlan("PRO");
        Respuesta asignar = post_("/api/v1/plataforma/empresas/" + otra.id() + "/plan", tokenOperador(),
                Map.of("plan", plan));
        assertThat(asignar.estado()).isEqualTo(400);
        assertThat(asignar.cuerpo().path("errores").findValuesAsText("campo")).contains("plan");
        // La que ya lo tiene puede renovarlo
        assertThat(pagar(conPlan.id(), tokenOperador(), plan, 15.00, null, null).estado()).isEqualTo(201);
        // Y ya no se puede registrar una empresa nueva con él
        String ruc = nuevoRuc();
        assertThat(post_("/api/v1/plataforma/empresas", tokenOperador(), Map.of("empresa",
                solicitudRegistro(ruc, "GENERAL", "a" + ruc + "@empresa.test"), "plan", plan, "prioritaria", false))
                .estado()).isIn(400, 422);

        patch_("/api/v1/plataforma/planes/" + plan + "/estado", tokenOperador(), Map.of("activo", true));
        assertThat(post_("/api/v1/plataforma/empresas/" + otra.id() + "/plan", tokenOperador(), Map.of("plan", plan))
                .estado()).isEqualTo(200);
    }

    @Test
    void ultimoPlanDePrueba() {
        Respuesta r = patch_("/api/v1/plataforma/planes/PRUEBA/estado", tokenOperador(), Map.of("activo", false));
        assertThat(r.estado()).isEqualTo(409);
        assertThat(r.codigo()).isEqualTo("PLAN_PRUEBA_REQUERIDO");
    }
}
