package pe.gestion.facturacion;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;

/**
 * Cambio facturacion-electronica-sunat, tarea 6.2: baja de comprobantes aceptados (plazo, notas, una baja vigente),
 * facturas por comunicación de baja con ticket, boletas en el resumen diario, y el efecto de la baja aceptada: la venta
 * sigue vigente y se le emite otro comprobante.
 */
class BajasTest extends PruebaResumenesYNotas {

    private Respuesta baja(Object comprobanteId, String motivo) {
        return post_(COMPROBANTES + "/" + comprobanteId + "/baja", e.token(), motivo == null ? Map.of()
                : Map.of("motivo", motivo));
    }

    private String facturaAceptada(String polo, Object cantidad, Object total) {
        String venta = venderOk(clienteRuc("Ferretería Sur SAC"), "FACTURA", polo, cantidad, total);
        assertThat(comprobanteDeVenta(venta).get("estado")).isEqualTo("ACEPTADO");
        return venta;
    }

    /** Una factura se da de baja por comunicación de baja: ticket, aceptación y comprobante nuevo para su venta. */
    @Test
    void facturaPorComunicacionDeBaja() {
        String polo = producto("POLO", 20, 35, null, 10);
        String venta = facturaAceptada(polo, 1, 35);
        Map<String, Object> factura = comprobanteDeVenta(venta);

        JsonNode b = exigir(baja(factura.get("id"), "Error en el precio"), 201);
        assertThat(b.path("estado").asText()).isEqualTo("ENVIADO");
        assertThat(b.path("porResumen").asBoolean()).isFalse();
        assertThat(b.path("identificador").asText())
                .isEqualTo("RA-" + Fechas.hoy().format(DateTimeFormatter.BASIC_ISO_DATE) + "-1");
        assertThat(b.path("comprobanteEstado").asText()).isEqualTo("ACEPTADO");
        List<Map<String, Object>> a = filas(base(), "SELECT recurso_id, sede_id, detalle::text AS detalle FROM "
                + "auditoria WHERE accion = 'FACTURACION.BAJA_SOLICITADA'");
        assertThat(a).hasSize(1);
        assertThat(a.get(0).get("recurso_id").toString()).isEqualTo(factura.get("id").toString());
        assertThat(a.get(0).get("detalle").toString()).contains("Error en el precio");
        // Una baja vigente por comprobante.
        assertThat(baja(factura.get("id"), "Otra vez").codigo()).isEqualTo("BAJA_EN_CURSO");

        procesar(2);
        assertThat(comprobante(factura.get("id")).get("estado")).isEqualTo("ACEPTADO");
        procesar(10);
        assertThat(comprobante(factura.get("id")).get("estado")).isEqualTo("ANULADO");
        Map<String, Object> fila = filas(base(), "SELECT * FROM comunicacion_baja WHERE comprobante_id = '"
                + factura.get("id") + "'").get(0);
        assertThat(fila.get("estado")).isEqualTo("ACEPTADO");
        List<Map<String, Object>> eventos = eventosDe(factura.get("id"));
        Map<String, Object> ultimo = eventos.get(eventos.size() - 1);
        assertThat(ultimo.get("origen")).isEqualTo("BAJA");
        assertThat(ultimo.get("estado")).isEqualTo("ANULADO");
        assertThat(ultimo.get("anterior")).isEqualTo("ACEPTADO");

        // La venta sigue vigente, queda por emitir (BAJA) y recibe otra factura.
        assertThat(venta(venta).path("estado").asText()).isEqualTo("CONFIRMADA");
        assertThat(porEmitir(venta).get("motivo")).isEqualTo("BAJA");
        JsonNode nueva = exigir(post_(VENTAS + "/" + venta + "/comprobante", e.token(), Map.of("tipo", "FACTURA")),
                201);
        assertThat(nueva.path("tipo").asText()).isEqualTo("FACTURA");
        assertThat(boletaOFactura(venta).get("estado")).isEqualTo("ACEPTADO");
        assertThat(porEmitir(venta)).isNull();
    }

    /** Una baja rechazada deja el comprobante aceptado; se puede pedir otra. */
    @Test
    void bajaRechazada() {
        String polo = producto("POLO", 20, 35, null, 10);
        Map<String, Object> factura = comprobanteDeVenta(facturaAceptada(polo, 1, 35));
        exigir(baja(factura.get("id"), "RECHAZAR esta baja"), 201);
        resolverTickets();
        assertThat(comprobante(factura.get("id")).get("estado")).isEqualTo("ACEPTADO");
        assertThat(filas(base(), "SELECT estado FROM comunicacion_baja").get(0).get("estado")).isEqualTo("RECHAZADO");
        JsonNode otra = exigir(baja(factura.get("id"), "Error en el precio"), 201);
        assertThat(otra.path("identificador").asText()).endsWith("-2");
    }

