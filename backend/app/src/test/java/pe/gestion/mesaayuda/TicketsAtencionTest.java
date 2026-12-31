package pe.gestion.mesaayuda;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** Tareas 5.1 a 5.3: tickets, plazos (SLA), proceso periódico, avisos y consulta. */
class TicketsAtencionTest extends PruebaMesaAyuda {

    private JsonNode crear(String token, Object... kv) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return exigir(post_(TK, token, m), 201);
    }

    private JsonNode estado(String ticket, String token, String estado, String solucion) {
        Map<String, Object> m = new HashMap<>(Map.of("estado", estado));
        if (solucion != null) m.put("solucion", solucion);
        return exigir(patch_(TK + "/" + ticket + "/estado", token, m), 200);
    }

    private static OffsetDateTime fecha(JsonNode n) {
        return OffsetDateTime.parse(n.asText());
    }

    /** La duración, con un margen de un segundo por la precisión de las fechas guardadas. */
    private static void cerca(Duration real, Duration esperada) {
        assertThat(real).isBetween(esperada.minusSeconds(1), esperada.plusSeconds(1));
    }

    private String contacto(String conv) {
        return conversacion(conv).path("conversacion").path("contacto").path("id").asText();
    }

    @Test
    void ticketDesdeUnaConversacionConCategoriasYEstados() {
        whatsappActivo();
        Usuario luis = agente("Luis");
        String conv = escribe("51987111222", "Ana", "El producto llegó dañado");

        JsonNode t = crear(luis.token(), "asunto", "Producto llegó dañado", "conversacionId", conv,
                "categoria", "RECLAMO", "prioridad", "ALTA", "descripcion", "La caja vino abierta");
        assertThat(t.path("numero").asText()).isEqualTo("TK-000001");
        assertThat(t.path("estado").asText()).isEqualTo("NUEVO");
        assertThat(t.path("conversacionId").asText()).isEqualTo(conv);
        assertThat(t.path("contacto").path("id").asText()).isEqualTo(contacto(conv));
        assertThat(t.path("eventos").get(0).path("tipo").asText()).isEqualTo("CREADO");
        assertThat(conversacion(conv).path("tickets").get(0).path("numero").asText()).isEqualTo("TK-000001");

        // Categoría propia y categoría inactiva.
        exigir(post_("/api/v1/listas/CATEGORIA_TICKET", e.token(), Map.of("codigo", "ENVIO_RETRASADO",
                "nombre", "Envío retrasado")), 201);
        JsonNode propio = crear(luis.token(), "asunto", "No llega", "contactoId", contacto(conv),
                "categoria", "ENVIO_RETRASADO", "prioridad", "MEDIA");
        assertThat(propio.path("numero").asText()).isEqualTo("TK-000002");
        assertThat(propio.path("categoria").asText()).isEqualTo("ENVIO_RETRASADO");
        exigir(patch_("/api/v1/listas/CATEGORIA_TICKET/items/CONSULTA", e.token(), Map.of("activo", false)), 200);
        assertThat(post_(TK, luis.token(), Map.of("asunto", "Duda", "contactoId", contacto(conv), "categoria",
                "CONSULTA", "prioridad", "BAJA")).estado()).isEqualTo(400);
        assertThat(post_(TK, luis.token(), Map.of("asunto", "Duda", "contactoId", contacto(conv), "categoria",
                "RECLAMO", "prioridad", "ALTISIMA")).estado()).isEqualTo(400);
        // Un error no consume número.
        assertThat(crear(luis.token(), "asunto", "Otro", "contactoId", contacto(conv), "categoria", "CAMBIO",
                "prioridad", "BAJA").path("numero").asText()).isEqualTo("TK-000003");

        // Estados: resolver exige la solución; se reabre; cerrado no cambia.
        String id = t.path("id").asText();
        Respuesta sinSolucion = patch_(TK + "/" + id + "/estado", luis.token(), Map.of("estado", "RESUELTO"));
        assertThat(sinSolucion.estado()).isEqualTo(400);
        estado(id, luis.token(), "RESUELTO", "Se cambió el producto");
        JsonNode reabierto = estado(id, luis.token(), "EN_PROCESO", null);
        assertThat(reabierto.path("resueltoEn").isValueNode()).isFalse();
        estado(id, luis.token(), "RESUELTO", "Se cambió el producto");
        JsonNode cerrado = estado(id, luis.token(), "CERRADO", null);
        assertThat(cerrado.path("cerradoEn").isValueNode()).isTrue();
        Respuesta inmutable = patch_(TK + "/" + id + "/estado", luis.token(), Map.of("estado", "EN_PROCESO"));
        assertThat(inmutable.estado()).isEqualTo(409);
        assertThat(inmutable.codigo()).isEqualTo("TICKET_CERRADO");
        assertThat(patch_(TK + "/" + id, luis.token(), Map.of("prioridad", "BAJA")).codigo()).isEqualTo("TICKET_CERRADO");
        Respuesta salto = patch_(TK + "/" + propio.path("id").asText() + "/estado", luis.token(),
                Map.of("estado", "CERRADO"));
        assertThat(salto.codigo()).isEqualTo("TRANSICION_INVALIDA");
    }

    @Test
    void plazosPausaPrimeraRespuestaEHistorial() {
        whatsappActivo();
        Usuario luis = agente("Luis");
        Usuario carmen = agente("Carmen");
        String conv = escribe("51987111222", "Ana", "Hola");
        String ana = contacto(conv);

        // Plazos de un ticket urgente: 1 h y 8 h desde la creación.
        JsonNode urgente = crear(luis.token(), "asunto", "Cobro duplicado", "contactoId", ana, "categoria", "RECLAMO",
                "prioridad", "URGENTE");
        OffsetDateTime creado = fecha(urgente.path("creadoEn"));
        cerca(Duration.between(creado, fecha(urgente.path("vencePrimeraRespuesta"))), Duration.ofHours(1));
        cerca(Duration.between(creado, fecha(urgente.path("venceResolucion"))), Duration.ofHours(8));
        // Cambiar la prioridad recalcula desde la creación.
        JsonNode media = exigir(patch_(TK + "/" + urgente.path("id").asText(), luis.token(),
                Map.of("prioridad", "MEDIA")), 200);
        cerca(Duration.between(creado, fecha(media.path("venceResolucion"))), Duration.ofHours(72));

        // La espera de 10 horas corre la resolución 10 horas; la primera respuesta no se pausa.
        JsonNode alta = crear(luis.token(), "asunto", "Garantía", "contactoId", ana, "categoria", "GARANTIA",
                "prioridad", "ALTA");
        String altaId = alta.path("id").asText();
        OffsetDateTime antes = fecha(alta.path("venceResolucion"));
        estado(altaId, luis.token(), "EN_ESPERA", null);
        sqlEmpresa("UPDATE ticket_atencion SET pausado_desde = pausado_desde - interval '10 hours' WHERE id = '"
                + altaId + "'");
        JsonNode reanudado = estado(altaId, luis.token(), "EN_PROCESO", null);
        Duration corrida = Duration.between(antes, fecha(reanudado.path("venceResolucion")));
        assertThat(corrida).isBetween(Duration.ofHours(10).minusSeconds(1), Duration.ofHours(10).plusSeconds(5));
        cerca(Duration.between(fecha(alta.path("vencePrimeraRespuesta")), fecha(reanudado.path("vencePrimeraRespuesta"))),
                Duration.ZERO);
        assertThat(reanudado.path("cumplePrimeraRespuesta").asBoolean()).isTrue();

        // Primera respuesta tardía: un ticket urgente creado hace 90 minutos se responde por la conversación.
        JsonNode tarde = crear(luis.token(), "asunto", "No funciona", "conversacionId", conv, "categoria", "GARANTIA",
                "prioridad", "URGENTE");
        String tardeId = tarde.path("id").asText();
        sqlEmpresa("UPDATE ticket_atencion SET creado_en = creado_en - interval '90 minutes', "
                + "vence_primera_respuesta = vence_primera_respuesta - interval '90 minutes', "
                + "vence_resolucion = vence_resolucion - interval '90 minutes' WHERE id = '" + tardeId + "'");
        responder(conv, luis.token(), "texto", "Lo revisamos ahora");
        JsonNode respondido = exigir(get_(TK + "/" + tardeId, luis.token()), 200);
        assertThat(respondido.path("primeraRespuestaEn").isValueNode()).isTrue();
        assertThat(respondido.path("cumplePrimeraRespuesta").asBoolean()).isFalse();
        assertThat(respondido.path("cumplePrimeraRespuesta").isValueNode()).isTrue();

        // El proceso marca la resolución vencida como incumplida, y queda así aunque se resuelva.
        sqlEmpresa("UPDATE ticket_atencion SET vence_resolucion = now() - interval '1 minute' WHERE id = '"
                + tardeId + "'");
        assertThat(procesar(OffsetDateTime.now()).ticketsActualizados()).isGreaterThanOrEqualTo(1);
        estado(tardeId, luis.token(), "RESUELTO", "Se reemplazó");
        JsonNode resuelto = exigir(get_(TK + "/" + tardeId, luis.token()), 200);
        assertThat(resuelto.path("cumpleResolucion").asBoolean()).isFalse();
        assertThat(resuelto.path("eventos")).anyMatch(ev -> ev.path("tipo").asText().equals("PLAZO_INCUMPLIDO"));

        // Cierre automático a los 7 días de resuelto.
        sqlEmpresa("UPDATE ticket_atencion SET resuelto_en = now() - interval '8 days' WHERE id = '" + tardeId + "'");
        procesar(OffsetDateTime.now());
        assertThat(exigir(get_(TK + "/" + tardeId, luis.token()), 200).path("estado").asText()).isEqualTo("CERRADO");

        // Historial de responsable y comentarios. Al pasarlo a Carmen, Luis lo ve por última vez en la respuesta
        // (cambio limitar-casos-por-responsable).
        exigir(patch_(TK + "/" + altaId, luis.token(), Map.of("responsableId", luis.id())), 200);
        exigir(post_(TK + "/" + altaId + "/comentarios", luis.token(), Map.of("texto", "El cliente mandó fotos")), 201);
        JsonNode pasado = exigir(patch_(TK + "/" + altaId, luis.token(), Map.of("responsableId", carmen.id())), 200);
        assertThat(get_(TK + "/" + altaId, luis.token()).codigo()).isEqualTo("TICKET_DE_OTRO_USUARIO");
        List<JsonNode> eventos = new ArrayList<>();
        pasado.path("eventos").forEach(eventos::add);
        assertThat(eventos).anyMatch(ev -> ev.path("tipo").asText().equals("RESPONSABLE")
                && ev.path("anterior").asText().equals("Luis") && ev.path("nuevo").asText().equals("Carmen")
                && ev.path("usuario").asText().equals("Luis") && !ev.path("fecha").isNull());
        assertThat(eventos).anyMatch(ev -> ev.path("tipo").asText().equals("COMENTARIO")
                && ev.path("detalle").asText().equals("El cliente mandó fotos"));
        assertThat(meta.mensajes()).noneMatch(p -> p.cuerpo().contains("El cliente mandó fotos"));
    }

    @Test
    void avisosYFiltroDeMisVencidos() {
        whatsappActivo();
        // La bandeja de avisos exige NOTIFICACIONES:VER; la fuente de tickets, además, ATENDER.
        Usuario luis = usuarioCon("Luis", "MESA_AYUDA:ATENDER", "NOTIFICACIONES:VER");
        Usuario carmen = agente("Carmen");
        String conv = escribe("51987111222", "Ana", "Hola");
        String ana = contacto(conv);
        String mio = crear(luis.token(), "asunto", "Cambio de talla", "contactoId", ana, "categoria", "CAMBIO",
                "prioridad", "ALTA", "responsableId", luis.id()).path("id").asText();
        String deCarmen = crear(luis.token(), "asunto", "Reclamo", "contactoId", ana, "categoria", "RECLAMO",
                "prioridad", "ALTA", "responsableId", carmen.id()).path("id").asText();
        String alDia = crear(luis.token(), "asunto", "Consulta", "contactoId", ana, "categoria", "CONSULTA",
                "prioridad", "BAJA", "responsableId", luis.id()).path("id").asText();
        estado(mio, luis.token(), "EN_PROCESO", null);
        // Vencidos desde ayer: el aviso compara por fecha (con 2 horas, antes de las 2 a. m. salía vencido y luego no).
        sqlEmpresa("UPDATE ticket_atencion SET vence_resolucion = now() - interval '26 hours' WHERE id IN ('" + mio
                + "', '" + deCarmen + "')");

        JsonNode avisos = exigir(get_("/api/v1/avisos?fuente=TICKET_ATENCION", luis.token()), 200).path("avisos");
        List<String> titulos = new ArrayList<>();
        avisos.forEach(a -> titulos.add(a.path("titulo").asText()));
        // El aviso del ticket de Carmen le llega a ella, no a Luis (cambio limitar-casos-por-responsable).
        assertThat(titulos).singleElement().matches(t -> t.endsWith("Cambio de talla") && t.startsWith("TK-"));
        assertThat(avisos.get(0).path("vencido").asBoolean()).isTrue();
        assertThat(avisos.get(0).path("contraparte").asText()).isEqualTo("Ana");
        Usuario cajero = usuarioCon("Cajero", "VENTAS:VER", "NOTIFICACIONES:VER");
        JsonNode sinPermiso = exigir(get_("/api/v1/avisos", cajero.token()), 200).path("avisos");
        sinPermiso.forEach(a -> assertThat(a.path("fuente").asText()).isNotEqualTo("TICKET_ATENCION"));

        JsonNode misVencidos = exigir(get_(TK + "?mios=true&vencidos=true", luis.token()), 200);
        assertThat(misVencidos).hasSize(1);
        assertThat(misVencidos.get(0).path("id").asText()).isEqualTo(mio);
        assertThat(misVencidos.get(0).path("vencido").asBoolean()).isTrue();
        JsonNode todos = exigir(get_(TK, luis.token()), 200);
        assertThat(todos).hasSize(2);
        assertThat(todos.get(1).path("id").asText()).isEqualTo(alDia);
        assertThat(exigir(get_(TK + "?texto=talla", luis.token()), 200)).hasSize(1);
        assertThat(exigir(get_(TK + "?categoria=RECLAMO", luis.token()), 200)).isEmpty();
        assertThat(exigir(get_(TK + "?categoria=RECLAMO", carmen.token()), 200)).hasSize(1);
        assertThat(exigir(get_(TK, e.token()), 200)).hasSize(3);
        assertThat(exigir(get_(TK + "?contactoId=" + ana + "&estado=EN_PROCESO", luis.token()), 200)).hasSize(1);
    }
}
