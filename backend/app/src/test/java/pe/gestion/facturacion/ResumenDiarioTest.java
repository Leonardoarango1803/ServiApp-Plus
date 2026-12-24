package pe.gestion.facturacion;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.facturacion.proveedores.ProveedorSimulado;

/**
 * Cambio facturacion-electronica-sunat, tarea 6.1: resumen diario de boletas y notas de boleta (automático desde las
 * 06:00 de Lima y a pedido), consulta de su ticket, resultado aceptado o rechazado (con aviso), y consulta del ticket de
 * un comprobante ENVIADO.
 */
class ResumenDiarioTest extends PruebaResumenesYNotas {

    @Autowired ProveedorSimulado simulado;

    private static String rc(LocalDate dia, int n) {
        return "RC-" + dia.format(DateTimeFormatter.BASIC_ISO_DATE) + "-" + n;
    }

    private List<Map<String, Object>> itemsDe(String resumenId) {
        return filas(base(), "SELECT i.condicion, c.serie, c.numero, c.estado FROM resumen_item i JOIN comprobante c "
                + "ON c.id = i.comprobante_id WHERE i.resumen_id = '" + resumenId + "' ORDER BY c.serie, c.numero");
    }

    /**
     * Escenarios "Resumen del día" (escalado: 3 boletas y 1 nota de crédito de boleta emitidas la víspera), "Ticket
     * sin respuesta" y "Resumen aceptado".
     */
    @Test
    void resumenDelDia() {
        LocalDate hoy = Fechas.hoy();
        LocalDate ayer = hoy.minusDays(1);
        String p = producto("GASEOSA", 10, 25, null, 50);
        // Una boleta ya aceptada en un resumen anterior, cuya venta se anula: su nota de crédito espera el resumen.
        String anulada = venderOk(null, "BOLETA", p, 1, 25);
        resumenDeHoyResuelto();
        assertThat(comprobanteDeVenta(anulada).get("estado")).isEqualTo("ACEPTADO");
        exigir(anular(anulada), 200);
        // Tres boletas más; todo lo PENDIENTE pasa a la víspera.
        for (int i = 0; i < 3; i++) {
            venderOk(null, "BOLETA", p, 1, 25);
        }
        sql(base(), "UPDATE comprobante SET fecha_emision = DATE '" + ayer + "' WHERE estado = 'PENDIENTE'");
        assertThat(filas(base(), "SELECT id FROM comprobante WHERE estado = 'PENDIENTE'")).hasSize(4);
        assertThat(resumenes()).hasSize(1);

        // Antes de las 06:00 no se arma.
        en(() -> procesamiento.procesar(hoyALas(5, 59)));
        assertThat(resumenes()).hasSize(1);

        // Desde las 06:00 se arma y envía el resumen de la víspera con los 4 comprobantes.
        OffsetDateTime seis = hoyALas(6, 0);
        procesarEn(seis);
        List<JsonNode> lista = resumenes();
        assertThat(lista).hasSize(2);
        JsonNode r = lista.get(0);
        assertThat(r.path("fechaReferencia").asText()).isEqualTo(ayer.toString());
        assertThat(r.path("identificador").asText()).isEqualTo(rc(hoy, 2));
        assertThat(r.path("comprobantes").asLong()).isEqualTo(4);
        assertThat(r.path("anulaciones").asLong()).isZero();
        assertThat(r.path("prueba").asBoolean()).isTrue();
        String id = r.path("id").asText();
        List<Map<String, Object>> items = itemsDe(id);
        assertThat(items).extracting(x -> x.get("serie") + "-" + x.get("numero"))
                .containsExactly("B001-2", "B001-3", "B001-4", "BC01-1");
        assertThat(items).allMatch(x -> "ADICIONAR".equals(x.get("condicion")) && "ENVIADO".equals(x.get("estado")));
        // Ticket sin respuesta: la primera consulta responde EN_PROCESO; el resumen sigue ENVIADO y se consulta luego.
        procesar(2);
        // Se arma una vez al día.
        assertThat(resumenes()).hasSize(2);
        Map<String, Object> enviado = filas(base(), "SELECT * FROM resumen_diario WHERE id = '" + id + "'").get(0);
        assertThat(enviado.get("estado")).isEqualTo("ENVIADO");
        assertThat(enviado.get("ticket")).isNotNull();
        assertThat(((java.sql.Timestamp) enviado.get("proximo_intento")).toInstant())
                .isAfter(OffsetDateTime.now().toInstant());
        assertThat(itemsDe(id)).allMatch(x -> "ENVIADO".equals(x.get("estado")));

        // Resumen aceptado: sus boletas y su nota quedan ACEPTADO.
        procesar(10);
        assertThat(resumenes().get(0).path("estado").asText()).isEqualTo("ACEPTADO");
        assertThat(itemsDe(id)).allMatch(x -> "ACEPTADO".equals(x.get("estado")));
        Map<String, Object> boleta = comprobantePorNumero("B001", 2);
        assertThat(boleta.get("aceptado_en")).isNotNull();
        assertThat(eventosDe(boleta.get("id"))).extracting(x -> x.get("origen") + ":" + x.get("estado"))
                .containsExactly("EMISION:PENDIENTE", "RESUMEN:ENVIADO", "RESUMEN:ACEPTADO");
    }

