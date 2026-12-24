package pe.gestion.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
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
import pe.gestion.soporte.CanalesDePrueba.WhatsAppDePrueba;

/**
 * Cambio notificaciones-y-tributos, tareas 5.1 a 5.3: preferencias, canales de la plataforma con dobles de prueba y
 * resumen diario idempotente con reintentos.
 */
class ResumenesTest extends PruebaNotificaciones {

    private static final String PREFERENCIAS = AVISOS + "/preferencias";
    private static final String CANALES = "/api/v1/plataforma/notificaciones";

    @Autowired
    CorreoDePrueba correo;

    @Autowired
    WhatsAppDePrueba whatsapp;

    @Autowired
    ResumenesServicio resumenes;

    @AfterEach
    void restaurarCanales() {
        whatsapp.configurado.set(false);
        whatsapp.fallosPendientes.set(0);
        correo.fallosPendientes.set(0);
    }

    private static String dias(int n) {
        return Fechas.hoy().plusDays(n).toString();
    }

    private LocalDateTime a(String hora) {
        return LocalDateTime.of(Fechas.hoy(), LocalTime.parse(hora));
    }

    private int procesar(String hora) {
        return resumenes.procesar(a(hora), List.of(e.id())).envios();
    }

    private List<MimeMessage> correosA(String destino) {
        synchronized (correo.enviados) {
            return correo.enviados.stream().filter(m -> {
                try {
                    return m.getRecipients(Message.RecipientType.TO)[0].toString().equals(destino);
                } catch (Exception ex) {
                    throw new IllegalStateException(ex);
                }
            }).toList();
        }
    }

