package pe.gestion.personal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.soporte.PruebaIntegracion;

/** Tareas 12.x: escenarios del spec tienda/personal. */
class PersonalTest extends PruebaIntegracion {

    EmpresaPrueba e;
    String cajero;

    @BeforeEach
    void preparar() {
        e = nuevaEmpresa();
        cajero = post_("/api/v1/personal/puestos", e.token(), Map.of("nombre", "Cajero", "tipoRemuneracion", "MENSUAL",
                "montoBase", 1130.00, "vigenteDesde", "2026-01-01")).texto("id");
    }

    private Respuesta empleado(String dni, Map<String, Object> extra) {
        Map<String, Object> s = new HashMap<>(Map.of("tipoDocumento", "DNI", "numeroDocumento", dni, "nombres", "Luis",
                "apellidos", "Ramos " + dni, "puestoId", cajero, "fechaIngreso", "2026-01-01"));
        if (extra != null) s.putAll(extra);
        return post_("/api/v1/personal/empleados", e.token(), s);
    }

    private String turno(String nombre, String inicio, String fin) {
        return post_("/api/v1/personal/turnos", e.token(),
                Map.of("nombre", nombre, "horaInicio", inicio, "horaFin", fin)).texto("id");
    }

    @Test
    void altaDeEmpleadoYDocumentoUnico() {
        Respuesta r = empleado("40123456", null);
        assertThat(r.estado()).isEqualTo(201);
        assertThat(r.texto("estado")).isEqualTo("ACTIVO");
        assertThat(r.texto("puesto")).isEqualTo("Cajero");
        assertThat(r.texto("sedeId")).isNotBlank();
        assertThat(empleado("40123456", null).estado()).isEqualTo(409);
    }