    /** Un resumen rechazado deja sus boletas PENDIENTE, con aviso, y van en el resumen del día siguiente. */
    @Test
    void resumenRechazado() {
        String p = producto("GASEOSA", 10, 25, null, 50);
        String juan = cliente("DNI", "45678912", "RECHAZAR Juan Pérez");
        Map<String, Object> b1 = comprobanteDeVenta(venderOk(juan, "BOLETA", p, 1, 25));
        Map<String, Object> b2 = comprobanteDeVenta(venderOk(null, "BOLETA", p, 1, 25));
        JsonNode enviado = enviarResumen(Fechas.hoy());
        assertThat(enviado).hasSize(1);
        assertThat(enviado.get(0).path("estado").asText()).isEqualTo("ENVIADO");
        assertThat(enviado.get(0).path("comprobantes").asLong()).isEqualTo(2);
        String identificador = enviado.get(0).path("identificador").asText();
        assertThat(identificador).isEqualTo(rc(Fechas.hoy(), 1));
        resolverTickets();

        JsonNode r = resumenes().get(0);
        assertThat(r.path("estado").asText()).isEqualTo("RECHAZADO");
        assertThat(r.path("codigoRespuesta").asText()).isEqualTo("2800");
        for (Map<String, Object> b : List.of(b1, b2)) {
            Map<String, Object> c = comprobante(b.get("id"));
            assertThat(c.get("estado")).isEqualTo("PENDIENTE");
            List<Map<String, Object>> eventos = eventosDe(c.get("id"));
            assertThat(eventos.get(eventos.size() - 1).get("detalle").toString()).contains(identificador)
                    .contains("rechazado");
        }
        // Aviso en la bandeja.
        List<String> avisos = new ArrayList<>();
        exigir(get_("/api/v1/avisos", e.token()), 200).path("avisos").forEach(a -> avisos.add(a.path("titulo")
                .asText()));
        assertThat(avisos).contains("Resumen diario " + identificador + " rechazado");

        // El mismo día no se repite solo; al día siguiente desde las 06:00 van en un resumen nuevo.
        procesar(5);
        assertThat(resumenes()).hasSize(1);
        OffsetDateTime manana = hoyALas(6, 30).plusDays(1);
        procesarEn(manana);
        List<JsonNode> lista = resumenes();
        assertThat(lista).hasSize(2);
        assertThat(lista.get(0).path("identificador").asText()).isEqualTo(rc(Fechas.hoy().plusDays(1), 1));
        assertThat(lista.get(0).path("fechaReferencia").asText()).isEqualTo(Fechas.hoy().toString());
        assertThat(lista.get(0).path("comprobantes").asLong()).isEqualTo(2);
    }

    @Test
    void envioAPedidoValidaLaFechaYElPermiso() {
        assertThat(post_(RESUMENES, e.token(), Map.of("fecha", Fechas.hoy().plusDays(1).toString())).codigo())
                .isEqualTo("VALIDACION");
        assertThat(post_(RESUMENES, e.token(), Map.of()).codigo()).isEqualTo("VALIDACION");
        Respuesta vacio = post_(RESUMENES, e.token(), Map.of("fecha", Fechas.hoy().toString()));
        assertThat(vacio.estado()).isEqualTo(422);
        assertThat(vacio.codigo()).isEqualTo("RESUMEN_SIN_COMPROBANTES");

        // Las facturas no van en el resumen.
        String p = producto("GASEOSA", 10, 25, null, 50);
        venderOk(clienteRuc("SIN RESPUESTA SAC"), "FACTURA", p, 1, 25);
        assertThat(post_(RESUMENES, e.token(), Map.of("fecha", Fechas.hoy().toString())).estado()).isEqualTo(422);

        String contador = usuarioDeSede("Contador", Set.of("FACTURACION:CONSULTAR"), principal);
        assertThat(get_(RESUMENES, contador).estado()).isEqualTo(200);
        venderOk(null, "BOLETA", p, 1, 25);
        assertThat(post_(RESUMENES, contador, Map.of("fecha", Fechas.hoy().toString())).estado()).isEqualTo(403);
        // El resumen lleva las boletas de todas las sedes: un usuario limitado a una sede no lo envía.
        String cajera = usuarioDeSede("Cajera", Set.of("FACTURACION:EMITIR", "FACTURACION:CONSULTAR"), principal);
        Respuesta deSede = post_(RESUMENES, cajera, Map.of("fecha", Fechas.hoy().toString()));
        assertThat(deSede.estado()).isEqualTo(403);
        assertThat(deSede.codigo()).isEqualTo("SEDE_NO_PERMITIDA");
        assertThat(resumenes()).isEmpty();
    }

    /** Un comprobante ENVIADO con su propio ticket se consulta en el ciclo hasta su resultado. */
    @Test
    void ticketDeUnComprobanteEnviado() {
        String p = producto("TALADRO", 100, 300, null, 10);
        Map<String, Object> f = comprobanteDeVenta(venderOk(clienteRuc("SIN RESPUESTA SAC"), "FACTURA", p, 1, 300));
        String ticket = simulado.enviarBaja(Map.of(), "PRUEBA", "RA-PRUEBA-1", null, null, "Prueba").ticket();
        sql(base(), "UPDATE comprobante SET estado = 'ENVIADO', ticket = '" + ticket + "', proximo_intento = NULL, "
                + "intentos = 0 WHERE id = '" + f.get("id") + "'");
        procesar(1);
        Map<String, Object> c = comprobante(f.get("id"));
        assertThat(c.get("estado")).isEqualTo("ENVIADO");
        assertThat(c.get("intentos")).isEqualTo(1);
        procesar(10);
        c = comprobante(f.get("id"));
        assertThat(c.get("estado")).isEqualTo("ACEPTADO");
        assertThat(c.get("ticket")).isNull();
        List<Map<String, Object>> eventos = eventosDe(f.get("id"));
        assertThat(eventos.get(eventos.size() - 1).get("origen")).isEqualTo("CONSULTA");
    }
}
