package pe.gestion.facturacion;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;

/**
 * Cambio facturacion-electronica-sunat, tareas 7.1 y 7.4: nota de crédito por anulación de la venta y por devolución
 * parcial, su orden de envío (después de su comprobante aceptado), la nota de un comprobante rechazado, la serie de
 * notas requerida y el tope de las notas.
 */
class NotasCreditoTest extends PruebaResumenesYNotas {

    /**
     * Escenario "Anulación de una venta con boleta aceptada". La boleta se acepta por el resumen diario (el simulado
     * lo espera): así se prueba también que la nota de boleta viaja en el resumen siguiente, ya con su boleta aceptada.
     */
    @Test
    void anulacionDeUnaVentaConBoletaAceptada() {
        siguiente("B001", 42);
        siguiente("BC01", 6);
        String p = producto("GASEOSA", 10, 25, null, 10);
        String venta = venderOk(null, "BOLETA", p, 1, 25);
        Map<String, Object> boleta = comprobanteDeVenta(venta);
        assertThat(numero(boleta)).isEqualTo("B001-42");
        resumenDeHoyResuelto();
        assertThat(comprobante(boleta.get("id")).get("estado")).isEqualTo("ACEPTADO");

        assertThat(exigir(anular(venta), 200).path("estado").asText()).isEqualTo("ANULADA");
        Map<String, Object> nota = comprobantePorNumero("BC01", 6);
        assertThat(nota).isNotNull();
        assertThat(nota.get("tipo")).isEqualTo("NOTA_CREDITO");
        assertThat(nota.get("tipo_sunat")).isEqualTo("07");
        assertThat(nota.get("origen")).isEqualTo("ANULACION");
        assertThat(nota.get("motivo_nota_codigo")).isEqualTo("01");
        assertThat(nota.get("motivo_nota")).isEqualTo("Anulación de la operación");
        assertThat(nota.get("referencia_id")).isEqualTo(boleta.get("id"));
        assertThat(nota.get("venta_id").toString()).isEqualTo(venta);
        assertThat((BigDecimal) nota.get("total")).isEqualByComparingTo("25.00");
        assertThat((BigDecimal) nota.get("igv")).isEqualByComparingTo(((BigDecimal) boleta.get("igv")));
        assertThat(nota.get("cliente_nombre")).isEqualTo("Clientes varios");
        assertThat(nota.get("fecha_emision").toString()).isEqualTo(Fechas.hoy().toString());
        assertThat(nota.get("estado")).isEqualTo("PENDIENTE");
        List<Map<String, Object>> lineas = lineasDe(nota.get("id"));
        assertThat(lineas).hasSize(1);
        assertThat((BigDecimal) lineas.get(0).get("cantidad")).isEqualByComparingTo("1");
        assertThat((BigDecimal) lineas.get(0).get("importe")).isEqualByComparingTo("25.00");
        assertThat(eventosDe(nota.get("id")).get(0).get("detalle").toString()).contains("referida a B001-42");
        // La boleta sigue aceptada: la nota la corrige.
        assertThat(comprobante(boleta.get("id")).get("estado")).isEqualTo("ACEPTADO");

        // La nota de boleta viaja en el siguiente resumen y queda aceptada con él.
        JsonNode r = enviarResumen(Fechas.hoy());
        assertThat(r.get(0).path("comprobantes").asLong()).isEqualTo(1);
        resolverTickets();
        assertThat(comprobante(nota.get("id")).get("estado")).isEqualTo("ACEPTADO");
    }

    /** Escenario "Anulación antes del envío": la nota espera a que la factura quede aceptada. */
    @Test
    void anulacionAntesDelEnvio() {
        String p = producto("TALADRO", 100, 300, null, 10);
        String venta = venderOk(clienteRuc("SIN RESPUESTA SAC"), "FACTURA", p, 1, 300);
        Map<String, Object> factura = comprobanteDeVenta(venta);
        assertThat(factura.get("estado")).isEqualTo("PENDIENTE");

        exigir(anular(venta), 200);
        Map<String, Object> nota = notasDe(factura.get("id")).get(0);
        assertThat(numero(nota)).isEqualTo("FC01-1");
        assertThat((BigDecimal) nota.get("total")).isEqualByComparingTo("300.00");
        assertThat(nota.get("estado")).isEqualTo("PENDIENTE");
        // El primer envío y los ciclos no la envían mientras la factura no está aceptada.
        procesar(5);
        assertThat(comprobante(nota.get("id")).get("estado")).isEqualTo("PENDIENTE");
        assertThat(comprobante(nota.get("id")).get("intentos")).isEqualTo(0);
        assertThat(comprobante(factura.get("id")).get("estado")).isEqualTo("PENDIENTE");

        // El proveedor vuelve a responder: primero se acepta la factura y después se envía la nota.
        sql(base(), "UPDATE comprobante SET cliente_nombre = 'Ferretería Sur SAC' WHERE venta_id = '" + venta + "'");
        procesar(10);
        assertThat(comprobante(factura.get("id")).get("estado")).isEqualTo("ACEPTADO");
        procesar(1);
        Map<String, Object> enviada = comprobante(nota.get("id"));
        assertThat(enviada.get("estado")).isEqualTo("ACEPTADO");
        assertThat(enviada.get("intentos")).isEqualTo(1);
        // La venta anulada no queda por emitir.
        assertThat(porEmitir(venta)).isNull();
    }