    private List<WhatsAppDePrueba.Mensaje> whatsappsA(String telefono) {
        synchronized (whatsapp.enviados) {
            return whatsapp.enviados.stream().filter(m -> m.telefono().equals(telefono)).toList();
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

    private List<JsonNode> envios(String token) {
        return lista(exigir(get_(AVISOS + "/envios", token), 200));
    }

    /** Un vencido (deuda con proveedor de ayer) y dos recibos por vencer. */
    private void tresAvisos() {
        String p = proveedor("Confecciones Rosita");
        exigir(post_("/api/v1/cuentas-por-pagar/deudas-iniciales", e.token(), mapa("proveedorId", p, "monto", 640,
                "emision", dias(-20), "vencimiento", dias(-1), "nota", "Saldo del cuaderno")), 201);
        for (Object[] g : new Object[][] {{"Luz del local", 196.40, 1}, {"Agua", 58, 2}}) {
            String id = gastoOk("nombre", g[0], "categoria", "SERVICIOS", "frecuencia", "MENSUAL", "dia", 15,
                    "mesInicio", mes(0), "forma", "RECIBO", "estimado", 100).path("id").asText();
            exigir(recibo(obligacionId(id, mes(0)), "monto", g[1], "vencimiento", dias((Integer) g[2])), 200);
        }
    }

    // ---------- 5.1 Preferencias ----------

    @Test
    void preferenciasConConsentimientoParaWhatsApp() {
        JsonNode p = exigir(get_(PREFERENCIAS, e.token()), 200);
        assertThat(p.path("correo").asBoolean()).isFalse();
        assertThat(p.path("whatsapp").asBoolean()).isFalse();

        Respuesta sinConsentimiento = put_(PREFERENCIAS, e.token(), Map.of("whatsapp", true, "telefono", "+51987654321"));
        assertThat(sinConsentimiento.estado()).isEqualTo(400);
        assertThat(sinConsentimiento.cuerpo().toString()).contains("acepto");
        assertThat(put_(PREFERENCIAS, e.token(), Map.of("whatsapp", true, "telefono", "+51887654321", "acepto", true))
                .estado()).isEqualTo(400);
        assertThat(put_(PREFERENCIAS, e.token(), Map.of("whatsapp", true, "acepto", true)).estado()).isEqualTo(400);

        p = exigir(put_(PREFERENCIAS, e.token(), Map.of("whatsapp", true, "telefono", "+51987654321", "acepto", true,
                "correo", true)), 200);
        assertThat(p.path("whatsapp").asBoolean()).isTrue();
        assertThat(p.path("correo").asBoolean()).isTrue();
        assertThat(p.path("telefono").asText()).isEqualTo("+51987654321");
        assertThat(p.path("consentimientoEn").asText()).isNotBlank();

        p = exigir(put_(PREFERENCIAS, e.token(), Map.of("whatsapp", false)), 200);
        assertThat(p.path("whatsapp").asBoolean()).isFalse();
        assertThat(p.path("telefono").asText()).isEqualTo("+51987654321");
        assertThat(p.path("correo").asBoolean()).isTrue();

        // Las preferencias son de cada usuario.
        String cajero = usuario("Cajero", Set.of("NOTIFICACIONES:VER"));
        assertThat(exigir(get_(PREFERENCIAS, cajero), 200).path("correo").asBoolean()).isFalse();
        assertThat(get_(PREFERENCIAS, usuario("Vendedor", Set.of("VENTAS:VER"))).estado()).isEqualTo(403);
    }

    // ---------- 5.2 Canales de la plataforma ----------

    @Test
    void canalesDeLaPlataformaYMensajeDePrueba() {
        List<JsonNode> canales = lista(exigir(get_(CANALES + "/canales", tokenOperador()), 200));
        assertThat(canales).extracting(c -> c.path("canal").asText()).containsExactly("CORREO", "WHATSAPP");
        assertThat(canales.get(0).path("configurado").asBoolean()).isTrue();
        assertThat(canales.get(0).path("origen").asText()).isEqualTo("av***@plataforma.test");
        assertThat(canales.get(1).path("configurado").asBoolean()).isFalse();
        assertThat(canales.toString()).doesNotContain("token");
        assertThat(get_(CANALES + "/canales", e.token()).estado()).isEqualTo(403);

        String destino = "prueba" + e.ruc() + "@destino.test";
        exigir(post_(CANALES + "/envio-prueba", tokenOperador(), Map.of("canal", "CORREO", "destino", destino)), 200);
        assertThat(correosA(destino)).hasSize(1);
        Respuesta sinWhatsApp = post_(CANALES + "/envio-prueba", tokenOperador(),
                Map.of("canal", "WHATSAPP", "destino", "+51987654321"));
        assertThat(sinWhatsApp.estado()).isEqualTo(422);
        assertThat(sinWhatsApp.codigo()).isEqualTo("CANAL_NO_CONFIGURADO");
        assertThat(post_(CANALES + "/envio-prueba", tokenOperador(), Map.of("canal", "CORREO", "destino", "nada")).estado())
                .isEqualTo(400);

        whatsapp.configurado.set(true);
        String tel = "+5198" + e.ruc().substring(4);
        exigir(post_(CANALES + "/envio-prueba", tokenOperador(), Map.of("canal", "WHATSAPP", "destino", tel)), 200);
        assertThat(whatsappsA(tel)).singleElement().satisfies(m ->
                assertThat(m.parametros()).containsExactly("Prueba de la plataforma", "0", "1", "Mensaje de prueba"));
        assertThat(lista(exigir(get_(CANALES + "/canales", tokenOperador()), 200)).get(1).path("origen").asText())
                .isEqualTo("+51 91*****78");
    }

    // ---------- 5.3 Resumen diario ----------

    @Test
    void resumenDeLaMananaPorCorreoYWhatsApp() throws Exception {
        whatsapp.configurado.set(true);
        tresAvisos();
        String tel = "+5199" + e.ruc().substring(4);
        exigir(put_(PREFERENCIAS, e.token(), Map.of("correo", true, "whatsapp", true, "telefono", tel, "acepto", true)),
                200);

        assertThat(procesar("06:59")).isZero();
        assertThat(correosA(e.adminCorreo())).isEmpty();
        assertThat(procesar("07:00")).isEqualTo(2);

        assertThat(correosA(e.adminCorreo())).singleElement().satisfies(m -> {
            assertThat(m.getSubject()).isEqualTo("Avisos de Empresa " + e.ruc() + ": 1 vencido y 2 por vencer");
            assertThat(m.getFrom()[0].toString()).isEqualTo("avisos@plataforma.test");
            String cuerpo = texto(m);
            assertThat(cuerpo).contains("Empresa " + e.ruc(), "VENCIDO", "Confecciones Rosita", "S/ 640.00",
                    "Luz del local — S/ 196.40", "Agua — S/ 58.00", "https://app.plataforma.test");
            assertThat(cuerpo.indexOf("Confecciones Rosita")).isLessThan(cuerpo.indexOf("Luz del local"));
        });
        assertThat(whatsappsA(tel)).singleElement().satisfies(w -> {
            assertThat(w.parametros()).hasSize(4);
            assertThat(w.parametros().subList(0, 3)).containsExactly("Empresa " + e.ruc(), "1", "2");
            assertThat(w.parametros().get(3)).contains("Luz del local", " · ").doesNotContain("196", "\n");
        });

        List<JsonNode> registro = envios(e.token());
        assertThat(registro).hasSize(2).allSatisfy(r -> {
            assertThat(r.path("estado").asText()).isEqualTo("ENVIADO");
            assertThat(r.path("intentos").asInt()).isEqualTo(1);
            assertThat(r.path("vencidos").asInt()).isEqualTo(1);
            assertThat(r.path("porVencer").asInt()).isEqualTo(2);
        });
        assertThat(registro).extracting(r -> r.path("destino").asText())
                .containsExactlyInAnyOrder(e.adminCorreo().substring(0, 2) + "***@empresa.test",
                        "+51 99*****" + tel.substring(tel.length() - 2));

        // La tarea repetida el mismo día no envía otra vez.
        assertThat(procesar("07:15")).isZero();
        assertThat(correosA(e.adminCorreo())).hasSize(1);
        assertThat(whatsappsA(tel)).hasSize(1);
    }

    @Test
    void sinAvisosOSinCanalQuedaOmitido() {
        String cajero = usuario("Cajero", Set.of("NOTIFICACIONES:VER"));
        exigir(put_(PREFERENCIAS, cajero, Map.of("correo", true)), 200);
        tresAvisos();
        exigir(put_(PREFERENCIAS, e.token(), Map.of("whatsapp", true, "telefono", "+51987654321", "acepto", true)), 200);

        assertThat(procesar("08:00")).isEqualTo(2);
        assertThat(correosA("cajero" + e.ruc() + "@empresa.test")).isEmpty();
        List<JsonNode> todos = envios(e.token());
        assertThat(todos).hasSize(2);
        assertThat(todos).filteredOn(r -> r.path("canal").asText().equals("CORREO")).singleElement().satisfies(r -> {
            assertThat(r.path("estado").asText()).isEqualTo("OMITIDO");
            assertThat(r.path("motivo").asText()).isEqualTo("Sin avisos");
            assertThat(r.path("usuario").asText()).isEqualTo("Cajero");
        });
        assertThat(todos).filteredOn(r -> r.path("canal").asText().equals("WHATSAPP")).singleElement().satisfies(r -> {
            assertThat(r.path("estado").asText()).isEqualTo("OMITIDO");
            assertThat(r.path("motivo").asText()).contains("no configurado");
        });
        // El cajero solo ve su propio registro.
        assertThat(envios(cajero)).singleElement()
                .satisfies(r -> assertThat(r.path("canal").asText()).isEqualTo("CORREO"));
    }

    @Test
    void whatsAppCaidoSeReintentaHastaTresIntentos() {
        whatsapp.configurado.set(true);
        whatsapp.fallosPendientes.set(2);
        tresAvisos();
        String tel = "+5197" + e.ruc().substring(4);
        exigir(put_(PREFERENCIAS, e.token(), Map.of("whatsapp", true, "telefono", tel, "acepto", true)), 200);

        procesar("07:00");
        assertThat(envios(e.token())).singleElement().satisfies(r -> {
            assertThat(r.path("estado").asText()).isEqualTo("FALLIDO");
            assertThat(r.path("motivo").asText()).contains("503");
        });
        procesar("07:15");
        procesar("07:30");
        assertThat(envios(e.token())).singleElement().satisfies(r -> {
            assertThat(r.path("estado").asText()).isEqualTo("ENVIADO");
            assertThat(r.path("intentos").asInt()).isEqualTo(3);
        });
        assertThat(whatsappsA(tel)).hasSize(1);
        assertThat(procesar("07:45")).isZero();

        // Un cuarto intento no ocurre aunque siga fallando.
        exigir(put_(PREFERENCIAS, e.token(), Map.of("correo", true)), 200);
        correo.fallosPendientes.set(5);
        procesar("08:00");
        procesar("08:15");
        procesar("08:30");
        assertThat(procesar("08:45")).isZero();
        assertThat(envios(e.token())).filteredOn(r -> r.path("canal").asText().equals("CORREO")).singleElement()
                .satisfies(r -> {
                    assertThat(r.path("estado").asText()).isEqualTo("FALLIDO");
                    assertThat(r.path("intentos").asInt()).isEqualTo(3);
                });
    }

    @Test
    void horaDeLaEmpresaYModuloDesactivado() {
        tresAvisos();
        exigir(put_(PREFERENCIAS, e.token(), Map.of("correo", true)), 200);
        exigir(put_(AVISOS + "/configuracion", e.token(), Map.of("horaResumen", "09:30")), 200);
        assertThat(procesar("09:00")).isZero();

        modulo("NOTIFICACIONES", false);
        assertThat(procesar("10:00")).isZero();
        assertThat(correosA(e.adminCorreo())).isEmpty();
        assertThat(get_(AVISOS, e.token()).estado()).isEqualTo(403);
        assertThat(get_(PREFERENCIAS, e.token()).estado()).isEqualTo(403);

        modulo("NOTIFICACIONES", true);
        JsonNode r = exigir(post_(CANALES + "/procesamiento?empresaId=" + e.id() + "&momento=" + a("10:00"),
                tokenOperador(), null), 200);
        assertThat(r.path("envios").asInt()).isEqualTo(1);
        assertThat(correosA(e.adminCorreo())).hasSize(1);
    }
}
