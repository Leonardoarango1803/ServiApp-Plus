package pe.gestion.planilla;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** Tareas 3.1 a 3.4: marcas, extensión pasado el cambio de turno, propuesta desde horarios, grilla y alertas. */
class AsistenciaTest extends PruebaPlanilla {

    private static final LocalDate INGRESO = LocalDate.parse("2026-01-05");

    private String turno(String nombre, String inicio, String fin, String jornada) {
        Respuesta r = post_("/api/v1/personal/turnos", e.token(), Map.of("nombre", nombre, "horaInicio", inicio,
                "horaFin", fin, "jornada", jornada));
        assertThat(r.estado()).isEqualTo(201);
        return r.texto("id");
    }

    private void asignar(String empleado, String turno, LocalDate... fechas) {
        Respuesta r = post_("/api/v1/personal/horarios", e.token(), Map.of("empleadoId", empleado, "turnoId", turno,
                "fechas", List.of(fechas).stream().map(LocalDate::toString).toList()));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
    }

    private JsonNode dia(JsonNode grilla, String empleado, LocalDate fecha) {
        for (JsonNode fila : grilla.path("empleados")) {
            if (!fila.path("empleadoId").asText().equals(empleado)) continue;
            for (JsonNode d : fila.path("dias")) {
                if (d.path("fecha").asText().equals(fecha.toString())) return d;
            }
        }
        throw new AssertionError("Día no encontrado " + fecha);
    }

    @Test
    void marcasReemplazoDescansoFuturoYFueraDeVinculo() {
        String brigida = porDia("Brígida", INGRESO, 40, 20, 6, DayOfWeek.TUESDAY);
        LocalDate lunes = pasado(DayOfWeek.MONDAY);
        Respuesta r = marcar(brigida, lunes, "COMPLETO");
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        assertThat(r.texto("marca")).isEqualTo("COMPLETO");
        // Registrar de nuevo reemplaza la marca
        assertThat(marcar(brigida, lunes, Map.of("marca", "FALTA_JUSTIFICADA", "observacion", "Cita médica"))
                .texto("marca")).isEqualTo("FALTA_JUSTIFICADA");

        String melany = porDia("Melany", INGRESO, 40, 20, 0, DayOfWeek.TUESDAY);
        assertThat(marcar(melany, hoy().plusDays(2), "DESCANSO").estado()).isEqualTo(200);
        assertThat(marcar(melany, hoy().plusDays(1), "COMPLETO").estado()).isEqualTo(400);

        LocalDate miercoles = pasado(DayOfWeek.WEDNESDAY);
        String showy = porDia("Showy", miercoles, 40, 20, 0, DayOfWeek.TUESDAY);
        Respuesta antes = marcar(showy, miercoles.minusDays(1), "COMPLETO");
        assertThat(antes.estado()).isEqualTo(422);
        assertThat(antes.codigo()).isEqualTo("FUERA_DE_VINCULO");
        assertThat(marcar(showy, miercoles, "MEDIO").estado()).isEqualTo(400);
    }