    /** La nota de una boleta todavía sin aceptar no entra en el resumen de su boleta: va en uno posterior. */
    @Test
    void notaDeBoletaEsperaQueSuBoletaQuedeAceptada() {
        String p = producto("GASEOSA", 10, 25, null, 10);
        String venta = venderOk(null, "BOLETA", p, 1, 25);
        Map<String, Object> boleta = comprobanteDeVenta(venta);
        exigir(anular(venta), 200);
        Map<String, Object> nota = notasDe(boleta.get("id")).get(0);
        assertThat(numero(nota)).isEqualTo("BC01-1");

        JsonNode r = enviarResumen(Fechas.hoy());
        assertThat(r.get(0).path("comprobantes").asLong()).isEqualTo(1);
        resolverTickets();
        assertThat(comprobante(boleta.get("id")).get("estado")).isEqualTo("ACEPTADO");
        assertThat(comprobante(nota.get("id")).get("estado")).isEqualTo("PENDIENTE");
        assertThat(comprobante(nota.get("id")).get("intentos")).isEqualTo(0);

        r = enviarResumen(Fechas.hoy());
        assertThat(r.get(0).path("comprobantes").asLong()).isEqualTo(1);
        resolverTickets();
        assertThat(comprobante(nota.get("id")).get("estado")).isEqualTo("ACEPTADO");
    }

    /** Si el comprobante queda rechazado, su nota no se envía y queda ANULADO. */
    @Test
    void comprobanteRechazadoAnulaSuNotaPendiente() {
        String p = producto("TALADRO", 100, 300, null, 10);
        String venta = venderOk(clienteRuc("SIN RESPUESTA SAC"), "FACTURA", p, 1, 300);
        Map<String, Object> factura = comprobanteDeVenta(venta);
        exigir(anular(venta), 200);
        Map<String, Object> nota = notasDe(factura.get("id")).get(0);

        sql(base(), "UPDATE comprobante SET cliente_nombre = 'RECHAZAR SAC' WHERE id = '" + factura.get("id") + "'");
        procesar(5);
        assertThat(comprobante(factura.get("id")).get("estado")).isEqualTo("RECHAZADO");
        Map<String, Object> anulada = comprobante(nota.get("id"));
        assertThat(anulada.get("estado")).isEqualTo("ANULADO");
        assertThat(anulada.get("intentos")).isEqualTo(0);
        List<Map<String, Object>> eventos = eventosDe(nota.get("id"));
        Map<String, Object> ultimo = eventos.get(eventos.size() - 1);
        assertThat(ultimo.get("origen")).isEqualTo("NOTA");
        assertThat(ultimo.get("estado")).isEqualTo("ANULADO");
        assertThat(ultimo.get("anterior")).isEqualTo("PENDIENTE");
        assertThat(ultimo.get("detalle").toString()).contains(numero(factura)).contains("RECHAZADO");
        // La venta anulada no vuelve a las ventas por emitir.
        assertThat(porEmitir(venta)).isNull();
    }

    /** Una venta con su comprobante rechazado se anula sin nota de crédito y sale de las ventas por emitir. */
    @Test
    void ventaConComprobanteRechazadoSeAnulaSinNota() {
        String p = producto("TALADRO", 100, 300, null, 10);
        String venta = venderOk(clienteRuc("RECHAZAR SAC"), "FACTURA", p, 1, 300);
        Map<String, Object> factura = comprobanteDeVenta(venta);
        assertThat(factura.get("estado")).isEqualTo("RECHAZADO");
        assertThat(porEmitir(venta)).isNotNull();

        exigir(anular(venta), 200);
        assertThat(notasDe(factura.get("id"))).isEmpty();
        assertThat(comprobantesDeVenta(venta)).hasSize(1);
        assertThat(porEmitir(venta)).isNull();
    }

