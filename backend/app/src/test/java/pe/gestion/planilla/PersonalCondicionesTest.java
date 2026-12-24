package pe.gestion.planilla;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** Tareas 2.1 a 2.4: régimen y pensión, condiciones de pago, jornada del turno y cargos al personal. */
class PersonalCondicionesTest extends PruebaPlanilla {

    @Test
    void regimenYPensionPorDefectoYAfpConAdministradora() {
        String puesto = puesto("Vendedora", "DIARIA", 40);
        Respuesta r = altaEmpleado("Brígida", puesto, LocalDate.parse("2026-01-05"), null, null);
        assertThat(r.estado()).isEqualTo(201);
        assertThat(r.texto("regimenLaboral")).isEqualTo("SIN_PLANILLA");
        assertThat(r.texto("sistemaPension")).isEqualTo("NINGUNO");

        Map<String, Object> edicion = new java.util.HashMap<>(Map.of("tipoDocumento", "DNI",
                "numeroDocumento", r.texto("numeroDocumento"), "nombres", "Brígida", "apellidos", "Prueba",
                "puestoId", puesto, "fechaIngreso", "2026-01-05", "sistemaPension", "AFP"));
        Respuesta sinAfp = put_("/api/v1/personal/empleados/" + r.texto("id"), e.token(), edicion);
        assertThat(sinAfp.estado()).isEqualTo(400);

        edicion.put("afp", "PRIMA");
        edicion.put("cuspp", "123456ABCDE1");
        edicion.put("regimenLaboral", "MYPE_MICRO");
        Respuesta conAfp = put_("/api/v1/personal/empleados/" + r.texto("id"), e.token(), edicion);
        assertThat(conAfp.estado()).as(conAfp.cuerpo().toString()).isEqualTo(200);
        assertThat(conAfp.texto("afp")).isEqualTo("PRIMA");
        assertThat(conAfp.texto("regimenLaboral")).isEqualTo("MYPE_MICRO");
    }

    @Test
    void condicionesDeVendedoraApoyoYSueldoFijoDiario() {
        String brigida = porDia("Brígida", LocalDate.parse("2026-01-05"), 40, 20, 6, DayOfWeek.TUESDAY);
        JsonNode c = get_("/api/v1/personal/empleados/" + brigida + "/condiciones-pago", e.token()).cuerpo();
        assertThat(c.path("frecuenciaPago").asText()).isEqualTo("SEMANAL");
        assertThat(c.path("diaPago").asInt()).isEqualTo(2);
        assertThat(d(c.path("vigente").path("tarifaCompleto"))).isEqualByComparingTo("40");
        assertThat(d(c.path("vigente").path("tarifaMedio"))).isEqualByComparingTo("20");
        assertThat(d(c.path("vigente").path("tarifaHoraExtra"))).isEqualByComparingTo("6");

        Respuesta apoyo = altaEmpleado("Apoyo", puesto("Apoyo", "DIARIA", 35), hoy(),
                Map.of("tipoEmpleado", "EVENTUAL", "finPrevisto", hoy().plusDays(5).toString(), "modalidad", "POR_DIA",
                        "tarifaCompleto", 35, "frecuenciaPago", "AL_TERMINO"), null);
        assertThat(apoyo.estado()).as(apoyo.cuerpo().toString()).isEqualTo(201);
        assertThat(apoyo.texto("estado")).isEqualTo("ACTIVO");
        assertThat(apoyo.texto("tipoEmpleado")).isEqualTo("EVENTUAL");
        assertThat(apoyo.texto("frecuenciaPago")).isEqualTo("AL_TERMINO");

        Respuesta diario = altaEmpleado("Cajero", puesto("Cajero", "MENSUAL", 1200), hoy(),
                Map.of("modalidad", "SUELDO_FIJO", "sueldo", 1200, "frecuenciaPago", "DIARIA"), null);
        assertThat(diario.estado()).isEqualTo(400);
        // Un puesto por hora exige indicar las condiciones
        assertThat(altaEmpleado("Horas", puesto("Por horas", "POR_HORA", 8), hoy(), null, null).estado())
                .isEqualTo(400);
    }

    @Test
    void aumentoDesdeUnaFechaConservaElHistorial() {
        String brigida = porDia("Brígida", LocalDate.parse("2026-01-05"), 40, 20, 6, DayOfWeek.TUESDAY);
        Respuesta r = put_("/api/v1/personal/empleados/" + brigida + "/condiciones-pago", e.token(),
                Map.of("modalidad", "POR_DIA", "tarifaCompleto", 45, "tarifaMedio", 22.5, "tarifaHoraExtra", 6,
                        "vigenteDesde", "2026-06-15"));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        assertThat(r.cuerpo().path("historial")).hasSize(2);
        assertThat(d(r.cuerpo().path("historial").get(0).path("tarifaCompleto"))).isEqualByComparingTo("40");
        assertThat(r.cuerpo().path("historial").get(1).path("vigenteDesde").asText()).isEqualTo("2026-06-15");
        assertThat(d(r.cuerpo().path("historial").get(1).path("tarifaCompleto"))).isEqualByComparingTo("45");
    }

    @Test
    void turnoDeMedioDia() {
        Respuesta r = post_("/api/v1/personal/turnos", e.token(), Map.of("nombre", "Mañana",
                "horaInicio", "08:00", "horaFin", "14:00", "jornada", "MEDIA"));
        assertThat(r.estado()).isEqualTo(201);
        assertThat(r.texto("jornada")).isEqualTo("MEDIA");
        assertThat(post_("/api/v1/personal/turnos", e.token(), Map.of("nombre", "Día",
                "horaInicio", "08:00", "horaFin", "20:00")).texto("jornada")).isEqualTo("COMPLETA");
    }

    @Test
    void cargosDeMelany() {
        String melany = porDia("Melany", LocalDate.parse("2026-01-05"), 40, 20, 0, DayOfWeek.TUESDAY);
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 200);
        assertThat(movimiento(e.token(), sesion, "EGRESO", "ADELANTO_PERSONAL", 10, "Adelanto", melany).estado())
                .isEqualTo(201);
        String prenda = producto("PRENDA-1", 35, 5);
        Respuesta venta = post_("/api/v1/ventas", e.token(), Map.of("empleadoId", melany,
                "lineas", java.util.List.of(Map.of("productoId", prenda, "cantidad", 1)),
                "pagos", java.util.List.of(pago("PLANILLA", 35))));
        assertThat(venta.estado()).as(venta.cuerpo().toString()).isEqualTo(201);

        JsonNode c = cargos(melany);
        assertThat(c.path("cargos")).hasSize(2);
        assertThat(c.path("cargos").findValuesAsText("tipo")).containsExactlyInAnyOrder("ADELANTO", "CONSUMO");
        assertThat(d(c.path("totalPendiente"))).isEqualByComparingTo("45");
        assertThat(get_("/api/v1/personal/empleados/" + melany + "/cargos?tipo=CONSUMO", e.token()).cuerpo()
                .path("cargos")).hasSize(1);
        // La ruta de adelantos sigue mostrando solo los adelantos
        JsonNode adelantos = get_("/api/v1/personal/empleados/" + melany + "/adelantos", e.token()).cuerpo();
        assertThat(adelantos.path("adelantos")).hasSize(1);
        assertThat(d(adelantos.path("totalPendiente"))).isEqualByComparingTo("10");
    }
}
