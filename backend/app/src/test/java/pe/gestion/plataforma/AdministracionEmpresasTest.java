package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** Tareas 4.1 a 4.4: escenarios del spec plataforma/administracion-empresas. */
class AdministracionEmpresasTest extends PruebaBackoffice {

    private static final String EMPRESAS = "/api/v1/plataforma/empresas";

    private UUID registrarConNombre(String razonSocial) {
        String ruc = nuevoRuc();
        Map<String, Object> s = new HashMap<>(solicitudRegistro(ruc, "BODEGA", "admin" + ruc + "@empresa.test"));
        s.put("razonSocial", razonSocial + " " + ruc);
        UUID id = UUID.fromString(post_("/api/v1/registro", null, s).texto("empresaId"));
        aprovisionador.procesarPendientes();
        return id;
    }

    private List<String> ids(JsonNode pagina) {
        return pagina.path("contenido").findValuesAsText("id");
    }

    @Test
    void busquedaSinTildesNiMayusculas() {
        UUID a = registrarConNombre("Bodega Angel");
        UUID b = registrarConNombre("MINIMARKET ÁNGEL SAC");
        JsonNode r = get_(EMPRESAS + "?texto=ángel", tokenOperador()).cuerpo();
        assertThat(ids(r)).contains(a.toString(), b.toString());
        JsonNode fila = r.path("contenido").findParents("id").stream()
                .filter(f -> f.path("id").asText().equals(a.toString())).findFirst().orElseThrow();
        assertThat(fila.path("estado").asText()).isEqualTo("ACTIVA");
        assertThat(fila.path("plan").asText()).isEqualTo("PRUEBA");
        assertThat(fila.path("fin").asText()).isEqualTo(LocalDate.now().plusDays(30).toString());
        // Por RUC
        String ruc = ficha(b).texto("ruc");
        assertThat(ids(get_(EMPRESAS + "?texto=" + ruc, tokenOperador()).cuerpo())).containsExactly(b.toString());
    }

    @Test
    void empresasPorVencerYPaginacion() {
        EmpresaPrueba pronto = empresaConPlan("BASICO");
        terminarSuscripcion(pronto.id(), -3);
        EmpresaPrueba lejos = nuevaEmpresa();
        String hasta = LocalDate.now().plusDays(7).toString();
        JsonNode r = get_(EMPRESAS + "?estado=ACTIVA&venceHasta=" + hasta + "&tamano=100", tokenOperador()).cuerpo();
        assertThat(ids(r)).contains(pronto.id().toString()).doesNotContain(lejos.id().toString());
        for (JsonNode f : r.path("contenido")) {
            assertThat(f.path("estado").asText()).isEqualTo("ACTIVA");
            assertThat(LocalDate.parse(f.path("fin").asText())).isBeforeOrEqualTo(LocalDate.parse(hasta));
        }

        JsonNode todas = get_(EMPRESAS + "?tamano=100", tokenOperador()).cuerpo();
        long total = todas.path("total").asLong();
        assertThat(total).isGreaterThanOrEqualTo(4);
        JsonNode pagina = get_(EMPRESAS + "?pagina=1&tamano=2", tokenOperador()).cuerpo();
        assertThat(pagina.path("contenido")).hasSize(2);
        assertThat(pagina.path("total").asLong()).isEqualTo(total);
        assertThat(ids(pagina)).containsExactlyElementsOf(ids(todas).subList(2, 4));
        assertThat(get_(EMPRESAS + "?tamano=101", tokenOperador()).estado()).isEqualTo(400);
        assertThat(get_(EMPRESAS + "?estado=BORRADA", tokenOperador()).estado()).isEqualTo(400);
    }