    /** Sin serie de notas de crédito en la sede, la anulación de una venta con boleta se rechaza y se revierte. */
    @Test
    void sinSerieDeNotasLaAnulacionSeRevierte() {
        exigir(put_(SERIES + "/" + series.get("BC01"), e.token(), Map.of("activa", false)), 200);
        String p = producto("GASEOSA", 10, 25, null, 10);
        String venta = venderOk(null, "BOLETA", p, 1, 25);
        Respuesta r = anular(venta);
        assertThat(r.estado()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("SIN_SERIE_NOTA_CREDITO");
        assertThat(venta(venta).path("estado").asText()).isEqualTo("CONFIRMADA");
        assertThat(comprobantesDeVenta(venta)).hasSize(1);
        assertThat(filas(base(), "SELECT siguiente FROM serie_comprobante WHERE serie = 'BC01'").get(0)
                .get("siguiente")).isEqualTo(1L);
    }

    /** Escenario "Devolución de un polo", y la anulación posterior por lo que queda. */
    @Test
    void devolucionDeUnPolo() {
        siguiente("F001", 130);
        String polo = producto("POLO", 20, 35, null, 10);
        String venta = venderOk(clienteRuc("Ferretería Sur SAC"), "FACTURA", polo, 3, 105);
        Map<String, Object> factura = comprobanteDeVenta(venta);
        assertThat(numero(factura)).isEqualTo("F001-130");
        assertThat(factura.get("estado")).isEqualTo("ACEPTADO");

        exigir(devolver(venta, 1), 201);
        List<Map<String, Object>> notas = notasDe(factura.get("id"));
        assertThat(notas).hasSize(1);
        Map<String, Object> nota = notas.get(0);
        assertThat(numero(nota)).isEqualTo("FC01-1");
        assertThat(nota.get("origen")).isEqualTo("DEVOLUCION");
        assertThat(nota.get("motivo_nota_codigo")).isEqualTo("07");
        assertThat(nota.get("motivo_nota").toString()).startsWith("Devolución por ítem");
        assertThat(nota.get("devolucion_id")).isNotNull();
        assertThat((BigDecimal) nota.get("total")).isEqualByComparingTo("35.00");
        assertThat((BigDecimal) nota.get("gravadas")).isEqualByComparingTo("29.66");
        assertThat((BigDecimal) nota.get("igv")).isEqualByComparingTo("5.34");
        assertThat(nota.get("cliente_numero_documento")).isEqualTo(RUC_CLIENTE);
        List<Map<String, Object>> lineas = lineasDe(nota.get("id"));
        assertThat(lineas).hasSize(1);
        assertThat((BigDecimal) lineas.get(0).get("cantidad")).isEqualByComparingTo("1");
        assertThat((BigDecimal) lineas.get(0).get("importe")).isEqualByComparingTo("35.00");
        assertThat(lineas.get(0).get("producto_id").toString()).isEqualTo(polo);
        // Su factura está aceptada: la nota se envía en el acto.
        assertThat(nota.get("estado")).isEqualTo("ACEPTADO");

        // Al anular la venta, la nota por anulación cubre lo que queda: 2 polos.
        exigir(anular(venta), 200);
        notas = notasDe(factura.get("id"));
        assertThat(notas).hasSize(2);
        Map<String, Object> anulacion = notas.get(1);
        assertThat(anulacion.get("origen")).isEqualTo("ANULACION");
        assertThat((BigDecimal) anulacion.get("total")).isEqualByComparingTo("70.00");
        assertThat((BigDecimal) lineasDe(anulacion.get("id")).get(0).get("cantidad")).isEqualByComparingTo("2");
    }

    /** Una devolución de una venta sin comprobante no crea nota. */
    @Test
    void devolucionSinComprobanteNoCreaNota() {
        formaDeEmision("A_PEDIDO", null);
        String polo = producto("POLO", 20, 35, null, 10);
        String venta = venderOk(null, "NINGUNO", polo, 3, 105);
        assertThat(comprobantesDeVenta(venta)).isEmpty();
        exigir(devolver(venta, 1), 201);
        assertThat(comprobantesDeVenta(venta)).isEmpty();
        assertThat(filas(base(), "SELECT id FROM comprobante")).isEmpty();
    }

    /** La suma de las notas de un comprobante no supera su total: la devolución se revierte. */
    @Test
    void notasNoSuperanElTotalDelComprobante() {
        String polo = producto("POLO", 20, 35, null, 10);
        String venta = venderOk(clienteRuc("Ferretería Sur SAC"), "FACTURA", polo, 3, 105);
        Map<String, Object> factura = comprobanteDeVenta(venta);
        exigir(devolver(venta, 1), 201);
        // Otra nota (simulada) ya cubre 100.00 de los 105.00.
        sql(base(), "UPDATE comprobante SET total = 100 WHERE referencia_id = '" + factura.get("id") + "'");

        Respuesta r = devolver(venta, 1);
        assertThat(r.estado()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("NOTA_EXCEDE_COMPROBANTE");
        assertThat(notasDe(factura.get("id"))).hasSize(1);
        assertThat(venta(venta).path("lineas").get(0).path("cantidadDevuelta").decimalValue())
                .isEqualByComparingTo("1");
    }
}
