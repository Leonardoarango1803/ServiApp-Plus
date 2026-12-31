package pe.gestion.mesaayuda;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;

import jakarta.mail.BodyPart;
import jakarta.mail.Message;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.internet.MimeMessage;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.notificaciones.envios.ResumenesServicio;
import pe.gestion.soporte.CanalesDePrueba.CorreoDePrueba;

/**
 * Cambio limitar-casos-por-responsable (#28): quien solo atiende ve y cambia sus casos y los que no tienen responsable;
 * quien supervisa, todos. La misma regla vale en la ficha, en la conversación y en los avisos.
 */
class TicketsPorResponsableTest extends PruebaMesaAyuda {

    private static final String AVISOS = "/api/v1/avisos";

    @Autowired
    ResumenesServicio resumenes;

    @Autowired
    CorreoDePrueba correo;

    private Usuario luis;
    private Usuario carmen;
    private String ana;

    private void equipo() {
        whatsappActivo();
        luis = usuarioCon("Luis", "MESA_AYUDA:ATENDER", "NOTIFICACIONES:VER");
        carmen = usuarioCon("Carmen", "MESA_AYUDA:ATENDER", "NOTIFICACIONES:VER");
        ana = contactoDe(escribe("51987111222", "Ana", "Hola"));
    }

    private String contactoDe(String conv) {
        return conversacion(conv).path("conversacion").path("contacto").path("id").asText();
    }

    private String caso(String token, String asunto, Usuario responsable) {
        return crear(token, asunto, responsable, "contactoId", ana).path("id").asText();
    }

    private JsonNode crear(String token, String asunto, Usuario responsable, Object... kv) {
        Map<String, Object> m = new HashMap<>(Map.of("asunto", asunto, "categoria", "RECLAMO", "prioridad", "ALTA"));
        if (responsable != null) m.put("responsableId", responsable.id());
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return exigir(post_(TK, token, m), 201);
    }

    private List<String> ids(JsonNode arreglo) {
        List<String> r = new ArrayList<>();
        arreglo.forEach(t -> r.add(t.path("id").asText()));
        return r;
    }

    private List<String> lista(String token, String consulta) {
        return ids(exigir(get_(TK + consulta, token), 200));
    }

    private List<String> titulosDeAvisos(String token) {
        List<String> r = new ArrayList<>();
        exigir(get_(AVISOS + "?fuente=TICKET_ATENCION", token), 200).path("avisos")
                .forEach(a -> r.add(a.path("titulo").asText()));
        return r;
    }

    private String avisoDe(String asunto) {
        for (JsonNode a : exigir(get_(AVISOS + "?fuente=TICKET_ATENCION", e.token()), 200).path("avisos")) {
            if (a.path("titulo").asText().endsWith(asunto)) return a.path("id").asText();
        }
        throw new AssertionError("No hay aviso de " + asunto);
    }

    private void vencido(String... casos) {
        sqlEmpresa("UPDATE ticket_atencion SET vence_resolucion = now() - interval '26 hours' WHERE id IN ('"
                + String.join("', '", casos) + "')");
    }

    private static void prohibido(Respuesta r) {
        assertThat(r.estado()).as(r.toString()).isEqualTo(403);
        assertThat(r.codigo()).isEqualTo("TICKET_DE_OTRO_USUARIO");
    }

