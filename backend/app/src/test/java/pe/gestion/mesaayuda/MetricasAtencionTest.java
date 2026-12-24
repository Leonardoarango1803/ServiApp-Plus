package pe.gestion.mesaayuda;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;

/** Tarea 6.1: indicadores de conversaciones y tickets, y volumen por día y hora de Lima. */
class MetricasAtencionTest extends PruebaMesaAyuda {

    /** Hoy a las 10:00 de Lima, como expresión SQL. */
    private static final String HOY_10 = "((date_trunc('day', now() AT TIME ZONE 'America/Lima') + interval '10 hours') "
            + "AT TIME ZONE 'America/Lima')";

    private JsonNode metricas(String token, String filtros) {
        LocalDate hoy = LocalDate.now(Fechas.ZONA);
        return exigir(get_(MA + "/metricas?desde=" + hoy + "&hasta=" + hoy + filtros, token), 200);
    }

    @Test
    void primeraRespuestaPromedioYMedianaSinContarAutomaticos() {
        whatsappActivo();
        exigir(patch_(MA + "/configuracion", e.token(), Map.of("mensajeBienvenida", "¡Hola! Ya te atendemos")), 200);
        Usuario luis = agente("Luis");
        Usuario sofia = supervisor("Sofia");
        String[] convs = {escribe("51987000001", "Ana", "Hola"), escribe("51987000002", "Beto", "Hola"),
                escribe("51987000003", "Carla", "Hola")};
        int[] minutos = {2, 4, 30};
        for (int i = 0; i < 3; i++) {
            responder(convs[i], luis.token(), "texto", "Hola, ¿en qué te ayudo?");
            sqlEmpresa("UPDATE conversacion SET primer_mensaje_en = " + HOY_10 + ", primera_respuesta_en = " + HOY_10
                    + " + interval '" + minutos[i] + " minutes', fuera_de_horario = " + (i == 2) + " WHERE id = '"
                    + convs[i] + "'");
        }
        exigir(patch_(CONV + "/" + convs[0] + "/estado", luis.token(), Map.of("estado", "RESUELTA")), 200);
        sqlEmpresa("UPDATE conversacion SET resuelta_en = " + HOY_10 + " + interval '60 minutes' WHERE id = '"
                + convs[0] + "'");

        assertThat(get_(MA + "/metricas", luis.token()).estado()).isEqualTo(403);
        JsonNode m = metricas(sofia.token(), "");
        JsonNode c = m.path("conversaciones");
        assertThat(c.path("recibidas").asLong()).isEqualTo(3);
        assertThat(c.path("resueltas").asLong()).isEqualTo(1);
        assertThat(c.path("primeraRespuesta").path("promedioMinutos").decimalValue()).isEqualByComparingTo("12");
        assertThat(c.path("primeraRespuesta").path("medianaMinutos").decimalValue()).isEqualByComparingTo("4");
        assertThat(c.path("resolucion").path("promedioMinutos").decimalValue()).isEqualByComparingTo("60");
        assertThat(c.path("porcentajeFueraDeHorario").decimalValue()).isEqualByComparingTo("33.33");
        JsonNode msj = m.path("mensajes");
        assertThat(msj.path("entrantes").asLong()).isEqualTo(3);
        assertThat(msj.path("salientes").asLong()).isEqualTo(3);
        assertThat(msj.path("automaticos").asLong()).isEqualTo(3);

        // Filtros por canal y por usuario.
        assertThat(metricas(sofia.token(), "&canal=CHAT_WEB").path("conversaciones").path("recibidas").asLong())
                .isZero();
        assertThat(metricas(sofia.token(), "&usuarioId=" + luis.id()).path("conversaciones").path("recibidas")
                .asLong()).isEqualTo(3);
        assertThat(metricas(sofia.token(), "&usuarioId=" + sofia.id()).path("conversaciones").path("recibidas")
                .asLong()).isZero();
        assertThat(get_(MA + "/metricas?desde=2026-02-01&hasta=2025-01-01", sofia.token()).estado()).isEqualTo(400);
    }