    @Test
    void extensionPasadoElCambioDeTurno() {
        String anyi = porDia("Anyi", INGRESO, 40, 20, 6, DayOfWeek.TUESDAY);
        String manana = turno("Mañana", "08:00", "14:00", "MEDIA");
        LocalDate d1 = pasado(DayOfWeek.MONDAY);
        LocalDate d2 = d1.plusDays(1);
        asignar(anyi, manana, d1, d2);

        Respuesta completo = marcar(anyi, d1, Map.of("marca", "MEDIO_DIA", "horaSalida", "18:00",
                "decision", "CONTAR_COMPLETO"));
        assertThat(completo.estado()).as(completo.cuerpo().toString()).isEqualTo(200);
        assertThat(completo.texto("marca")).isEqualTo("COMPLETO");

        Respuesta sinDecision = marcar(anyi, d2, Map.of("marca", "MEDIO_DIA", "horaSalida", "16:00"));
        assertThat(sinDecision.estado()).isEqualTo(422);
        assertThat(sinDecision.codigo()).isEqualTo("DECISION_REQUERIDA");
        assertThat(sinDecision.decimal("horasCalculadas")).isEqualByComparingTo("2");

        Respuesta extra = marcar(anyi, d2, Map.of("marca", "MEDIO_DIA", "horaSalida", "16:00",
                "decision", "HORAS_EXTRA"));
        assertThat(extra.texto("marca")).isEqualTo("MEDIO_DIA");
        assertThat(extra.decimal("horasExtra")).isEqualByComparingTo("2");

        // Sin horario se usa HORA_CAMBIO_TURNO (14:00); antes del cambio no hay decisión
        LocalDate d3 = d2.plusDays(1);
        assertThat(marcar(anyi, d3, Map.of("marca", "MEDIO_DIA", "horaSalida", "15:30")).codigo())
                .isEqualTo("DECISION_REQUERIDA");
        assertThat(marcar(anyi, d3, Map.of("marca", "MEDIO_DIA", "horaSalida", "13:30")).estado()).isEqualTo(200);
        // Un día completo puede llevar horas extra; una falta no
        assertThat(marcar(anyi, d3.plusDays(1), Map.of("marca", "COMPLETO", "horasExtra", 1.5)).decimal("horasExtra"))
                .isEqualByComparingTo("1.5");
        assertThat(marcar(anyi, d3.plusDays(2), Map.of("marca", "FALTA_INJUSTIFICADA", "horasExtra", 1)).estado())
                .isEqualTo(400);
    }

    @Test
    void semanaRotativaPropuestaSinReemplazarMarcas() {
        String melany = porDia("Melany", INGRESO, 40, 20, 0, DayOfWeek.TUESDAY);
        String completo = turno("Día", "09:00", "21:00", "COMPLETA");
        String medio = turno("Tarde", "14:00", "21:00", "MEDIA");
        LocalDate lunes = pasado(DayOfWeek.MONDAY);
        asignar(melany, completo, lunes, lunes.plusDays(1), lunes.plusDays(3));
        asignar(melany, medio, lunes.plusDays(2), lunes.plusDays(5));
        marcarOk(melany, lunes.plusDays(1), "FALTA_JUSTIFICADA");

        Respuesta r = post_("/api/v1/asistencia/propuesta", e.token(), Map.of("empleadoId", melany,
                "desde", lunes.toString(), "hasta", lunes.plusDays(6).toString()));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        assertThat(r.cuerpo().path("propuestas").asInt()).isEqualTo(4);

        JsonNode g = get_("/api/v1/asistencia/grilla?desde=" + lunes + "&hasta=" + lunes.plusDays(6), e.token()).cuerpo();
        assertThat(dia(g, melany, lunes).path("marca").asText()).isEqualTo("COMPLETO");
        assertThat(dia(g, melany, lunes.plusDays(1)).path("marca").asText()).isEqualTo("FALTA_JUSTIFICADA");
        assertThat(dia(g, melany, lunes.plusDays(2)).path("marca").asText()).isEqualTo("MEDIO_DIA");
        assertThat(dia(g, melany, lunes.plusDays(3)).path("marca").asText()).isEqualTo("COMPLETO");
        assertThat(dia(g, melany, lunes.plusDays(4)).path("marca").asText()).isEqualTo("SIN_MARCAR");
        assertThat(dia(g, melany, lunes.plusDays(5)).path("marca").asText()).isEqualTo("MEDIO_DIA");
        assertThat(dia(g, melany, lunes.plusDays(6)).path("marca").asText()).isEqualTo("SIN_MARCAR");
        // La propuesta no llega a fechas futuras
        assertThat(post_("/api/v1/asistencia/propuesta", e.token(), Map.of("empleadoId", melany,
                "desde", hoy().toString(), "hasta", hoy().plusDays(1).toString())).estado()).isEqualTo(400);
    }