    @Test
    void cadaQuienVeSusCasosYLosLibres() {
        equipo();
        String mio = caso(e.token(), "Cambio de talla", luis);
        String deCarmen = caso(e.token(), "Garantía de Carmen", carmen);
        String libre = caso(e.token(), "Consulta libre", null);

        assertThat(lista(luis.token(), "")).containsExactlyInAnyOrder(mio, libre);
        assertThat(lista(carmen.token(), "")).containsExactlyInAnyOrder(deCarmen, libre);
        assertThat(lista(e.token(), "")).containsExactlyInAnyOrder(mio, deCarmen, libre);
        // Filtrar por otra persona da una lista vacía, sin error; quien supervisa sí la ve.
        assertThat(lista(luis.token(), "?responsableId=" + carmen.id())).isEmpty();
        assertThat(lista(e.token(), "?responsableId=" + carmen.id())).containsExactly(deCarmen);
        assertThat(lista(luis.token(), "?texto=Carmen")).isEmpty();

        // Abrir, comentar o cambiar el de Carmen: 403 y el caso no cambia.
        prohibido(get_(TK + "/" + deCarmen, luis.token()));
        prohibido(post_(TK + "/" + deCarmen + "/comentarios", luis.token(), Map.of("texto", "Lo veo yo")));
        prohibido(patch_(TK + "/" + deCarmen + "/estado", luis.token(), Map.of("estado", "RESUELTO",
                "solucion", "Listo")));
        prohibido(patch_(TK + "/" + deCarmen, luis.token(), Map.of("prioridad", "BAJA")));
        prohibido(patch_(TK + "/" + deCarmen, luis.token(), Map.of("responsableId", luis.id())));
        JsonNode intacto = exigir(get_(TK + "/" + deCarmen, e.token()), 200);
        assertThat(intacto.path("estado").asText()).isEqualTo("NUEVO");
        assertThat(intacto.path("prioridad").asText()).isEqualTo("ALTA");
        assertThat(intacto.path("responsableId").asText()).isEqualTo(carmen.id());
        assertThat(intacto.path("eventos")).hasSize(1);
        assertThat(exigir(get_(TK + "/" + deCarmen, carmen.token()), 200).path("asunto").asText())
                .isEqualTo("Garantía de Carmen");

        // Haberlo creado no da acceso si el responsable es otra persona.
        JsonNode creado = crear(luis.token(), "Para Carmen", carmen, "contactoId", ana);
        assertThat(creado.path("responsableId").asText()).isEqualTo(carmen.id());
        prohibido(get_(TK + "/" + creado.path("id").asText(), luis.token()));

        // Comentar uno libre no lo asigna.
        JsonNode comentado = exigir(post_(TK + "/" + libre + "/comentarios", luis.token(),
                Map.of("texto", "El cliente vuelve el lunes")), 201);
        assertThat(comentado.path("responsableId").isValueNode()).isFalse();
        assertThat(comentado.path("eventos")).anyMatch(ev -> ev.path("detalle").asText()
                .equals("El cliente vuelve el lunes"));

        // La ficha del contacto muestra solo los casos que puede ver.
        assertThat(ids(exigir(get_(MA + "/contactos/" + ana, luis.token()), 200).path("tickets")))
                .containsExactlyInAnyOrder(mio, libre);
        assertThat(ids(exigir(get_(MA + "/contactos/" + ana, e.token()), 200).path("tickets")))
                .contains(mio, deCarmen, libre);
    }

    @Test
    void tomarPasarYCrearDesdeUnaConversacion() {
        equipo();
        String conv = conversacionDe("+51987111222");
        JsonNode suyo = crear(luis.token(), "Producto dañado", luis, "conversacionId", conv);
        String id = suyo.path("id").asText();
        assertThat(ids(conversacion(conv, luis.token()).path("tickets"))).containsExactly(id);

        // Lo pasa a Carmen: la respuesta lo trae por última vez y sale de su lista y de la conversación.
        JsonNode pasado = exigir(patch_(TK + "/" + id, luis.token(), Map.of("responsableId", carmen.id())), 200);
        assertThat(pasado.path("responsable").asText()).isEqualTo("Carmen");
        assertThat(pasado.path("eventos")).anyMatch(ev -> ev.path("tipo").asText().equals("RESPONSABLE")
                && ev.path("anterior").asText().equals("Luis") && ev.path("nuevo").asText().equals("Carmen")
                && ev.path("usuario").asText().equals("Luis"));
        assertThat(lista(luis.token(), "")).doesNotContain(id);
        assertThat(lista(carmen.token(), "")).contains(id);
        assertThat(conversacion(conv, luis.token()).path("tickets")).isEmpty();
        assertThat(ids(conversacion(conv, carmen.token()).path("tickets"))).containsExactly(id);
        prohibido(get_(TK + "/" + id, luis.token()));

        // Carmen lo deja libre y Luis lo toma.
        exigir(patch_(TK + "/" + id, carmen.token(), Map.of("sinResponsable", true)), 200);
        assertThat(lista(luis.token(), "")).contains(id);
        JsonNode tomado = exigir(patch_(TK + "/" + id, luis.token(), Map.of("responsableId", luis.id())), 200);
        assertThat(tomado.path("responsableId").asText()).isEqualTo(luis.id());
        assertThat(lista(carmen.token(), "")).doesNotContain(id);

        // No se crea un caso desde la conversación de otra persona.
        exigir(post_(CONV + "/" + conv + "/asignacion", carmen.token(), null), 200);
        int antes = lista(e.token(), "").size();
        Respuesta ajena = post_(TK, luis.token(), Map.of("asunto", "Reclamo", "categoria", "RECLAMO",
                "prioridad", "ALTA", "conversacionId", conv));
        assertThat(ajena.estado()).isEqualTo(403);
        assertThat(ajena.codigo()).isEqualTo("CONVERSACION_DE_OTRO_USUARIO");
        assertThat(ajena.toString()).doesNotContain("51987111222").doesNotContain("Ana");
        assertThat(lista(e.token(), "")).hasSize(antes);
        // Carmen y quien supervisa sí lo crean.
        crear(carmen.token(), "Reclamo", null, "conversacionId", conv);
        crear(e.token(), "Reclamo 2", null, "conversacionId", conv);
    }

