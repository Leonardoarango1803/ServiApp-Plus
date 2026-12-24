package pe.gestion.planilla;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Tarea 6.1: la libreta de la tienda de punta a punta. Cinco empleados con sus marcas (• completo, M medio día,
 * D descanso, / falta), un adelanto y una prenda a descontar, un apoyo que se queda hasta tarde, los pagos del martes
 * desde la caja, una alerta por dos faltas y la liquidación de un apoyo; luego el cuadre de la sesión.
 */
class LibretaExtremoAExtremoTest extends PruebaPlanilla {

    private static final String P = "/api/v1/planillas";

    @Test
    void semanaDeLaLibreta() {
        modoVentas("DETALLADO");
        LocalDate w = pasado(DayOfWeek.WEDNESDAY);
        LocalDate martes = w.plusDays(6);

        String brigida = porDia("Brígida", w, 40, 20, 6, DayOfWeek.TUESDAY);
        String showy = porDia("Showy", w.plusDays(1), 40, 20, 0, DayOfWeek.TUESDAY);
        String melany = porDia("Melany", w, 40, 20, 0, DayOfWeek.TUESDAY);
        String anyi = porDia("Anyi", w, 40, 20, 6, DayOfWeek.TUESDAY);
        String leonardo = porDia("Leonardo", w.plusDays(3), 40, 20, 0, DayOfWeek.FRIDAY);
        Respuesta apoyo = altaEmpleado("Rosa", puesto("Apoyo", "DIARIA", 35), w.plusDays(2),
                Map.of("tipoEmpleado", "EVENTUAL", "finPrevisto", w.plusDays(5).toString(), "modalidad", "POR_DIA",
                        "tarifaCompleto", 35, "frecuenciaPago", "AL_TERMINO"), null);
        String rosa = apoyo.texto("id");

        // La libreta de la semana
        marcarOk(brigida, w, "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO", "MEDIO_DIA", "DESCANSO");
        marcarOk(showy, w.plusDays(1), "COMPLETO", "COMPLETO", "DESCANSO", "COMPLETO", "COMPLETO", "DESCANSO");
        marcarOk(melany, w, "COMPLETO", "FALTA_INJUSTIFICADA", "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO",
                "DESCANSO");
        marcarOk(anyi, w, "DESCANSO", "DESCANSO", "DESCANSO", "DESCANSO", "DESCANSO", "DESCANSO");
        String manana = post_("/api/v1/personal/turnos", e.token(), Map.of("nombre", "Mañana", "horaInicio", "08:00",
                "horaFin", "14:00", "jornada", "MEDIA")).texto("id");
        assertThat(post_("/api/v1/personal/horarios", e.token(), Map.of("empleadoId", anyi, "turnoId", manana,
                "fechas", List.of(martes.toString()))).estado()).isEqualTo(201);
        Respuesta tarde = marcar(anyi, martes, Map.of("marca", "MEDIO_DIA", "horaSalida", "18:00"));
        assertThat(tarde.codigo()).isEqualTo("DECISION_REQUERIDA");
        assertThat(marcar(anyi, martes, Map.of("marca", "MEDIO_DIA", "horaSalida", "18:00", "decision", "HORAS_EXTRA"))
                .decimal("horasExtra")).isEqualByComparingTo("4");
        marcarOk(leonardo, w.plusDays(3), "COMPLETO", "FALTA_INJUSTIFICADA", "FALTA_INJUSTIFICADA", "COMPLETO");
        marcarOk(rosa, w.plusDays(2), "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO");
        assertThat(post_("/api/v1/personal/empleados/" + rosa + "/cese", e.token(),
                Map.of("fecha", w.plusDays(5).toString(), "motivo", "Terminó la campaña")).estado()).isEqualTo(200);

        // La caja del día: adelanto, una venta en efectivo y la prenda a descontar
        String caja = caja("CAJA-1");
        String sesion = abrirOk(e.token(), caja, 1000);
        Respuesta adelanto = movimiento(e.token(), sesion, "EGRESO", "ADELANTO_PERSONAL", 41, "Adelanto", brigida);
        assertThat(adelanto.estado()).isEqualTo(201);
        String polo = producto("POLO-1", 100, 10);
        String prenda = producto("PRENDA-1", 35, 10);
        assertThat(vender(e.token(), polo, 1, List.of(pago("EFECTIVO", 100)), null).estado()).isEqualTo(201);
        assertThat(post_("/api/v1/ventas", e.token(), Map.of("empleadoId", melany,
                "lineas", List.of(Map.of("productoId", prenda, "cantidad", 1)),
                "pagos", List.of(pago("PLANILLA", 35)))).estado()).isEqualTo(201);

        // Alerta por las dos faltas seguidas de Leonardo
        boolean alertaLeonardo = false;
        for (JsonNode a : get_("/api/v1/asistencia/alertas", e.token()).cuerpo()) {
            if (a.path("empleadoId").asText().equals(leonardo) && a.path("desde").asText()
                    .equals(w.plusDays(4).toString())) {
                alertaLeonardo = a.path("dias").asInt() == 2;
            }
        }
        assertThat(alertaLeonardo).isTrue();

        // Pagos por hacer del martes: los cuatro que cobran ese día y la liquidación de Rosa
        JsonNode porHacer = get_(P + "/por-hacer?fecha=" + martes, e.token()).cuerpo();
        assertThat(porHacer.findValuesAsText("empleadoId")).containsExactlyInAnyOrder(brigida, showy, melany, anyi,
                rosa);
        assertThat(porHacer.findValuesAsText("empleadoId")).doesNotContain(leonardo);

        Respuesta lote = post_(P + "/periodos", e.token(), Map.of("fecha", martes.toString()));
        assertThat(lote.cuerpo()).hasSize(4);
        List<String> periodos = new ArrayList<>();
        Map<String, String> netos = new java.util.HashMap<>();
        for (JsonNode p : lote.cuerpo()) {
            periodos.add(p.path("id").asText());
            netos.put(p.path("empleadoId").asText(), d(p.path("neto")).stripTrailingZeros().toPlainString());
        }
        assertThat(netos).containsEntry(brigida, "179").containsEntry(showy, "160").containsEntry(melany, "165")
                .containsEntry(anyi, "44");

        Respuesta pagos = post_(P + "/pagos", e.token(), Map.of("periodos", periodos, "origen", "CAJA"));
        assertThat(pagos.estado()).as(pagos.cuerpo().toString()).isEqualTo(201);
        assertThat(pagos.decimal("total")).isEqualByComparingTo("548");
        JsonNode resumen = get_(P + "/resumen?fecha=" + martes, e.token()).cuerpo();
        assertThat(d(resumen.path("neto"))).isEqualByComparingTo("548");
        assertThat(d(resumen.path("porPagar"))).isEqualByComparingTo("0");

        Respuesta liq = post_(P + "/liquidaciones", e.token(), Map.of("empleadoId", rosa));
        assertThat(liq.decimal("base")).isEqualByComparingTo("140");
        assertThat(post_(P + "/pagos", e.token(), Map.of("periodos", List.of(liq.texto("id")), "origen", "CAJA"))
                .estado()).isEqualTo(201);

        // Grilla: la semana de Brígida y el día de pago
        JsonNode grilla = get_("/api/v1/asistencia/grilla?desde=" + w + "&hasta=" + hoy(), e.token()).cuerpo();
        for (JsonNode fila : grilla.path("empleados")) {
            if (!fila.path("empleadoId").asText().equals(brigida)) continue;
            JsonNode dias = fila.path("dias");
            assertThat(dias.get(0).path("marca").asText()).isEqualTo("COMPLETO");
            assertThat(dias.get(5).path("marca").asText()).isEqualTo("MEDIO_DIA");
            assertThat(dias.get(6).path("marca").asText()).isEqualTo("DESCANSO");
            assertThat(dias.get(dias.size() - 1).path("pago").asBoolean()).isTrue();
            assertThat(dias.get(dias.size() - 1).path("cargos").get(0).path("tipo").asText()).isEqualTo("ADELANTO");
        }

        // Cuadre de la sesión: 1000 + 100 de venta − 41 de adelanto − 548 del martes − 140 de la liquidación
        JsonNode s = sesion(e.token(), sesion);
        assertThat(d(s.path("esperado"))).isEqualByComparingTo("371");
        assertThat(d(s.path("resumen").path("egresosPorNaturaleza").path("PAGO_PERSONAL"))).isEqualByComparingTo("688");
        assertThat(d(s.path("resumen").path("egresosPorNaturaleza").path("ADELANTO_PERSONAL")))
                .isEqualByComparingTo("41");
        Respuesta cierre = cerrar(e.token(), sesion, Map.of("contado", 371, "guardado", 300));
        assertThat(cierre.estado()).as(cierre.cuerpo().toString()).isEqualTo(200);
        assertThat(cierre.decimal("diferencia")).isEqualByComparingTo("0");
        assertThat(cierre.decimal("queda")).isEqualByComparingTo("71");

        // Aislamiento: otra empresa no ve nada de esto
        EmpresaPrueba otra = nuevaEmpresa();
        assertThat(get_(P + "/por-hacer", otra.token()).cuerpo()).isEmpty();
        assertThat(get_(P + "/periodos/" + periodos.get(0), otra.token()).estado()).isEqualTo(404);
        assertThat(get_("/api/v1/asistencia/grilla?desde=" + w + "&hasta=" + martes, otra.token()).cuerpo()
                .path("empleados")).isEmpty();
        assertThat(get_("/api/v1/personal/empleados/" + brigida + "/cargos", otra.token()).estado()).isEqualTo(404);
    }
}
