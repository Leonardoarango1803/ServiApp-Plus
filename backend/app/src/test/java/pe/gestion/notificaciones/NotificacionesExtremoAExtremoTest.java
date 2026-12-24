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

import jakarta.mail.Message;
import jakarta.mail.internet.MimeMessage;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.notificaciones.envios.ResumenesServicio;
import pe.gestion.soporte.CanalesDePrueba.CorreoDePrueba;
import pe.gestion.soporte.CanalesDePrueba.WhatsAppDePrueba;

/**
 * Cambio notificaciones-y-tributos, tarea 6.1: una tienda en el RMT con cronograma, declaración vencida, recibo por
 * vencer, alquiler vencido y factura de proveedor; dos usuarios con permisos distintos; resumen procesado dos veces,
 * un pago y una declaración marcada.
 */
class NotificacionesExtremoAExtremoTest extends PruebaNotificaciones {

    @Autowired
    CorreoDePrueba correo;

    @Autowired
    WhatsAppDePrueba whatsapp;

    @Autowired
    ResumenesServicio resumenes;

    @AfterEach
    void restaurar() {
        whatsapp.configurado.set(false);
    }

    private static String dias(int n) {
        return Fechas.hoy().plusDays(n).toString();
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

    private List<JsonNode> bandeja(String token) {
        return lista(exigir(get_(AVISOS, token), 200).path("avisos"));
    }

    @Test
    void tiendaConTributosAlquilerReciboYProveedor() throws Exception {
        whatsapp.configurado.set(true);
        // Tributos: RMT con cronograma; el IGV-Renta de hace dos meses ya venció.
        cronograma(periodo(-2), periodo(0));
        exigir(perfil(e.token(), "RMT", periodo(-2), false, false), 200);
        String igv = "IGV-Renta " + periodo(-2);
        // Recibo de luz que vence en dos días, local alquilado con cuota vencida y factura a crédito en dos días.
        String luz = gastoOk("nombre", "Luz del local", "categoria", "SERVICIOS", "frecuencia", "MENSUAL", "dia", 15,
                "mesInicio", mes(0), "forma", "RECIBO", "estimado", 180).path("id").asText();
        String recibo = obligacionId(luz, mes(0));
        exigir(recibo(recibo, "monto", 196.40, "vencimiento", dias(2)), 200);
        exigir(post_(ALQUILERES, e.token(), mapa("direccion", "PAGADO", "contraparte", "Inmobiliaria Sol",
                "espacio", "Local", "inicio", mes(-1) + "-01", "diaPago", 1, "renta", 2500)), 201);
        String rosita = proveedor("Confecciones Rosita");
        comprarOk(mapa("proveedorId", rosita, "fecha", dias(-13), "tipoComprobante", "FACTURA", "serie", "F001",
                "numero", "4521", "lineas", List.of(lineaCompra("Polo", 10, 18.40))));

        // Dueño (administrador) con correo y WhatsApp; contador solo con tributos y correo.
        String tel = "+5196" + e.ruc().substring(4);
        exigir(put_(AVISOS + "/preferencias", e.token(), Map.of("correo", true, "whatsapp", true, "telefono", tel,
                "acepto", true)), 200);
        // Los tributos son de toda la empresa: el contador los ve con acceso a todas las sedes.
        String contador = usuario("Contador", Set.of("NOTIFICACIONES:VER", "NOTIFICACIONES:TRIBUTOS",
                "CONFIGURACION:TODAS_LAS_SEDES"));
        String correoContador = "contador" + e.ruc() + "@empresa.test";
        exigir(put_(AVISOS + "/preferencias", contador, Map.of("correo", true)), 200);

        // Bandejas según permisos.
        List<JsonNode> delDuenio = bandeja(e.token());
        assertThat(delDuenio).extracting(a -> a.path("fuente").asText())
                .contains("TRIBUTO", "GASTO_FIJO", "ALQUILER", "CUENTA_POR_PAGAR");
        assertThat(delDuenio).anyMatch(a -> a.path("titulo").asText().equals("Pago de factura F001-4521")
                && a.path("contraparte").asText().equals("Confecciones Rosita"));
        assertThat(delDuenio.get(0).path("vencido").asBoolean()).isTrue();
        List<JsonNode> delContador = bandeja(contador);
        assertThat(delContador).isNotEmpty().allMatch(a -> a.path("fuente").asText().equals("TRIBUTO"));
        assertThat(delContador).anyMatch(a -> a.path("titulo").asText().equals(igv) && a.path("vencido").asBoolean());

        // Resumen procesado dos veces: un mensaje por usuario y canal.
        LocalDateTime siete = LocalDateTime.of(Fechas.hoy(), LocalTime.of(7, 5));
        resumenes.procesar(siete, List.of(e.id()));
        resumenes.procesar(siete.plusMinutes(15), List.of(e.id()));
        assertThat(correosA(e.adminCorreo())).singleElement().satisfies(m -> {
            String asunto = m.getSubject();
            assertThat(asunto).startsWith("Avisos de Empresa " + e.ruc());
        });
        assertThat(correosA(correoContador)).singleElement().satisfies(m ->
                assertThat(m.getSubject()).contains(delContador.stream().filter(a -> a.path("vencido").asBoolean())
                        .count() + " vencido"));
        synchronized (whatsapp.enviados) {
            assertThat(whatsapp.enviados.stream().filter(w -> w.telefono().equals(tel)).toList()).singleElement()
                    .satisfies(w -> {
                        assertThat(w.parametros().get(0)).isEqualTo("Empresa " + e.ruc());
                        assertThat(Integer.parseInt(w.parametros().get(1)) + Integer.parseInt(w.parametros().get(2)))
                                .isEqualTo(delDuenio.size());
                    });
        }
        List<JsonNode> registro = lista(exigir(get_(AVISOS + "/envios", e.token()), 200));
        assertThat(registro).hasSize(3).allMatch(r -> r.path("estado").asText().equals("ENVIADO"));
        assertThat(lista(exigir(get_(AVISOS + "/envios", contador), 200))).hasSize(1);

        // Pagar el recibo y marcar la declaración los resuelven.
        String banco = banco("BCP Tienda", 1000, null);
        pagarGastoOk(recibo, "monto", 196.40, "origen", "CUENTA", "cuentaId", banco);
        exigir(marcar(contador, "IGV_RENTA", periodo(-2).toString(), Fechas.hoy(), "750012345"), 200);
        assertThat(bandeja(e.token())).noneMatch(a -> a.path("fuente").asText().equals("GASTO_FIJO"))
                .noneMatch(a -> a.path("titulo").asText().equals(igv));
        assertThat(bandeja(contador)).noneMatch(a -> a.path("titulo").asText().equals(igv));
        JsonNode marcada = obligacion(contador, "IGV_RENTA", periodo(-2));
        assertThat(marcada.path("estado").asText()).isEqualTo("PRESENTADA");
        assertThat(marcada.path("fueraDePlazo").asBoolean()).isTrue();
    }
}