    /** Escenario "Baja fuera de plazo" (y el último día del plazo, que todavía se admite). */
    @Test
    void bajaFueraDePlazo() {
        String polo = producto("POLO", 20, 35, null, 10);
        Map<String, Object> vieja = comprobanteDeVenta(facturaAceptada(polo, 1, 35));
        sql(base(), "UPDATE comprobante SET fecha_emision = DATE '" + Fechas.hoy().minusDays(10) + "' WHERE id = '"
                + vieja.get("id") + "'");
        Respuesta r = baja(vieja.get("id"), "Error en el precio");
        assertThat(r.estado()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("BAJA_NO_PERMITIDA");
        assertThat(r.texto("detail")).contains("nota de crédito");
        assertThat(filas(base(), "SELECT id FROM comunicacion_baja")).isEmpty();

        Map<String, Object> limite = comprobanteDeVenta(facturaAceptada(polo, 1, 35));
        sql(base(), "UPDATE comprobante SET fecha_emision = DATE '" + Fechas.hoy().minusDays(7) + "' WHERE id = '"
                + limite.get("id") + "'");
        assertThat(baja(limite.get("id"), "Error en el precio").estado()).isEqualTo(201);
    }

    @Test
    void bajaNoPermitida() {
        String polo = producto("POLO", 20, 35, null, 10);
        // Sin motivo.
        Map<String, Object> factura = comprobanteDeVenta(facturaAceptada(polo, 3, 105));
        assertThat(baja(factura.get("id"), " ").codigo()).isEqualTo("VALIDACION");
        assertThat(baja(UUID.randomUUID(), "x").estado()).isEqualTo(404);
        // Con una nota de crédito aceptada.
        String venta = factura.get("venta_id").toString();
        exigir(devolver(venta, 1), 201);
        assertThat(notasDe(factura.get("id")).get(0).get("estado")).isEqualTo("ACEPTADO");
        Respuesta conNota = baja(factura.get("id"), "Error en el precio");
        assertThat(conNota.estado()).isEqualTo(422);
        assertThat(conNota.codigo()).isEqualTo("BAJA_NO_PERMITIDA");
        // Sin aceptar.
        Map<String, Object> pendiente = comprobanteDeVenta(venderOk(clienteRuc("SIN RESPUESTA SAC"), "FACTURA", polo,
                1, 35));
        assertThat(pendiente.get("estado")).isEqualTo("PENDIENTE");
        assertThat(baja(pendiente.get("id"), "Error").codigo()).isEqualTo("BAJA_NO_PERMITIDA");
        // Sin permiso.
        String cajero = usuarioDeSede("Cajero", java.util.Set.of("FACTURACION:CONSULTAR"), principal);
        assertThat(post_(COMPROBANTES + "/" + factura.get("id") + "/baja", cajero, Map.of("motivo", "x")).estado())
                .isEqualTo(403);
    }

    /** Escenario "Boleta en vez de factura": la baja de la boleta viaja en el resumen y la venta recibe su factura. */
    @Test
    void boletaEnVezDeFactura() {
        siguiente("B001", 300);
        siguiente("F001", 130);
        String polo = producto("POLO", 20, 35, null, 10);
        String venta = venderOk(clienteRuc("Comercial Andes SAC"), "BOLETA", polo, 1, 35);
        Map<String, Object> boleta = comprobanteDeVenta(venta);
        assertThat(numero(boleta)).isEqualTo("B001-300");
        resumenDeHoyResuelto();
        assertThat(comprobante(boleta.get("id")).get("estado")).isEqualTo("ACEPTADO");

        JsonNode b = exigir(baja(boleta.get("id"), "El cliente pedía factura"), 201);
        assertThat(b.path("porResumen").asBoolean()).isTrue();
        assertThat(b.path("estado").asText()).isEqualTo("PENDIENTE");
        assertThat(b.hasNonNull("identificador")).isFalse();
        // El ciclo no la envía por su cuenta: va en el resumen (condición ANULAR).
        procesar(5);
        assertThat(filas(base(), "SELECT estado FROM comunicacion_baja").get(0).get("estado")).isEqualTo("PENDIENTE");
        JsonNode r = enviarResumen(Fechas.hoy());
        assertThat(r.get(0).path("anulaciones").asLong()).isEqualTo(1);
        assertThat(r.get(0).path("comprobantes").asLong()).isZero();
        assertThat(filas(base(), "SELECT estado FROM comunicacion_baja").get(0).get("estado")).isEqualTo("ENVIADO");
        resolverTickets();

        assertThat(comprobante(boleta.get("id")).get("estado")).isEqualTo("ANULADO");
        assertThat(filas(base(), "SELECT estado FROM comunicacion_baja").get(0).get("estado")).isEqualTo("ACEPTADO");
        assertThat(venta(venta).path("estado").asText()).isEqualTo("CONFIRMADA");
        assertThat(porEmitir(venta).get("motivo")).isEqualTo("BAJA");
        JsonNode factura = exigir(post_(VENTAS + "/" + venta + "/comprobante", e.token(), Map.of("tipo", "FACTURA")),
                201);
        assertThat(factura.path("serie").asText() + "-" + factura.path("numero").asLong()).isEqualTo("F001-130");
        assertThat(comprobante(boleta.get("id")).get("estado")).isEqualTo("ANULADO");
    }
}
