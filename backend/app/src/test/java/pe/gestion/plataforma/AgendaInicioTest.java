package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** Agenda de la semana del inicio (cambio tareas-y-agenda-del-inicio). */
class AgendaInicioTest extends PruebaInicioTareas {

    private JsonNode agenda(String token, String filtros) {
        return exigir(get_(AGENDA + filtros, token), 200);
    }

    private static JsonNode dia(JsonNode agenda, LocalDate fecha) {
        for (JsonNode d : agenda.path("dias")) {
            if (fecha.toString().equals(d.path("fecha").asText())) return d;
        }
        throw new IllegalStateException("Sin el día " + fecha + " en " + agenda);
    }

    private static List<JsonNode> eventos(JsonNode agenda, LocalDate fecha, String tipo) {
        List<JsonNode> r = new ArrayList<>();
        dia(agenda, fecha).path("eventos").forEach(e -> {
            if (tipo.equals(e.path("tipo").asText())) r.add(e);
        });
        return r;
    }

    @Test
    void semanaVencidosYLimitePorDia() {
        JsonNode semana = agenda(e.token(), "");
        LocalDate lunes = LocalDate.parse(semana.path("desde").asText());
        assertThat(lunes.getDayOfWeek()).isEqualTo(DayOfWeek.MONDAY);
        assertThat(lunes).isBeforeOrEqualTo(hoy()).isAfter(hoy().minusDays(7));
        assertThat(semana.path("hasta").asText()).isEqualTo(lunes.plusDays(6).toString());
        assertThat(semana.path("dias")).hasSize(7);
        Respuesta lejana = get_(AGENDA + "?fecha=" + hoy().plusYears(6), e.token());
        assertThat(lejana.estado()).isEqualTo(400);
        assertThat(lejana.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("fecha");
        assertThat(get_(AGENDA + "?fecha=+999999999-12-31", e.token()).estado()).isEqualTo(400);

        // Un crédito vencido la semana pasada aparece hoy, marcado como vencido, y no la semana siguiente.
        cuentaCobrar(sede, hoy().minusDays(8), 40);
        Persona cobra = persona("Cobra", null, "VENTAS:VER", "VENTAS:COBRAR");
        List<JsonNode> vencidos = eventos(agenda(cobra.token(), ""), hoy(), "CUENTA_POR_COBRAR");
        assertThat(vencidos).singleElement().satisfies(v -> {
            assertThat(v.path("vencido").asBoolean()).isTrue();
            assertThat(v.path("monto").decimalValue()).isEqualByComparingTo("40");
        });
        JsonNode siguiente = agenda(cobra.token(), "?fecha=" + hoy().plusDays(7));
        assertThat(siguiente.toString()).doesNotContain("CUENTA_POR_COBRAR");

        // Una deuda con un proveedor, el día que vence y con su monto.
        exigir(post_("/api/v1/cuentas-por-pagar/deudas-iniciales", e.token(), mapa("proveedorId",
                proveedor("Textil Andina"), "sedeId", sede, "nota", "Saldo anterior", "monto", 100,
                "emision", hoy().minusDays(20).toString(), "vencimiento", domingo().toString())), 201);
        List<JsonNode> deuda = eventos(agenda(e.token(), ""), domingo(), "CUENTA_POR_PAGAR");
        assertThat(deuda).singleElement().satisfies(v -> {
            assertThat(v.path("vencido").asBoolean()).isFalse();
            assertThat(v.path("monto").decimalValue()).isEqualByComparingTo("100");
        });
        // Quien no tiene permiso de compras no la ve.
        assertThat(agenda(cobra.token(), "").toString()).doesNotContain("CUENTA_POR_PAGAR");

        // Hasta 50 eventos por día, con el total.
        StringBuilder muchas = new StringBuilder();
        for (int i = 0; i < 55; i++) {
            muchas.append("INSERT INTO cuenta_cobrar (id, cliente_id, sede_id, emision, vencimiento, monto, saldo, estado) "
                    + "VALUES (gen_random_uuid(), gen_random_uuid(), ").append(q(sede)).append(", ")
                    .append(q(hoy().minusDays(30))).append(", ").append(q(domingo())).append(", 5, 5, 'PENDIENTE'); ");
        }
        insertar(muchas.toString());
        JsonNode domingo = dia(agenda(cobra.token(), ""), domingo());
        assertThat(domingo.path("total").asInt()).isEqualTo(hoy().equals(domingo()) ? 56 : 55);
        assertThat(domingo.path("eventos")).hasSize(50);
    }

    @Test
    void recepcionTurnosComprobantesYSedes() {
        String norte = nuevaSede("NORTE");
        recibir(mapa("origen", "ENCOMIENDA", "agencia", "SHALOM", "lugarEntrega", "TIENDA",
                "llegadaEsperada", domingo().toString()));
        Persona compras = persona("Compras", null, "COMPRAS:VER");
        assertThat(eventos(agenda(compras.token(), ""), domingo(), "RECEPCION")).singleElement()
                .satisfies(r -> assertThat(r.path("titulo").asText()).contains("R-0001"));
        Persona deNorte = persona("Norteno", List.of(norte), "COMPRAS:VER");
        assertThat(agenda(deNorte.token(), "").toString()).doesNotContain("RECEPCION");
        assertThat(get_(AGENDA + "?sedeId=" + sede, deNorte.token()).codigo()).isEqualTo("SEDE_NO_PERMITIDA");

        // Turnos: quien ve al personal, agrupados; el cajero, solo el suyo; sin empleado, ninguno.
        Persona cajero = persona("Cajero", null, "CAJA:OPERAR");
        empleadoConTurno(sede, cajero.id(), domingo(), "TIMESTAMP " + q(domingo() + " 08:00"));
        empleadoConTurno(sede, null, domingo(), "TIMESTAMP " + q(domingo() + " 08:00"));
        empleadoConTurno(sede, null, domingo().minusDays(1), "TIMESTAMP " + q(domingo().minusDays(1) + " 08:00"));
        assertThat(eventos(agenda(e.token(), ""), domingo(), "TURNO")).singleElement()
                .satisfies(t -> assertThat(t.path("detalle").asText()).contains("2 personas"));
        JsonNode suya = agenda(cajero.token(), "");
        assertThat(eventos(suya, domingo(), "TURNO")).singleElement()
                .satisfies(t -> assertThat(t.path("detalle").asText()).doesNotContain("personas"));
        assertThat(eventos(suya, domingo().minusDays(1), "TURNO")).isEmpty();
        assertThat(agenda(compras.token(), "").toString()).doesNotContain("TURNO");

        // Comprobante en el último día de su plazo de envío (3 días por defecto).
        insertar("INSERT INTO venta_por_emitir (venta_id, sede_id, tipo, motivo, fecha_venta, total, creado_en) "
                + "VALUES (gen_random_uuid(), " + q(sede) + ", 'BOLETA', 'SIN_SERIE', " + q(domingo().minusDays(3))
                + ", 20, now())");
        assertThat(eventos(agenda(e.token(), ""), domingo(), "COMPROBANTE")).singleElement()
                .satisfies(c -> assertThat(c.path("titulo").asText()).contains("último día"));
        assertThat(agenda(cajero.token(), "").toString()).doesNotContain("COMPROBANTE");
    }
}