    @Test
    void ceseConUsuarioVinculadoQuitaElAccesoYRetiraLaProgramacionFutura() {
        String rolAdmin = get_("/api/v1/roles", e.token()).cuerpo().get(0).path("id").asText();
        String correo = "cajero" + e.ruc() + "@empresa.test";
        Respuesta usuario = invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", "Cajero",
                "claveTemporal", CLAVE, "roles", Set.of(rolAdmin)));
        assertThat(usuario.estado()).isEqualTo(201);
        Respuesta emp = empleado("40999888", Map.of("usuarioId", usuario.texto("id")));
        assertThat(emp.estado()).isEqualTo(201);
        assertThat(tokenEmpresa(correo, CLAVE, e.id())).isNotBlank();

        String manana = turno("Mañana", "08:00", "16:00");
        java.time.LocalDate hoy = java.time.LocalDate.now();
        post_("/api/v1/personal/horarios", e.token(), Map.of("empleadoId", emp.id(), "turnoId", manana,
                "desde", hoy.toString(), "hasta", hoy.plusDays(6).toString()));

        Respuesta cese = post_("/api/v1/personal/empleados/" + emp.id() + "/cese", e.token(),
                Map.of("fecha", hoy.toString(), "motivo", "Renuncia voluntaria"));
        assertThat(cese.estado()).isEqualTo(200);
        assertThat(cese.texto("estado")).isEqualTo("CESADO");
        assertThat(cese.texto("motivoCese")).isEqualTo("Renuncia voluntaria");

        // Ya no puede entrar a la empresa.
        String acceso = login(correo, CLAVE).texto("tokenAcceso");
        Respuesta sel = put_("/api/v1/auth/sesiones/actual/empresa", acceso, Map.of("empresaId", e.id()));
        assertThat(sel.estado()).isEqualTo(403);

        // Su historial se conserva y no aparece en la programación de la sede.
        assertThat(get_("/api/v1/personal/empleados/" + emp.id(), e.token()).estado()).isEqualTo(200);
        JsonNode prog = get_("/api/v1/personal/horarios?desde=" + hoy + "&hasta=" + hoy.plusDays(6), e.token()).cuerpo();
        assertThat(prog.path("totales").findValuesAsText("empleadoId")).doesNotContain(emp.id().toString());
        JsonNode propio = get_("/api/v1/personal/horarios?empleadoId=" + emp.id() + "&desde=" + hoy.plusDays(1)
                + "&hasta=" + hoy.plusDays(6), e.token()).cuerpo();
        assertThat(propio.path("dias")).isEmpty();
    }

    @Test
    void cambioDeRemuneracionConservaHistorial() {
        Respuesta r = post_("/api/v1/personal/puestos/" + cajero + "/remuneraciones", e.token(),
                Map.of("monto", 1200.00, "vigenteDesde", "2026-06-01"));
        assertThat(r.estado()).isEqualTo(200);
        JsonNode historial = r.cuerpo().path("historial");
        assertThat(historial).hasSize(2);
        assertThat(historial.get(0).path("monto").decimalValue()).isEqualByComparingTo("1130.00");
        assertThat(historial.get(0).path("vigenteDesde").asText()).isEqualTo("2026-01-01");
        assertThat(historial.get(1).path("monto").decimalValue()).isEqualByComparingTo("1200.00");
        assertThat(historial.get(1).path("vigenteDesde").asText()).isEqualTo("2026-06-01");
        assertThat(r.decimal("montoVigente")).isEqualByComparingTo("1200.00");
    }

    @Test
    void turnoNocturnoCruzaLaMedianoche() {
        Respuesta r = post_("/api/v1/personal/turnos", e.token(),
                Map.of("nombre", "Noche", "horaInicio", "22:00", "horaFin", "06:00"));
        assertThat(r.estado()).isEqualTo(201);
        assertThat(r.decimal("duracionHoras")).isEqualByComparingTo("8");
        assertThat(r.cuerpo().path("cruzaMedianoche").asBoolean()).isTrue();
    }

    @Test
    void patronSemanalDeLunesASabadoYSuperposicion() {
        String emp = empleado("40555666", null).texto("id");
        String manana = turno("Mañana", "08:00", "16:00");
        Respuesta r = post_("/api/v1/personal/horarios", e.token(), Map.of("empleadoId", emp, "turnoId", manana,
                "desde", "2026-01-01", "hasta", "2026-01-31",
                "diasSemana", List.of("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY")));
        assertThat(r.estado()).isEqualTo(201);
        assertThat(r.cuerpo()).hasSize(27); // enero 2026: 31 días menos 4 domingos

        JsonNode prog = get_("/api/v1/personal/horarios?empleadoId=" + emp + "&desde=2026-01-01&hasta=2026-01-31",
                e.token()).cuerpo();
        for (JsonNode dia : prog.path("dias")) {
            assertThat(java.time.LocalDate.parse(dia.path("fecha").asText()).getDayOfWeek())
                    .isNotEqualTo(java.time.DayOfWeek.SUNDAY);
        }
        assertThat(prog.path("totales").get(0).path("horas").decimalValue()).isEqualByComparingTo("216");

        String tarde = turno("Tarde", "14:00", "22:00");
        Respuesta choque = post_("/api/v1/personal/horarios", e.token(), Map.of("empleadoId", emp, "turnoId", tarde,
                "fechas", List.of("2026-01-05")));
        assertThat(choque.estado()).isEqualTo(422);
        assertThat(choque.codigo()).isEqualTo("HORARIO_SUPERPUESTO");
        assertThat(choque.texto("turnoEnConflicto")).isEqualTo("Mañana");
    }

    @Test
    void horarioSemanalDeSedeConHorasPorEmpleado() {
        String a = empleado("41000001", null).texto("id");
        String b = empleado("41000002", null).texto("id");
        String manana = turno("Mañana", "08:00", "16:00");
        String corto = post_("/api/v1/personal/turnos", e.token(), Map.of("nombre", "Corto", "horaInicio", "09:00",
                "horaFin", "13:00", "descansoMinutos", 0)).texto("id");
        post_("/api/v1/personal/horarios", e.token(), Map.of("empleadoId", a, "turnoId", manana,
                "desde", "2026-03-02", "hasta", "2026-03-08", "diasSemana", List.of("MONDAY", "TUESDAY")));
        post_("/api/v1/personal/horarios", e.token(), Map.of("empleadoId", b, "turnoId", corto,
                "fechas", List.of("2026-03-02")));

        JsonNode prog = get_("/api/v1/personal/horarios?desde=2026-03-02&hasta=2026-03-08", e.token()).cuerpo();
        assertThat(prog.path("dias")).hasSize(2);
        assertThat(prog.path("dias").get(0).path("asignaciones")).hasSize(2);
        Map<String, String> horas = new HashMap<>();
        prog.path("totales").forEach(t -> horas.put(t.path("empleadoId").asText(), t.path("horas").asText()));
        assertThat(new java.math.BigDecimal(horas.get(a))).isEqualByComparingTo("16");
        assertThat(new java.math.BigDecimal(horas.get(b))).isEqualByComparingTo("4");
    }
}
