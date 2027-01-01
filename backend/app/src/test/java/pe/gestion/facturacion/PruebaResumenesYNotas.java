package pe.gestion.facturacion;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.facturacion.servicio.ProcesamientoComprobantes;

/**
 * Base de las pruebas del resumen diario, la baja y las notas de crédito (agente D): un reloj de prueba que solo avanza
 * para correr el ciclo de facturación, el envío del resumen de una fecha y la resolución de sus tickets (el simulado
 * responde desde la segunda consulta), y atajos de ventas (anular, devolver).
 */
public abstract class PruebaResumenesYNotas extends PruebaFacturacion {

    protected static final String RESUMENES = "/api/v1/facturacion/resumenes";

    @Autowired protected ProcesamientoComprobantes procesamiento;

    /** Reloj de prueba del ciclo: nunca retrocede ni queda detrás de la hora real. */
    private OffsetDateTime reloj;

    @BeforeEach
    void iniciarReloj() {
        reloj = OffsetDateTime.now();
    }

    protected OffsetDateTime avanzar(int minutos) {
        OffsetDateTime ahora = OffsetDateTime.now();
        reloj = (reloj.isBefore(ahora) ? ahora : reloj).plusMinutes(minutos);
        return reloj;
    }

    /** Lleva el reloj al instante indicado (si es posterior) y corre un ciclo. */
    protected void procesarEn(OffsetDateTime ahora) {
        if (ahora.isAfter(reloj)) {
            reloj = ahora;
        }
        OffsetDateTime a = reloj;
        en(() -> procesamiento.procesar(a));
    }

    /** Corre un ciclo de facturación {@code minutos} después del anterior. */
    protected void procesar(int minutos) {
        OffsetDateTime a = avanzar(minutos);
        en(() -> procesamiento.procesar(a));
    }

    /** Las dos consultas de ticket que necesita el simulado: la primera responde EN_PROCESO. */
    protected void resolverTickets() {
        procesar(2);
        procesar(10);
    }

    protected static OffsetDateTime hoyALas(int hora, int minuto) {
        return Fechas.hoy().atTime(hora, minuto).atZone(Fechas.ZONA).toOffsetDateTime();
    }

    /** Envía ya el resumen de la fecha; devuelve los resúmenes armados. */
    protected JsonNode enviarResumen(LocalDate fecha) {
        return exigir(post_(RESUMENES, e.token(), Map.of("fecha", fecha.toString())), 201);
    }

    /** Envía el resumen de hoy y resuelve su ticket. */
    protected JsonNode resumenDeHoyResuelto() {
        JsonNode r = enviarResumen(Fechas.hoy());
        resolverTickets();
        return r;
    }

    protected List<JsonNode> resumenes() {
        List<JsonNode> r = new ArrayList<>();
        exigir(get_(RESUMENES, e.token()), 200).path("contenido").forEach(r::add);
        return r;
    }

    protected JsonNode venta(String ventaId) {
        return exigir(get_(VENTAS + "/" + ventaId, e.token()), 200);
    }

    protected Respuesta anular(String ventaId) {
        return post_(VENTAS + "/" + ventaId + "/anulacion", e.token(), Map.of("motivo", "Error de cobro"));
    }

    /** Devuelve {@code cantidad} de la primera línea de la venta. */
    protected Respuesta devolver(String ventaId, Object cantidad) {
        String linea = venta(ventaId).path("lineas").get(0).path("id").asText();
        return post_(VENTAS + "/" + ventaId + "/devoluciones", e.token(), Map.of("motivo", "Talla equivocada",
                "lineas", List.of(Map.of("lineaId", linea, "cantidad", cantidad))));
    }

    /** Notas de crédito de un comprobante, de la más antigua a la más reciente. */
    protected List<Map<String, Object>> notasDe(Object comprobanteId) {
        return filas(base(), "SELECT * FROM comprobante WHERE referencia_id = '" + comprobanteId
                + "' ORDER BY creado_en, numero");
    }

    /** La boleta o factura de la venta (no sus notas), la más reciente. */
    protected Map<String, Object> boletaOFactura(String ventaId) {
        List<Map<String, Object>> f = filas(base(), "SELECT * FROM comprobante WHERE venta_id = '" + ventaId
                + "' AND tipo <> 'NOTA_CREDITO' ORDER BY creado_en DESC, numero DESC");
        return f.isEmpty() ? null : f.get(0);
    }

    protected static String numero(Map<String, Object> c) {
        return c.get("serie") + "-" + c.get("numero");
    }
}
