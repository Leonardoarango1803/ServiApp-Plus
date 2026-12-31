package pe.gestion.simuladores;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.precios.PruebaPrecios;

/** Base de las pruebas de simuladores: rutas y ayudas comunes. */
public abstract class PruebaSimuladores extends PruebaPrecios {

    protected static final String SIMULADORES = "/api/v1/simuladores";

    /** Descarga un archivo: estado, tipo de contenido y bytes. */
    public record Descarga(int estado, String tipo, String disposicion, byte[] bytes) {
        public String texto() {
            return new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    protected Descarga descargar(String url) {
        try {
            var r = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(url)
                    .header("Authorization", "Bearer " + e.token())).andReturn().getResponse();
            return new Descarga(r.getStatus(), r.getContentType(), r.getHeader("Content-Disposition"),
                    r.getContentAsByteArray());
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    protected void desactivarSimuladores() {
        Respuesta r = patch_("/api/v1/modulos/SIMULADORES", e.token(), Map.of("activo", false));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    }

    /** Registra una venta en efectivo de {@code cantidad} unidades al precio de lista y la mueve a {@code fecha}. */
    protected String vendido(String producto, int cantidad, Object total, java.time.LocalDate fecha) {
        String id = exigir(post_(VENTAS, e.token(), venta(java.util.List.of(linea(producto, cantidad)), null, total)),
                201).path("id").asText();
        if (fecha != null) fechaVenta(id, fecha);
        return id;
    }

    /** Como {@link #vendido}, en la sede indicada y por el total que calcula el sistema. */
    protected String vendidoEn(String sede, String producto, int cantidad, java.time.LocalDate fecha) {
        Map<String, Object> v = venta(java.util.List.of(linea(producto, cantidad)), null, null);
        v.put("sedeId", sede);
        v.put("pagos", java.util.List.of(pago("EFECTIVO", exigir(post_(VENTAS + "/calculo", e.token(), v), 200)
                .path("total").decimalValue())));
        String id = exigir(post_(VENTAS, e.token(), v), 201).path("id").asText();
        if (fecha != null) fechaVenta(id, fecha);
        return id;
    }

    protected JsonNode simularPromocion(Map<String, Object> solicitud) {
        return exigir(post_(SIMULADORES + "/simulacion-promocion", e.token(), solicitud), 200);
    }

    protected void configurar(String estimacion, Integer dias) {
        Map<String, Object> c = new java.util.HashMap<>();
        if (estimacion != null) c.put("estimacion", estimacion);
        if (dias != null) c.put("periodoBaseDias", dias);
        exigir(put_(SIMULADORES + "/configuracion", e.token(), c), 200);
    }

    /** Mueve la fecha de una venta (hora de Lima al mediodía) para armar períodos base y campañas pasadas. */
    protected void fechaVenta(String ventaId, java.time.LocalDate fecha) {
        sql(baseDe(e.id()), "UPDATE venta SET fecha_hora = TIMESTAMP '" + fecha + " 12:00:00' AT TIME ZONE "
                + "'America/Lima' WHERE id = '" + ventaId + "'");
    }
}