    @Test
    void dosPersonasTomanElMismoCaso() throws Exception {
        equipo();
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        try {
            for (int vuelta = 0; vuelta < 5; vuelta++) {
                String libre = caso(e.token(), "Libre " + vuelta, null);
                Callable<Respuesta> deLuis = () -> patch_(TK + "/" + libre, luis.token(),
                        Map.of("responsableId", luis.id()));
                Callable<Respuesta> deCarmen = () -> patch_(TK + "/" + libre, carmen.token(),
                        Map.of("responsableId", carmen.id()));
                List<Respuesta> r = new ArrayList<>();
                for (Future<Respuesta> f : hilos.invokeAll(List.of(deLuis, deCarmen))) r.add(f.get());
                assertThat(r).as(r.toString()).filteredOn(x -> x.estado() == 200).hasSize(1);
                prohibido(r.stream().filter(x -> x.estado() != 200).findFirst().orElseThrow());
                String ganador = r.get(0).estado() == 200 ? luis.id() : carmen.id();
                assertThat(exigir(get_(TK + "/" + libre, e.token()), 200).path("responsableId").asText())
                        .isEqualTo(ganador);
            }
        } finally {
            hilos.shutdownNow();
        }
    }

    @Test
    void masDeDosMilCasosAjenosAntesQueUnoPropio() {
        equipo();
        String mio = caso(e.token(), "El mío", luis);
        String plantilla = caso(e.token(), "De Carmen", carmen);
        sqlEmpresa("INSERT INTO ticket_atencion (id, numero, asunto, contacto_id, categoria, prioridad, estado, "
                + "responsable_id, creado_en, vence_primera_respuesta, vence_resolucion) "
                + "SELECT gen_random_uuid(), 1000 + g, 'De Carmen ' || g, contacto_id, categoria, prioridad, estado, "
                + "responsable_id, now() + g * interval '1 second', vence_primera_respuesta, vence_resolucion "
                + "FROM ticket_atencion, generate_series(1, 2100) g WHERE id = '" + plantilla + "'");
        assertThat(lista(luis.token(), "")).containsExactly(mio);
        assertThat(lista(luis.token(), "?mios=true")).containsExactly(mio);
        assertThat(lista(e.token(), "")).hasSize(500);
    }

