package pe.gestion.planilla;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Cambio limitar-personal-por-sede (issue #14): un usuario limitado a NORTE no ve ni cambia empleados, horarios,
 * asistencia ni planilla de CENTRO.
 */
class PersonalPorSedeTest extends PruebaPlanilla {

    private static final String EMPLEADOS = "/api/v1/personal/empleados/";
    private static final String P = "/api/v1/planillas";

    private String centro;
    private String norte;
    private String puesto;
    private String turno;
    private String deCentro;
    private String deNorte;
    private String delNorte;

    // ---------- Preparación ----------

    private JsonNode ok(Respuesta r) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isBetween(200, 299);
        return r.cuerpo();
    }

    private String crear(String url, Map<String, ?> cuerpo) {
        return ok(post_(url, e.token(), cuerpo)).path("id").asText();
    }

    /** Usuario con todos los permisos del administrador salvo CONFIGURACION:TODAS_LAS_SEDES, en las sedes dadas. */
    private String usuarioDe(String nombre, String... sedes) {
        Set<String> permisos = new HashSet<>();
        get_("/api/v1/auth/sesiones/actual", e.token()).cuerpo().path("permisos").forEach(p -> permisos.add(p.asText()));
        permisos.remove("CONFIGURACION:TODAS_LAS_SEDES");
        String rol = crear("/api/v1/roles", Map.of("nombre", "Rol " + nombre, "permisos", permisos));
        String correo = nombre + e.ruc() + "@empresa.test";
        Respuesta inv = invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", nombre, "claveTemporal", CLAVE,
                "roles", Set.of(rol)));
        ok(inv);
        ok(put_("/api/v1/usuarios/" + inv.texto("id") + "/sedes", e.token(),
                Map.of("sedeIds", List.of(sedes), "sedePorDefectoId", sedes[0])));
        return tokenEmpresa(correo, CLAVE, e.id());
    }

    /** Empleado que cobra a diario 100.00, con ingreso hace una semana y pagos desde hoy. */
    private String diario(String nombre, String sede) {
        return ok(altaEmpleado(nombre, puesto, hoy().minusDays(7), Map.of("modalidad", "POR_DIA", "tarifaCompleto", 100,
                "frecuenciaPago", "DIARIA", "inicioPagos", hoy().toString()), Map.of("sedeId", sede)))
                .path("id").asText();
    }

    private String periodoDeHoy(String empleado) {
        marcarOk(empleado, hoy(), "COMPLETO");
        return ok(post_(P + "/periodos", e.token(), Map.of("empleadoId", empleado))).get(0).path("id").asText();
    }

    private Respuesta pagar(String token, String clave, String... periodos) {
        var peticion = MockMvcRequestBuilders.post(P + "/pagos");
        if (clave != null) peticion.header("Idempotency-Key", clave);
        return ejecutar(peticion, token, Map.of("periodos", List.of(periodos), "origen", "EXTERNO", "medio", "YAPE"));
    }

    private JsonNode periodo(String id) {
        return ok(get_(P + "/periodos/" + id, e.token()));
    }

    private JsonNode ficha(String id) {
        return ok(get_(EMPLEADOS + id, e.token()));
    }

    /** La edición completa de un empleado, con los cambios indicados sobre su ficha. */
    private Map<String, Object> edicion(String id, Map<String, Object> cambios) {
        JsonNode f = ficha(id);
        Map<String, Object> m = new HashMap<>();
        for (String c : List.of("tipoDocumento", "numeroDocumento", "nombres", "apellidos", "fechaIngreso", "puestoId",
                "sedeId")) {
            m.put(c, f.path(c).asText());
        }
        m.putAll(cambios);
        return m;
    }

    private static void exigirTodas(int estado, String codigo, Map<String, Supplier<Respuesta>> casos) {
        List<String> fallas = new ArrayList<>();
        casos.forEach((nombre, caso) -> {
            Respuesta r = caso.get();
            if (r.estado() != estado || codigo != null && !codigo.equals(r.codigo())) {
                fallas.add(nombre + ": " + r.estado() + " " + r.cuerpo());
            }
        });
        assertThat(fallas).isEmpty();
    }

    private static void prohibidas(Map<String, Supplier<Respuesta>> casos) {
        exigirTodas(403, "SEDE_NO_PERMITIDA", casos);
    }

    @BeforeEach
    void prepararSedes() {
        ok(post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(), Map.of("plan", "PRO")));
        for (JsonNode s : get_("/api/v1/sedes?todas=true", e.token()).cuerpo()) {
            if (s.path("principal").asBoolean()) centro = s.path("id").asText();
        }
        norte = crear("/api/v1/sedes", Map.of("codigo", "NORTE", "nombre", "Norte"));
        puesto = puesto("Ayudante", "DIARIA", 100);
        turno = crear("/api/v1/personal/turnos", Map.of("nombre", "Mañana", "horaInicio", "08:00", "horaFin", "16:00"));
        deCentro = diario("Brígida", centro);
        deNorte = diario("Leonardo", norte);
        delNorte = usuarioDe("norte", norte);
    }

    // ---------- Personal ----------

    @Test
    void lecturasDeUnEmpleadoDeOtraSedeDan404() {
        Map<String, Supplier<Respuesta>> casos = new LinkedHashMap<>();
        for (String ruta : List.of("", "/condiciones-pago", "/cargos", "/adelantos")) {
            casos.put("empleado" + ruta, () -> get_(EMPLEADOS + deCentro + ruta, delNorte));
            ok(get_(EMPLEADOS + deNorte + ruta, delNorte));
            ok(get_(EMPLEADOS + deCentro + ruta, e.token()));
        }
        String horario = "/api/v1/personal/horarios?desde=" + hoy() + "&hasta=" + hoy() + "&empleadoId=";
        casos.put("horario", () -> get_(horario + deCentro, delNorte));
        ok(get_(horario + deNorte, delNorte));
        casos.put("historial de pagos", () -> get_(P + "/empleados/" + deCentro + "/pagos", delNorte));
        ok(get_(P + "/empleados/" + deNorte + "/pagos", delNorte));
        exigirTodas(404, null, casos);
    }

    @Test
    void escriturasSobreUnEmpleadoDeOtraSedeDan403YNoGuardanNada() {
        LocalDate manana = hoy().plusDays(1);
        Map<String, Object> asignacion = Map.of("empleadoId", deCentro, "turnoId", turno, "fechas",
                List.of(manana.toString()));
        String horario = ok(post_("/api/v1/personal/horarios", e.token(), asignacion)).get(0).path("horarioId").asText();
        JsonNode antes = ficha(deCentro);
        JsonNode condiciones = ok(get_(EMPLEADOS + deCentro + "/condiciones-pago", e.token()));

        Map<String, Supplier<Respuesta>> casos = new LinkedHashMap<>();
        casos.put("editar", () -> put_(EMPLEADOS + deCentro, delNorte, edicion(deCentro, Map.of("nombres", "Otra"))));
        casos.put("traer a mi sede", () -> put_(EMPLEADOS + deCentro, delNorte, edicion(deCentro, Map.of("sedeId", norte))));
        casos.put("mandar a otra sede", () -> put_(EMPLEADOS + deNorte, delNorte, edicion(deNorte, Map.of("sedeId", centro))));
        casos.put("cesar", () -> post_(EMPLEADOS + deCentro + "/cese", delNorte, Map.of("motivo", "Renuncia")));
        casos.put("condiciones", () -> put_(EMPLEADOS + deCentro + "/condiciones-pago", delNorte,
                Map.of("modalidad", "POR_DIA", "tarifaCompleto", 500)));
        casos.put("programar", () -> post_("/api/v1/personal/horarios", delNorte, Map.of("empleadoId", deCentro,
                "turnoId", turno, "fechas", List.of(manana.plusDays(1).toString()))));
        casos.put("quitar horario", () -> delete_("/api/v1/personal/horarios/" + horario, delNorte));
        prohibidas(casos);

        assertThat(ficha(deCentro)).isEqualTo(antes);
        assertThat(ficha(deNorte).path("sedeId").asText()).isEqualTo(norte);
        assertThat(ok(get_(EMPLEADOS + deCentro + "/condiciones-pago", e.token()))).isEqualTo(condiciones);
        JsonNode dias = ok(get_("/api/v1/personal/horarios?empleadoId=" + deCentro + "&desde=" + manana + "&hasta="
                + manana.plusDays(5), e.token())).path("dias");
        assertThat(dias).hasSize(1);
        assertThat(dias.get(0).path("asignaciones").get(0).path("horarioId").asText()).isEqualTo(horario);

        // En su sede sí puede
        ok(put_(EMPLEADOS + deNorte, delNorte, edicion(deNorte, Map.of("nombres", "Leo"))));
        ok(put_(EMPLEADOS + deNorte + "/condiciones-pago", delNorte, Map.of("modalidad", "POR_DIA", "tarifaCompleto", 120)));
        ok(post_(EMPLEADOS + deNorte + "/cese", delNorte, Map.of("motivo", "Renuncia")));
    }

    @Test
    void elEstadoDeUnEmpleadoAjenoNoSeRevela() {
        ok(post_(EMPLEADOS + deCentro + "/cese", e.token(), Map.of("motivo", "Renuncia")));
        prohibidas(Map.of(
                "cesar", () -> post_(EMPLEADOS + deCentro + "/cese", delNorte, Map.of("motivo", "Renuncia")),
                "editar", () -> put_(EMPLEADOS + deCentro, delNorte, edicion(deCentro, Map.of())),
                "condiciones", () -> put_(EMPLEADOS + deCentro + "/condiciones-pago", delNorte, Map.of()),
                "programar", () -> post_("/api/v1/personal/horarios", delNorte, Map.of("empleadoId", deCentro, "turnoId",
                        turno, "fechas", List.of(hoy().toString())))));
    }

    @Test
    void ceseEnUnaSedeCerrada() {
        String deAmbas = usuarioDe("ambas", centro, norte);
        ok(patch_("/api/v1/sedes/" + norte + "/estado", e.token(), Map.of("activo", false)));
        prohibidas(Map.of("cesar", () -> post_(EMPLEADOS + deNorte + "/cese", deAmbas, Map.of("motivo", "Cierre"))));
        ok(put_(EMPLEADOS + deNorte, e.token(), edicion(deNorte, Map.of("telefono", "999888777"))));

        ok(post_(EMPLEADOS + deNorte + "/cese", e.token(), Map.of("motivo", "Cierre")));
        marcarOk(deNorte, hoy(), "COMPLETO");
        String liquidacion = ok(post_(P + "/liquidaciones", e.token(), Map.of("empleadoId", deNorte))).path("id").asText();
        ok(pagar(e.token(), null, liquidacion));
        assertThat(periodo(liquidacion).path("estado").asText()).isEqualTo("PAGADO");
    }

    @Test
    void losConflictosNoNombranAEmpleadosDeOtraSede() {
        String dniCentro = ficha(deCentro).path("numeroDocumento").asText();
        Map<String, Object> alta = Map.of("tipoDocumento", "DNI", "numeroDocumento", dniCentro, "nombres", "Otra",
                "apellidos", "Persona", "puestoId", puesto, "sedeId", norte);
        Respuesta ajeno = post_("/api/v1/personal/empleados", delNorte, alta);
        assertThat(ajeno.estado()).isEqualTo(409);
        assertThat(ajeno.cuerpo().toString()).contains("otra sede").doesNotContain(deCentro, "Brígida");
        assertThat(post_("/api/v1/personal/empleados", e.token(), alta).cuerpo().toString()).contains(deCentro);

        String rol = crear("/api/v1/roles", Map.of("nombre", "Simple", "permisos", Set.of("VENTAS:VER")));
        String usuario = ok(invitarYAceptar(e.token(), Map.of("correo", "b" + e.ruc() + "@empresa.test", "nombre", "B",
                "claveTemporal", CLAVE, "roles", Set.of(rol)))).path("id").asText();
        ok(put_(EMPLEADOS + deCentro, e.token(), edicion(deCentro, Map.of("usuarioId", usuario))));
        Respuesta vinculo = put_(EMPLEADOS + deNorte, delNorte, edicion(deNorte, Map.of("usuarioId", usuario)));
        assertThat(vinculo.estado()).isEqualTo(409);
        assertThat(vinculo.cuerpo().toString()).contains("otra sede").doesNotContain("Brígida", deCentro);
    }

    @Test
    void puestosYTurnosSoloConTodasLasSedes() {
        String url = "/api/v1/personal/puestos";
        JsonNode antes = ok(get_(url, e.token()));
        prohibidas(Map.of(
                "crear puesto", () -> post_(url, delNorte, Map.of("nombre", "Jefe", "tipoRemuneracion", "MENSUAL",
                        "montoBase", 1, "vigenteDesde", "2026-01-01")),
                "editar puesto", () -> put_(url + "/" + puesto, delNorte, Map.of("nombre", "Otro")),
                "sueldo base", () -> post_(url + "/" + puesto + "/remuneraciones", delNorte, Map.of("monto", 900)),
                "crear turno", () -> post_("/api/v1/personal/turnos", delNorte, Map.of("nombre", "Tarde", "horaInicio",
                        "14:00", "horaFin", "20:00"))));
        assertThat(ok(get_(url, delNorte))).isEqualTo(antes);
        assertThat(ok(get_("/api/v1/personal/turnos", delNorte))).hasSize(1);
        ok(post_(url + "/" + puesto + "/remuneraciones", e.token(), Map.of("monto", 110)));
        // Los usa en su sede
        ok(post_("/api/v1/personal/horarios", delNorte, Map.of("empleadoId", deNorte, "turnoId", turno, "fechas",
                List.of(hoy().toString()))));
    }

    // ---------- Asistencia ----------

    @Test
    void asistenciaDeOtraSede() {
        marcarOk(deCentro, hoy().minusDays(7), "COMPLETO");
        LocalDate marcado = hoy().minusDays(7);
        LocalDate libre = hoy().minusDays(6);
        ok(post_("/api/v1/personal/horarios", e.token(), Map.of("empleadoId", deCentro, "turnoId", turno, "fechas",
                List.of(libre.toString()))));
        String dias = "/api/v1/asistencia/empleados/" + deCentro + "/dias/";
        prohibidas(Map.of(
                "marcar", () -> put_(dias + libre, delNorte, Map.of("marca", "COMPLETO")),
                "borrar", () -> delete_(dias + marcado, delNorte),
                "proponer", () -> post_("/api/v1/asistencia/propuesta", delNorte, Map.of("empleadoId", deCentro, "desde",
                        libre.toString(), "hasta", hoy().toString())),
                "atender", () -> post_("/api/v1/asistencia/alertas/atencion", delNorte, Map.of("empleadoId", deCentro,
                        "desde", libre.toString(), "nota", "Avisó"))));
        JsonNode fila = null;
        for (JsonNode f : ok(get_("/api/v1/asistencia/grilla?sedeId=" + centro + "&desde=" + marcado + "&hasta=" + libre,
                e.token())).path("empleados")) {
            if (f.path("empleadoId").asText().equals(deCentro)) fila = f;
        }
        assertThat(fila.path("dias").findValuesAsText("marca")).containsExactly("COMPLETO", "SIN_MARCAR");
        ok(put_("/api/v1/asistencia/empleados/" + deNorte + "/dias/" + hoy(), delNorte, Map.of("marca", "COMPLETO")));
    }

    // ---------- Planilla ----------

    @Test
    void periodosDeOtraSede() {
        String id = periodoDeHoy(deCentro);
        String url = P + "/periodos/" + id;
        JsonNode bono = ok(post_(url + "/conceptos", e.token(), Map.of("tipo", "BONO", "descripcion", "Extra", "monto", 5)));
        String concepto = bono.path("conceptos").get(0).path("id").asText();
        JsonNode antes = periodo(id);

        exigirTodas(404, null, Map.of("periodo", () -> get_(url, delNorte), "boleta", () -> get_(url + "/boleta", delNorte)));
        Map<String, Supplier<Respuesta>> casos = new LinkedHashMap<>();
        casos.put("recalcular", () -> post_(url + "/recalculo", delNorte, Map.of()));
        casos.put("editar", () -> patch_(url, delNorte, Map.of("descuentoCargos", 0)));
        casos.put("agregar concepto", () -> post_(url + "/conceptos", delNorte, Map.of("tipo", "BONO", "descripcion", "X",
                "monto", 900)));
        casos.put("editar concepto", () -> put_(url + "/conceptos/" + concepto, delNorte, Map.of("tipo", "BONO",
                "descripcion", "X", "monto", 900)));
        casos.put("quitar concepto", () -> delete_(url + "/conceptos/" + concepto, delNorte));
        casos.put("confirmar", () -> post_(url + "/confirmacion", delNorte, Map.of()));
        casos.put("anular", () -> post_(url + "/anulacion", delNorte, Map.of("motivo", "Error")));
        casos.put("eliminar", () -> delete_(url, delNorte));
        casos.put("generar", () -> post_(P + "/periodos", delNorte, Map.of("empleadoId", deCentro)));
        prohibidas(casos);
        assertThat(periodo(id)).isEqualTo(antes);

        String propio = periodoDeHoy(deNorte);
        ok(get_(P + "/periodos/" + propio + "/boleta", delNorte));
        ok(post_(P + "/periodos/" + propio + "/recalculo", delNorte, Map.of()));
    }

    @Test
    void liquidacionDeOtraSede() {
        ok(post_(EMPLEADOS + deCentro + "/cese", e.token(), Map.of("motivo", "Renuncia")));
        prohibidas(Map.of("liquidar", () -> post_(P + "/liquidaciones", delNorte, Map.of("empleadoId", deCentro))));
        assertThat(ok(get_(P + "/periodos?empleadoId=" + deCentro, e.token()))).isEmpty();
    }

    @Test
    void pagosDeOtraSede() {
        String c = periodoDeHoy(deCentro);
        String n = periodoDeHoy(deNorte);
        prohibidas(Map.of("los dos", () -> pagar(delNorte, null, n, c), "al revés", () -> pagar(delNorte, null, c, n)));
        assertThat(periodo(c).path("estado").asText()).isEqualTo("BORRADOR");
        assertThat(periodo(n).path("estado").asText()).isEqualTo("BORRADOR");

        String pago = ok(pagar(e.token(), "clave-1", c, n)).path("pagos").get(0).path("id").asText();
        prohibidas(Map.of("repetir", () -> pagar(delNorte, "clave-1", n),
                "anular pago", () -> post_(P + "/pagos/" + pago + "/anulacion", delNorte, Map.of("motivo", "Error"))));
        assertThat(periodo(c).path("estado").asText()).isEqualTo("PAGADO");
        assertThat(ok(pagar(e.token(), "clave-1", c, n)).path("repetido").asBoolean()).isTrue();
    }

    @Test
    void historialDeUnEmpleadoQueCambioDeSede() {
        ok(put_(EMPLEADOS + deCentro + "/condiciones-pago", e.token(), Map.of("inicioPagos", hoy().minusDays(1).toString())));
        marcarOk(deCentro, hoy().minusDays(1), "COMPLETO");
        String viejo = ok(post_(P + "/periodos", e.token(), Map.of("empleadoId", deCentro))).get(0).path("id").asText();
        ok(pagar(e.token(), null, viejo));
        ok(put_(EMPLEADOS + deCentro, e.token(), edicion(deCentro, Map.of("sedeId", norte))));
        String nuevo = periodoDeHoy(deCentro);
        ok(pagar(delNorte, null, nuevo));

        JsonNode suyo = ok(get_(P + "/empleados/" + deCentro + "/pagos", delNorte));
        assertThat(suyo.findValuesAsText("periodoId")).containsExactly(nuevo);
        assertThat(suyo.get(0).path("monto").decimalValue()).isEqualByComparingTo(new BigDecimal("100"));
        assertThat(ok(get_(P + "/empleados/" + deCentro + "/pagos", e.token()))).hasSize(2);
        // El periodo conserva la sede donde se generó
        assertThat(get_(P + "/periodos/" + viejo, delNorte).estado()).isEqualTo(404);
    }

    // ---------- Mudanzas ----------

    @Test
    void mudarExigeTenerLasDosSedes() {
        String deAmbas = usuarioDe("ambas", norte, centro);
        ok(put_(EMPLEADOS + deCentro, deAmbas, edicion(deCentro, Map.of("sedeId", norte))));
        assertThat(ficha(deCentro).path("sedeId").asText()).isEqualTo(norte);
        // Editar sin indicar la sede no lo muda a la sede por defecto de quien edita (CENTRO, la del administrador).
        Map<String, Object> sinSede = edicion(deCentro, Map.of("nombres", "Brígida Ana"));
        sinSede.remove("sedeId");
        ok(put_(EMPLEADOS + deCentro, e.token(), sinSede));
        assertThat(ficha(deCentro).path("sedeId").asText()).isEqualTo(norte);
        assertThat(ficha(deCentro).path("nombres").asText()).isEqualTo("Brígida Ana");
    }

    @Test
    void unaMudanzaSimultaneaNoSePierde() throws Exception {
        Map<String, Supplier<Respuesta>> casos = new LinkedHashMap<>();
        Map<String, Object> datos = edicion(deNorte, Map.of("nombres", "Leo"));
        casos.put("editar", () -> put_(EMPLEADOS + deNorte, delNorte, datos));
        casos.put("cesar", () -> post_(EMPLEADOS + deNorte + "/cese", delNorte, Map.of("motivo", "Renuncia")));
        casos.put("condiciones", () -> put_(EMPLEADOS + deNorte + "/condiciones-pago", delNorte,
                Map.of("frecuenciaPago", "DIARIA")));
        for (var caso : casos.entrySet()) {
            sql(baseDe(e.id()), "UPDATE empleado SET sede_id = '" + norte + "' WHERE id = '" + deNorte + "'");
            try (Connection otra = DriverManager.getConnection(urlBase(baseDe(e.id())), "postgres", "");
                 Statement st = otra.createStatement()) {
                // Otra persona lo muda a CENTRO y aún no confirma: la solicitud debe esperar y ver la sede nueva.
                otra.setAutoCommit(false);
                st.execute("UPDATE empleado SET sede_id = '" + centro + "' WHERE id = '" + deNorte + "'");
                CompletableFuture<Respuesta> r = CompletableFuture.supplyAsync(caso.getValue());
                Thread.sleep(1500);
                assertThat(r.isDone()).as(caso.getKey() + " espera").isFalse();
                otra.commit();
                Respuesta fin = r.get(30, TimeUnit.SECONDS);
                assertThat(fin.codigo()).as(caso.getKey() + " " + fin.cuerpo()).isEqualTo("SEDE_NO_PERMITIDA");
            }
            assertThat(ficha(deNorte).path("sedeId").asText()).as(caso.getKey()).isEqualTo(centro);
        }
        assertThat(ficha(deNorte).path("estado").asText()).isEqualTo("ACTIVO");
    }

    @Test
    void elLoteOmiteAQuienSeMudaMientrasTanto() throws Exception {
        marcarOk(deNorte, hoy(), "COMPLETO");
        try (Connection otra = DriverManager.getConnection(urlBase(baseDe(e.id())), "postgres", "");
             Statement st = otra.createStatement()) {
            otra.setAutoCommit(false);
            st.execute("UPDATE empleado SET sede_id = '" + centro + "' WHERE id = '" + deNorte + "'");
            CompletableFuture<Respuesta> r = CompletableFuture.supplyAsync(
                    () -> post_(P + "/periodos", delNorte, Map.of("sedeId", norte)));
            Thread.sleep(1500);
            assertThat(r.isDone()).isFalse();
            otra.commit();
            assertThat(ok(r.get(30, TimeUnit.SECONDS))).isEmpty();
        }
        assertThat(ok(get_(P + "/periodos?empleadoId=" + deNorte, e.token()))).isEmpty();
    }

    @Test
    void elBorradorDeLaSedeAnteriorNoDetallaLosCargos() {
        String delCentro = usuarioDe("centro", centro);
        String id = periodoDeHoy(deCentro);
        ok(put_(EMPLEADOS + deCentro, e.token(), edicion(deCentro, Map.of("sedeId", norte))));
        modoVentas("REPORTE_DIARIO");
        ok(post_("/api/v1/ventas/consumos-personal", e.token(), Map.of("empleadoId", deCentro, "monto", 25,
                "descripcion", "Almuerzo en Norte", "sedeId", norte)));
        JsonNode p = ok(post_(P + "/periodos/" + id + "/recalculo", delCentro, Map.of()));
        assertThat(p.path("cargos")).isEmpty();
        assertThat(p.path("cargosPendientes").decimalValue()).isEqualByComparingTo("25");
        assertThat(ok(get_(P + "/periodos/" + id + "/boleta", delCentro)).toString()).doesNotContain("Almuerzo");
        assertThat(ok(get_(P + "/periodos?sedeId=" + centro, delCentro)).toString()).doesNotContain("Almuerzo");
        assertThat(periodo(id).path("cargos")).hasSize(1);

        // Tampoco aparece al confirmarlo ni al pagarlo, pero el descuento sí cuenta.
        JsonNode confirmado = ok(post_(P + "/periodos/" + id + "/confirmacion", delCentro, Map.of()));
        assertThat(confirmado.path("cargos")).isEmpty();
        assertThat(confirmado.path("descuentoCargos").decimalValue()).isEqualByComparingTo("25");
        assertThat(ok(pagar(delCentro, null, id)).toString()).doesNotContain("Almuerzo");
        assertThat(ok(get_(P + "/periodos/" + id + "/boleta", delCentro)).toString()).doesNotContain("Almuerzo");
        assertThat(periodo(id).path("cargos")).hasSize(1);
    }

    @Test
    void unRechazoNoSacaDineroNiQuitaElAcceso() {
        ok(post_("/api/v1/fondo-guardado/entradas", e.token(), Map.of("categoria", "APORTE_DUENO", "monto", 500,
                "motivo", "Aporte", "sedeId", norte)));
        String c = periodoDeHoy(deCentro);
        String n = periodoDeHoy(deNorte);
        String fondo = "/api/v1/fondo-guardado?sedeId=" + norte;
        JsonNode antes = ok(get_(fondo, e.token()));
        prohibidas(Map.of("pagar", () -> post_(P + "/pagos", delNorte, Map.of("periodos", List.of(n, c), "origen",
                "FONDO"))));
        assertThat(ok(get_(fondo, e.token()))).isEqualTo(antes);

        String rol = crear("/api/v1/roles", Map.of("nombre", "Vendedora", "permisos", Set.of("VENTAS:VER")));
        String correo = "v" + e.ruc() + "@empresa.test";
        String usuario = ok(invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", "V", "claveTemporal", CLAVE,
                "roles", Set.of(rol)))).path("id").asText();
        ok(put_(EMPLEADOS + deCentro, e.token(), edicion(deCentro, Map.of("usuarioId", usuario))));
        prohibidas(Map.of("cesar", () -> post_(EMPLEADOS + deCentro + "/cese", delNorte, Map.of("motivo", "Renuncia"))));
        assertThat(tokenEmpresa(correo, CLAVE, e.id())).isNotBlank();
    }
}