    @Test
    void cumplimientoDeResolucionDelPeriodo() {
        whatsappActivo();
        String conv = escribe("51987000001", "Ana", "Hola");
        String contacto = conversacion(conv).path("conversacion").path("contacto").path("id").asText();
        for (int i = 0; i < 10; i++) {
            String t = exigir(post_(TK, e.token(), Map.of("asunto", "Reclamo " + i, "contactoId", contacto,
                    "categoria", "RECLAMO", "prioridad", "MEDIA")), 201).path("id").asText();
            // Pasar a EN_PROCESO es la primera respuesta del ticket.
            exigir(patch_(TK + "/" + t + "/estado", e.token(), Map.of("estado", "EN_PROCESO")), 200);
            exigir(patch_(TK + "/" + t + "/estado", e.token(), Map.of("estado", "RESUELTO", "solucion", "Listo")), 200);
            if (i >= 8) {
                sqlEmpresa("UPDATE ticket_atencion SET cumple_resolucion = FALSE WHERE id = '" + t + "'");
            }
        }
        exigir(post_(TK, e.token(), Map.of("asunto", "Abierto", "contactoId", contacto, "categoria", "CAMBIO",
                "prioridad", "BAJA")), 201);

        JsonNode t = metricas(e.token(), "").path("tickets");
        assertThat(t.path("creados").asLong()).isEqualTo(11);
        assertThat(t.path("resueltos").asLong()).isEqualTo(10);
        assertThat(t.path("abiertosAlFinal").asLong()).isEqualTo(1);
        assertThat(t.path("cumplimientoResolucion").decimalValue()).isEqualByComparingTo("80.00");
        assertThat(t.path("cumplimientoPrimeraRespuesta").decimalValue()).isEqualByComparingTo("100.00");
        assertThat(metricas(e.token(), "&categoria=CAMBIO").path("tickets").path("creados").asLong()).isEqualTo(1);
        assertThat(metricas(e.token(), "&prioridad=URGENTE").path("tickets").path("creados").asLong()).isZero();
    }

    @Test
    void volumenDeMensajesFueraDeHorarioPorHora() {
        whatsappActivo();
        horarioDeTienda();
        for (int i = 0; i < 20; i++) {
            escribe("51987000001", "Ana", "Mensaje " + i, ultimaHora(20, i));
            escribe("51987000002", "Beto", "Mensaje " + i, ultimaHora(21, 30 + i));
        }
        LocalDate hoy = LocalDate.now(Fechas.ZONA);
        JsonNode v = exigir(get_(MA + "/metricas?desde=" + hoy.minusDays(30) + "&hasta=" + hoy, e.token()), 200)
                .path("volumen");
        List<Long> porHora = new java.util.ArrayList<>();
        v.path("porHora").forEach(h -> porHora.add(h.asLong()));
        assertThat(porHora).hasSize(24);
        assertThat(porHora.get(20)).isEqualTo(20);
        assertThat(porHora.get(21)).isEqualTo(20);
        assertThat(porHora.stream().mapToLong(Long::longValue).sum()).isEqualTo(40);
        long celdas = 0;
        for (JsonNode c : v.path("porDiaYHora")) {
            assertThat(c.path("hora").asInt()).isIn(20, 21);
            assertThat(c.path("dia").asInt()).isBetween(1, 7);
            celdas += c.path("mensajes").asLong();
        }
        assertThat(celdas).isEqualTo(40);
        JsonNode c = exigir(get_(MA + "/metricas?desde=" + hoy.minusDays(30) + "&hasta=" + hoy, e.token()), 200)
                .path("conversaciones");
        assertThat(c.path("porcentajeFueraDeHorario").decimalValue()).isEqualByComparingTo("100.00");
    }
}