    @Test
    void avisosDelResponsableYDeQuienSupervisa() throws Exception {
        equipo();
        String mio = caso(e.token(), "Cambio de talla", luis);
        String deCarmen = caso(e.token(), "Garantía de Carmen", carmen);
        String libre = caso(e.token(), "Consulta libre", null);
        vencido(mio, deCarmen, libre);

        assertThat(titulosDeAvisos(luis.token())).hasSize(2)
                .anyMatch(t -> t.endsWith("Cambio de talla")).anyMatch(t -> t.endsWith("Consulta libre"));
        assertThat(titulosDeAvisos(carmen.token())).hasSize(2)
                .anyMatch(t -> t.endsWith("Garantía de Carmen")).anyMatch(t -> t.endsWith("Consulta libre"));
        assertThat(titulosDeAvisos(e.token())).hasSize(3);

        // El contador y los totales no cuentan el aviso de otra persona.
        assertThat(exigir(get_(AVISOS + "/cantidad-no-leidos", luis.token()), 200).path("noLeidos").asInt())
                .isEqualTo(2);
        JsonNode bandeja = exigir(get_(AVISOS, luis.token()), 200);
        assertThat(bandeja.path("totales")).anySatisfy(t -> {
            assertThat(t.path("fuente").asText()).isEqualTo("TICKET_ATENCION");
            assertThat(t.path("cantidad").asInt()).isEqualTo(2);
        });

        // Marcar o descartar por su id el aviso de Carmen no hace nada: 0 marcados y 404.
        String avisoCarmen = avisoDe("Garantía de Carmen");
        assertThat(exigir(post_(AVISOS + "/lectura", luis.token(), Map.of("ids", List.of(avisoCarmen))), 200)
                .path("marcados").asInt()).isZero();
        assertThat(post_(AVISOS + "/" + avisoCarmen + "/descarte", luis.token(), null).estado()).isEqualTo(404);
        assertThat(titulosDeAvisos(carmen.token())).anyMatch(t -> t.endsWith("Garantía de Carmen"));
        assertThat(exigir(get_(AVISOS + "/cantidad-no-leidos", carmen.token()), 200).path("noLeidos").asInt())
                .isEqualTo(2);

        // El resumen diario de Luis trae su caso y el libre, no el de Carmen.
        String correoLuis = "luis" + e.ruc() + "@empresa.test";
        exigir(put_(AVISOS + "/preferencias", luis.token(), Map.of("correo", true)), 200);
        resumenes.procesar(LocalDateTime.of(Fechas.hoy(), LocalTime.of(23, 0)), List.of(e.id()));
        MimeMessage m = correosA(correoLuis);
        String cuerpo = texto(m);
        assertThat(cuerpo).contains("Cambio de talla", "Consulta libre").doesNotContain("Garantía de Carmen");

        // Carmen pasa su caso vencido a Luis: el aviso cambia de bandeja.
        exigir(patch_(TK + "/" + deCarmen, carmen.token(), Map.of("responsableId", luis.id())), 200);
        assertThat(titulosDeAvisos(luis.token())).hasSize(3).anyMatch(t -> t.endsWith("Garantía de Carmen"));
        assertThat(titulosDeAvisos(carmen.token())).singleElement().matches(t -> t.endsWith("Consulta libre"));
        assertThat(post_(AVISOS + "/" + avisoCarmen + "/descarte", luis.token(), null).estado()).isEqualTo(204);
        assertThat(titulosDeAvisos(luis.token())).noneMatch(t -> t.endsWith("Garantía de Carmen"));
    }

    @Test
    void minutosDeEspera() {
        equipo();
        assertThat(exigir(get_(CONV, luis.token()), 200).path("minutosEspera").asInt()).isEqualTo(30);
        assertThat(exigir(get_(MA + "/configuracion", e.token()), 200).path("minutosEspera").asInt()).isEqualTo(30);
        for (int malo : new int[] {0, 1441}) {
            assertThat(patch_(MA + "/configuracion", e.token(), Map.of("minutosEspera", malo)).estado())
                    .isEqualTo(400);
        }
        assertThat(exigir(get_(CONV, luis.token()), 200).path("minutosEspera").asInt()).isEqualTo(30);
        exigir(patch_(MA + "/configuracion", e.token(), Map.of("minutosEspera", 45)), 200);
        assertThat(exigir(get_(CONV, luis.token()), 200).path("minutosEspera").asInt()).isEqualTo(45);
        assertThat(get_(MA + "/configuracion", luis.token()).estado()).isEqualTo(403);
        assertThat(patch_(MA + "/configuracion", luis.token(), Map.of("minutosEspera", 10)).estado()).isEqualTo(403);
    }

    // ---------- Correo del resumen ----------

    private MimeMessage correosA(String destino) {
        synchronized (correo.enviados) {
            List<MimeMessage> r = correo.enviados.stream().filter(m -> {
                try {
                    return m.getRecipients(Message.RecipientType.TO)[0].toString().equals(destino);
                } catch (Exception ex) {
                    throw new IllegalStateException(ex);
                }
            }).toList();
            assertThat(r).hasSize(1);
            return r.get(0);
        }
    }

    private static String texto(Part p) throws Exception {
        Object contenido = p.getContent();
        if (contenido instanceof String t) return p.isMimeType("text/html") ? null : t;
        if (contenido instanceof Multipart mp) {
            for (int i = 0; i < mp.getCount(); i++) {
                BodyPart b = mp.getBodyPart(i);
                String t = texto(b);
                if (t != null) return t;
            }
        }
        return null;
    }
}