    @Test
    void fichaCompletaYUsoFrenteALimites() {
        EmpresaPrueba e = empresaConPlan("BASICO");
        pagar(e.id(), "BASICO", 49.90);
        pagar(e.id(), "BASICO", 49.90);
        post_(EMPRESAS + "/" + e.id() + "/notas", tokenOperador(), Map.of("texto", "Primera nota"));
        post_(EMPRESAS + "/" + e.id() + "/notas", tokenOperador(), Map.of("texto", "Llamar el lunes"));
        for (String n : List.of("uno", "dos")) {
            assertThat(invitarYAceptar(e.token(), Map.of("correo", n + e.ruc() + "@empresa.test",
                    "nombre", n, "claveTemporal", CLAVE, "roles", rolMinimo(e.token()))).estado()).isEqualTo(201);
        }
        for (int i = 0; i < 12; i++) crearProducto(e.token(), "U-" + i);

        JsonNode f = ficha(e.id()).cuerpo();
        assertThat(f.path("razonSocial").asText()).isEqualTo("Empresa " + e.ruc());
        assertThat(f.path("estado").asText()).isEqualTo("ACTIVA");
        assertThat(f.path("suscripcion").path("plan").asText()).isEqualTo("BASICO");
        assertThat(f.path("suscripcion").path("ciclo").asText()).isEqualTo("MENSUAL");
        assertThat(f.path("modulos").findValuesAsText("codigo")).contains("INVENTARIO", "VENTAS");
        assertThat(f.path("pagos")).hasSize(2);
        assertThat(f.path("implementacion").path("pasos")).hasSize(7);
        assertThat(f.path("ultimaNota").path("texto").asText()).isEqualTo("Llamar el lunes");
        JsonNode uso = f.path("uso");
        assertThat(uso.path("disponible").asBoolean()).isTrue();
        assertThat(uso.path("recursos").path("USUARIOS").path("usados").asLong()).isEqualTo(3);
        assertThat(uso.path("recursos").path("USUARIOS").path("maximo").asInt()).isEqualTo(3);
        assertThat(uso.path("recursos").path("USUARIOS").path("alLimite").asBoolean()).isTrue();
        assertThat(uso.path("recursos").path("PRODUCTOS").path("usados").asLong()).isEqualTo(12);
        assertThat(uso.path("recursos").path("PRODUCTOS").path("alLimite").asBoolean()).isFalse();
        assertThat(uso.path("recursos").path("SEDES").path("maximo").asInt()).isEqualTo(2);
    }

    @Test
    void fichaConBaseNoDisponible() {
        String ruc = nuevoRuc();
        UUID id = UUID.fromString(post_("/api/v1/registro", null,
                solicitudRegistro(ruc, "BODEGA", "f" + ruc + "@empresa.test")).texto("empresaId"));
        sql("postgres", "CREATE DATABASE " + baseDe(id));
        sql(baseDe(id), "CREATE TABLE categoria (x INT)");
        aprovisionador.procesarPendientes();
        Respuesta f = ficha(id);
        assertThat(f.estado()).isEqualTo(200);
        assertThat(f.texto("estado")).isEqualTo("ERROR_APROVISIONAMIENTO");
        assertThat(f.cuerpo().path("uso").path("disponible").asBoolean()).isFalse();
        assertThat(f.cuerpo().path("uso").path("recursos").path("USUARIOS").path("usados").isValueNode()).isFalse();
    }

    @Test
    void extensionDePrueba() {
        EmpresaPrueba e = nuevaEmpresa();
        LocalDate fin = finSuscripcion(e.id());
        Respuesta r = post_(EMPRESAS + "/" + e.id() + "/extension-prueba", tokenOperador(),
                Map.of("dias", 15, "motivo", "Esperando migración de productos"));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        assertThat(finSuscripcion(e.id())).isEqualTo(fin.plusDays(15));
        JsonNode h = get_(EMPRESAS + "/" + e.id() + "/historial?tipo=PRUEBA_EXTENDIDA", tokenOperador()).cuerpo();
        assertThat(h.path("contenido").get(0).path("detalle").path("motivo").asText())
                .isEqualTo("Esperando migración de productos");

        // Tope de 60 días: ya lleva 15; con 30 + 5 llega a 50 y pide 15 más
        post_(EMPRESAS + "/" + e.id() + "/extension-prueba", tokenOperador(), Map.of("dias", 30, "motivo", "x"));
        post_(EMPRESAS + "/" + e.id() + "/extension-prueba", tokenOperador(), Map.of("dias", 5, "motivo", "x"));
        Respuesta tope = post_(EMPRESAS + "/" + e.id() + "/extension-prueba", tokenOperador(),
                Map.of("dias", 15, "motivo", "x"));
        assertThat(tope.estado()).isEqualTo(422);
        assertThat(tope.cuerpo().path("disponibles").asInt()).isEqualTo(10);

        // Reabrir una prueba vencida
        EmpresaPrueba v = nuevaEmpresa();
        terminarSuscripcion(v.id(), 5);
        vencimientos();
        assertThat(estado(v.id())).isEqualTo("VENCIDA");
        post_(EMPRESAS + "/" + v.id() + "/extension-prueba", tokenOperador(), Map.of("dias", 7, "motivo", "Reabrir"));
        assertThat(estado(v.id())).isEqualTo("ACTIVA");
        assertThat(finSuscripcion(v.id())).isEqualTo(LocalDate.now().plusDays(7));

        // Empresa con plan pagado
        EmpresaPrueba p = empresaConPlan("BASICO");
        Respuesta pagada = post_(EMPRESAS + "/" + p.id() + "/extension-prueba", tokenOperador(),
                Map.of("dias", 5, "motivo", "x"));
        assertThat(pagada.estado()).isEqualTo(409);
        assertThat(pagada.codigo()).isEqualTo("NO_ESTA_EN_PRUEBA");
    }