    @Test
    void grillaConPersonalQueYaNoLaboraYTotales() {
        LocalDate lunes = pasado(DayOfWeek.MONDAY);
        String leo = porDia("Leonardo", INGRESO, 40, 20, 0, DayOfWeek.FRIDAY);
        marcarOk(leo, lunes, "COMPLETO", "MEDIO_DIA", "DESCANSO", "FALTA_INJUSTIFICADA");
        assertThat(post_("/api/v1/personal/empleados/" + leo + "/cese", e.token(),
                Map.of("fecha", lunes.plusDays(3).toString(), "motivo", "Ya no labora")).estado()).isEqualTo(200);

        JsonNode g = get_("/api/v1/asistencia/grilla?desde=" + lunes + "&hasta=" + lunes.plusDays(6), e.token()).cuerpo();
        assertThat(dia(g, leo, lunes.plusDays(3)).path("marca").asText()).isEqualTo("FALTA_INJUSTIFICADA");
        assertThat(dia(g, leo, lunes.plusDays(4)).path("marca").asText()).isEqualTo("FUERA_DE_VINCULO");
        assertThat(dia(g, leo, lunes.plusDays(6)).path("marca").asText()).isEqualTo("FUERA_DE_VINCULO");
        JsonNode totales = g.path("empleados").get(0).path("totales");
        assertThat(totales.path("completos").asInt()).isEqualTo(1);
        assertThat(totales.path("mediosDias").asInt()).isEqualTo(1);
        assertThat(totales.path("descansos").asInt()).isEqualTo(1);
        assertThat(totales.path("faltas").asInt()).isEqualTo(1);
        // Fuera del vínculo no se marca
        assertThat(marcar(leo, lunes.plusDays(4), "COMPLETO").codigo()).isEqualTo("FUERA_DE_VINCULO");
    }

    @Test
    void alertasDeAusenciaYSuAtencion() {
        LocalDate h = hoy();
        String lucy = porDia("Lucy", h.minusDays(5), 40, 20, 0, null);
        marcarOk(lucy, h.minusDays(5), "COMPLETO", "COMPLETO", "FALTA_JUSTIFICADA", "FALTA_INJUSTIFICADA", "COMPLETO");
        String rosa = porDia("Rosa", h.minusDays(6), 40, 20, 0, null);
        marcarOk(rosa, h.minusDays(6), "COMPLETO", "COMPLETO", "FALTA_INJUSTIFICADA", "DESCANSO", null, "COMPLETO");
        String mia = porDia("Mia", h.minusDays(4), 40, 20, 0, null);
        marcarOk(mia, h.minusDays(4), "COMPLETO", "FALTA_INJUSTIFICADA", "COMPLETO", "COMPLETO");

        JsonNode alertas = get_("/api/v1/asistencia/alertas", e.token()).cuerpo();
        assertThat(alertas).hasSize(2);
        JsonNode deLucy = null;
        JsonNode deRosa = null;
        for (JsonNode a : alertas) {
            if (a.path("empleadoId").asText().equals(lucy)) deLucy = a;
            if (a.path("empleadoId").asText().equals(rosa)) deRosa = a;
        }
        assertThat(deLucy.path("desde").asText()).isEqualTo(h.minusDays(3).toString());
        assertThat(deLucy.path("hasta").asText()).isEqualTo(h.minusDays(2).toString());
        assertThat(deRosa.path("desde").asText()).isEqualTo(h.minusDays(4).toString());
        assertThat(deRosa.path("hasta").asText()).isEqualTo(h.minusDays(2).toString());
        assertThat(deRosa.path("dias").asInt()).isEqualTo(2);
        assertThat(alertas.findValuesAsText("empleadoId")).doesNotContain(mia);

        Respuesta atencion = post_("/api/v1/asistencia/alertas/atencion", e.token(), Map.of("empleadoId", lucy,
                "desde", h.minusDays(3).toString(), "nota", "Llamamos: estaba enferma"));
        assertThat(atencion.estado()).as(atencion.cuerpo().toString()).isEqualTo(200);
        JsonNode grilla = get_("/api/v1/asistencia/grilla?desde=" + h.minusDays(6) + "&hasta=" + h, e.token()).cuerpo();
        assertThat(grilla.path("alertas")).hasSize(2);
        for (JsonNode a : grilla.path("alertas")) {
            assertThat(a.path("atendida").asBoolean()).isEqualTo(a.path("empleadoId").asText().equals(lucy));
        }
    }
}
