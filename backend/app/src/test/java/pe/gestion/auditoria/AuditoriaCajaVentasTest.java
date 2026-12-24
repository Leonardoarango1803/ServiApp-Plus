package pe.gestion.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.caja.PruebaCaja;

/**
 * Cambio auditoria-y-observabilidad, tarea 3.4: apertura, movimientos y cierre de caja con su sede, y anulación de
 * una venta con su sede, el motivo y el estado antes y después.
 */
class AuditoriaCajaVentasTest extends PruebaCaja {

    /** Acciones con el código dado, con {@code cambios} y {@code detalle} como JSON. */
    private List<Map<String, Object>> acciones(String codigo) {
        return filas(baseDe(e.id()), "SELECT tipo, actor, modulo, accion, recurso_tipo, recurso_id, sede_id::text AS sede,"
                + " metodo, ruta, estado_http, cambios::text AS cambios, detalle::text AS detalle FROM auditoria"
                + " WHERE accion = '" + codigo + "' ORDER BY fecha");
    }

    private JsonNode json(Object texto) {
        try {
            return mapper.readTree(String.valueOf(texto));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static JsonNode campo(JsonNode cambios, String nombre) {
        for (JsonNode c : cambios) {
            if (nombre.equals(c.path("campo").asText())) return c;
        }
        throw new AssertionError("Sin el campo " + nombre + " en " + cambios);
    }

    @Test
    void anulacionDeUnaVentaQuedaConSuSedeElMotivoYElEstado() {
        String producto = producto("P1", 25, 10);
        abrirOk(e.token(), caja("CAJA-1"), 100);
        Respuesta venta = vender(e.token(), producto, 2, List.of(pago("EFECTIVO", 50)), null);
        assertThat(venta.estado()).as(venta.cuerpo().toString()).isEqualTo(201);
        String ventaId = venta.texto("id");
        String sede = venta.texto("sedeId");
        String estadoAntes = venta.texto("estado");

        Respuesta anulada = post_("/api/v1/ventas/" + ventaId + "/anulacion", e.token(),
                Map.of("motivo", "cobro duplicado"));
        assertThat(anulada.estado()).as(anulada.cuerpo().toString()).isEqualTo(200);

        List<Map<String, Object>> r = acciones("VENTAS.VENTA_ANULADA");
        assertThat(r).hasSize(1);
        Map<String, Object> a = r.get(0);
        assertThat(a.get("tipo")).isEqualTo("ACCION");
        assertThat(a.get("actor")).isEqualTo("USUARIO");
        assertThat(a.get("modulo")).isEqualTo("VENTAS");
        assertThat(a.get("recurso_tipo")).isEqualTo("VENTA");
        assertThat(a.get("recurso_id")).isEqualTo(ventaId);
        assertThat(a.get("sede")).isEqualTo(sede);
        assertThat(a.get("metodo")).isEqualTo("POST");
        assertThat(a.get("ruta")).isEqualTo("/api/v1/ventas/" + ventaId + "/anulacion");
        assertThat(a.get("estado_http")).isEqualTo(200);
        JsonNode estado = campo(json(a.get("cambios")), "estado");
        assertThat(estado.path("antes").asText()).isEqualTo(estadoAntes);
        assertThat(estado.path("despues").asText()).isEqualTo("ANULADA");
        assertThat(json(a.get("detalle")).path("motivo").asText()).isEqualTo("cobro duplicado");

        // La devolución del efectivo sale de la caja y también queda, con la misma sede.
        List<Map<String, Object>> caja = acciones("CAJA.MOVIMIENTO_REGISTRADO");
        assertThat(caja).hasSize(1);
        assertThat(caja.get(0).get("sede")).isEqualTo(sede);
        JsonNode detalle = json(caja.get(0).get("detalle"));
        assertThat(detalle.path("origen").asText()).isEqualTo("ANULACION_VENTA");
        assertThat(detalle.path("tipo").asText()).isEqualTo("EGRESO");
        assertThat(detalle.path("referenciaId").asText()).isEqualTo(ventaId);
        assertThat(detalle.path("total").decimalValue()).isEqualByComparingTo("50");

        // Con registro detallado no hay registro automático de la misma solicitud.
        assertThat(filas(baseDe(e.id()), "SELECT 1 FROM auditoria WHERE tipo = 'SOLICITUD' AND ruta = "
                + "'/api/v1/ventas/" + ventaId + "/anulacion'")).isEmpty();
        // La venta en sí (un ingreso de caja) no genera una acción de caja.
        assertThat(filas(baseDe(e.id()), "SELECT 1 FROM auditoria WHERE tipo = 'ACCION' AND ruta = "
                + "'/api/v1/ventas'")).isEmpty();
    }

    @Test
    void anulacionRechazadaNoDejaAccion() {
        String producto = producto("P1", 25, 10);
        Respuesta venta = vender(e.token(), producto, 1, List.of(pago("YAPE", 25)), null);
        assertThat(venta.estado()).as(venta.cuerpo().toString()).isEqualTo(201);
        Respuesta sinMotivo = post_("/api/v1/ventas/" + venta.texto("id") + "/anulacion", e.token(),
                Map.of("motivo", " "));
        assertThat(sinMotivo.estado()).isBetween(400, 422);
        assertThat(acciones("VENTAS.VENTA_ANULADA")).isEmpty();
    }

    @Test
    void aperturaMovimientoYCierreDeCajaQuedanConSuSede() {
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 100);
        String sede = sesion(e.token(), sesion).path("sedeId").asText();
        assertThat(sede).isNotBlank();

        List<Map<String, Object>> apertura = acciones("CAJA.SESION_ABIERTA");
        assertThat(apertura).hasSize(1);
        assertThat(apertura.get(0).get("recurso_id")).isEqualTo(sesion);
        assertThat(apertura.get(0).get("sede")).isEqualTo(sede);
        assertThat(json(apertura.get(0).get("detalle")).path("fondoInicial").decimalValue())
                .isEqualByComparingTo("100");

        egreso(e.token(), sesion, "GASTO_MENOR", 17, "Encomienda");
        List<Map<String, Object>> movimientos = acciones("CAJA.MOVIMIENTO_REGISTRADO");
        assertThat(movimientos).hasSize(1);
        assertThat(movimientos.get(0).get("sede")).isEqualTo(sede);
        assertThat(movimientos.get(0).get("recurso_tipo")).isEqualTo("CAJA_MOVIMIENTO");
        JsonNode mov = json(movimientos.get(0).get("detalle"));
        assertThat(mov.path("sesionId").asText()).isEqualTo(sesion);
        assertThat(mov.path("tipo").asText()).isEqualTo("EGRESO");
        assertThat(mov.path("categoria").asText()).isEqualTo("GASTO_MENOR");
        assertThat(mov.path("monto").decimalValue()).isEqualByComparingTo("17");
        assertThat(mov.path("motivo").asText()).isEqualTo("Encomienda");

        Respuesta separado = separar(e.token(), sesion, 20, null);
        assertThat(separado.estado()).as(separado.cuerpo().toString()).isEqualTo(201);
        List<Map<String, Object>> separaciones = acciones("CAJA.DINERO_SEPARADO");
        assertThat(separaciones).hasSize(1);
        assertThat(separaciones.get(0).get("sede")).isEqualTo(sede);
        assertThat(json(separaciones.get(0).get("detalle")).path("monto").decimalValue()).isEqualByComparingTo("20");

        // Esperado: 100 − 17 − 20 = 63; contado 60: faltante de 3 dentro o fuera de tolerancia, con justificación.
        Respuesta cierre = cerrar(e.token(), sesion, Map.of("contado", 60, "declarados", Map.of("TARJETA", 15),
                "observaciones", "Cierre del turno", "justificacion", "Vuelto mal dado"));
        assertThat(cierre.estado()).as(cierre.cuerpo().toString()).isEqualTo(200);

        List<Map<String, Object>> cierres = acciones("CAJA.SESION_CERRADA");
        assertThat(cierres).hasSize(1);
        Map<String, Object> c = cierres.get(0);
        assertThat(c.get("modulo")).isEqualTo("CAJA");
        assertThat(c.get("recurso_tipo")).isEqualTo("CAJA_SESION");
        assertThat(c.get("recurso_id")).isEqualTo(sesion);
        assertThat(c.get("sede")).isEqualTo(sede);
        assertThat(c.get("ruta")).isEqualTo("/api/v1/cajas/sesiones/" + sesion + "/cierre");
        JsonNode estado = campo(json(c.get("cambios")), "estado");
        assertThat(estado.path("antes").asText()).isEqualTo("ABIERTA");
        assertThat(estado.path("despues").asText()).isEqualTo("CERRADA");
        JsonNode d = json(c.get("detalle"));
        assertThat(d.path("esperado").decimalValue()).isEqualByComparingTo("63");
        assertThat(d.path("contado").decimalValue()).isEqualByComparingTo("60");
        assertThat(d.path("diferencia").decimalValue()).isEqualByComparingTo("-3");
        assertThat(d.path("declarados").path("TARJETA").decimalValue()).isEqualByComparingTo("15");
        assertThat(d.path("observaciones").asText()).isEqualTo("Cierre del turno");
        assertThat(d.path("justificacion").asText()).isEqualTo("Vuelto mal dado");
    }
}