    @Test
    void suspensionYReactivacionConMotivo() {
        EmpresaPrueba e = nuevaEmpresa();
        Respuesta sinMotivo = post_(EMPRESAS + "/" + e.id() + "/suspension", tokenOperador(), Map.of());
        assertThat(sinMotivo.estado()).isEqualTo(400);
        assertThat(sinMotivo.cuerpo().path("errores").findValuesAsText("campo")).contains("motivo");

        assertThat(post_(EMPRESAS + "/" + e.id() + "/suspension", tokenOperador(),
                Map.of("motivo", "Uso indebido reportado")).texto("estado")).isEqualTo("SUSPENDIDA");
        Respuesta escritura = post_("/api/v1/productos", e.token(), Map.of("codigo", "S-1", "nombre", "x",
                "unidad", "UND", "costo", 1, "precio", 2));
        assertThat(escritura.codigo()).isEqualTo("EMPRESA_SUSPENDIDA");
        JsonNode h = get_(EMPRESAS + "/" + e.id() + "/historial?tipo=ESTADO", tokenOperador()).cuerpo();
        JsonNode ev = h.path("contenido").get(0);
        assertThat(ev.path("detalle").path("de").asText()).isEqualTo("ACTIVA");
        assertThat(ev.path("detalle").path("a").asText()).isEqualTo("SUSPENDIDA");
        assertThat(ev.path("detalle").path("motivo").asText()).isEqualTo("Uso indebido reportado");
        assertThat(ev.path("operadorId").isNull()).isFalse();

        // Reactivar con período vigente
        assertThat(post_(EMPRESAS + "/" + e.id() + "/reactivacion", tokenOperador(),
                Map.of("motivo", "Aclarado")).texto("estado")).isEqualTo("ACTIVA");

        // Reactivar con período terminado: queda VENCIDA
        post_(EMPRESAS + "/" + e.id() + "/suspension", tokenOperador(), Map.of("motivo", "Otra vez"));
        terminarSuscripcion(e.id(), 1);
        assertThat(post_(EMPRESAS + "/" + e.id() + "/reactivacion", tokenOperador(),
                Map.of("motivo", "Aclarado")).texto("estado")).isEqualTo("VENCIDA");
        assertThat(post_(EMPRESAS + "/" + e.id() + "/reactivacion", tokenOperador(),
                Map.of("motivo", "x")).codigo()).isEqualTo("NO_SUSPENDIDA");
    }

    @Test
    void notasInternas() {
        OperadorPrueba ventas = operador("VENTAS");
        OperadorPrueba soporte = operador("SOPORTE");
        EmpresaPrueba e = nuevaEmpresa();
        post_(EMPRESAS + "/" + e.id() + "/notas", soporte.token(), Map.of("texto", "Nota anterior"));
        Respuesta nota = post_(EMPRESAS + "/" + e.id() + "/notas", ventas.token(),
                Map.of("texto", "Llamar el lunes para renovar anual"));
        assertThat(nota.estado()).isEqualTo(201);
        JsonNode primera = get_(EMPRESAS + "/" + e.id() + "/notas", soporte.token()).cuerpo().get(0);
        assertThat(primera.path("texto").asText()).isEqualTo("Llamar el lunes para renovar anual");
        assertThat(primera.path("autorId").asText()).isEqualTo(ventas.id().toString());
        assertThat(primera.path("creadoEn").isNull()).isFalse();

        Respuesta ajena = delete_(EMPRESAS + "/" + e.id() + "/notas/" + nota.id(), soporte.token());
        assertThat(ajena.estado()).isEqualTo(403);
        assertThat(delete_(EMPRESAS + "/" + e.id() + "/notas/" + nota.id(), tokenOperador()).estado()).isEqualTo(204);
        assertThat(post_(EMPRESAS + "/" + e.id() + "/notas", ventas.token(), Map.of("texto", " ")).estado())
                .isEqualTo(400);
    }

    @Test
    void historialDeLaEmpresa() {
        EmpresaPrueba e = empresaConPlan("BASICO");
        post_(EMPRESAS + "/" + e.id() + "/modulos", tokenOperador(), Map.of("modulo", "PERSONAL"));
        JsonNode h = get_(EMPRESAS + "/" + e.id() + "/historial", tokenOperador()).cuerpo();
        assertThat(h.path("contenido").findValuesAsText("tipo")).contains("REGISTRO", "ACTIVACION", "MODULO");
        assertThat(get_(EMPRESAS + "/" + e.id() + "/historial?tipo=OTRO", tokenOperador()).estado()).isEqualTo(400);
    }
}
