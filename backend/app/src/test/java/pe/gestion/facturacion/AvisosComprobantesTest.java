package pe.gestion.facturacion;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;

/**
 * Cambio facturacion-electronica-sunat, tarea 5.4: avisos COMPROBANTE en la bandeja (rechazados, por vencer su plazo
 * de envío, resúmenes rechazados y ventas por emitir), solo con el módulo activo y con FACTURACION:EMITIR.
 */
class AvisosComprobantesTest extends PruebaFacturacion {

    private List<JsonNode> avisos(String token) {
        List<JsonNode> r = new ArrayList<>();
        exigir(get_("/api/v1/avisos", token), 200).path("avisos").forEach(a -> {
            if ("COMPROBANTE".equals(a.path("fuente").asText())) r.add(a);
        });
        return r;
    }

    private JsonNode aviso(String token, String titulo) {
        return avisos(token).stream().filter(a -> a.path("titulo").asText().equals(titulo)).findFirst()
                .orElseThrow(() -> new AssertionError("Sin aviso '" + titulo + "' en " + avisos(token)));
    }

    /** Factura rechazada F001-121 de 500.00. */
    private String facturaRechazada(String cliente) {
        siguiente("F001", 121);
        String p = producto("TALADRO", 100, 500, null, 10);
        String venta = venderOk(clienteRuc(cliente), "FACTURA", p, 1, 500);
        assertThat(comprobanteDeVenta(venta).get("estado")).isEqualTo("RECHAZADO");
        return venta;
    }

    @Test
    void facturaRechazada() {
        String venta = facturaRechazada("RECHAZAR Ferretería Sur SAC");
        JsonNode a = aviso(e.token(), "Factura F001-121 rechazada (2800)");
        assertThat(a.path("monto").decimalValue()).isEqualByComparingTo("500.00");
        assertThat(a.path("contraparte").asText()).isEqualTo("RECHAZAR Ferretería Sur SAC");
        // Vence al terminar el plazo de envío (3 días desde la emisión).
        assertThat(a.path("vencimiento").asText()).isEqualTo(Fechas.hoy().plusDays(3).toString());
        // La venta rechazada no repite su aviso como venta por emitir.
        assertThat(avisos(e.token())).hasSize(1);

        // Al emitirse un comprobante nuevo para la venta, el aviso se resuelve.
        sql(base(), "UPDATE cliente SET nombre = 'Ferretería Sur SAC' WHERE numero_documento = '" + RUC_CLIENTE + "'");
        exigir(post_(VENTAS + "/" + venta + "/comprobante", e.token(), Map.of("tipo", "FACTURA")), 201);
        assertThat(avisos(e.token())).isEmpty();
    }

    @Test
    void porVencerPlazoResumenRechazadoYVentasPorEmitir() {
        String p = producto("POLO", 10, 35, null, 50);
        // Una factura sin respuesta emitida hace 2 días (le queda 1 día) y otra hace 5 (ya pasó el plazo).
        String v1 = venderOk(clienteRuc("SIN RESPUESTA SAC"), "FACTURA", p, 1, 35);
        Map<String, Object> c1 = comprobanteDeVenta(v1);
        sql(base(), "UPDATE comprobante SET fecha_emision = DATE '" + Fechas.hoy().minusDays(2) + "' WHERE id = '"
                + c1.get("id") + "'");
        String v2 = venderOk(clienteRuc("SIN RESPUESTA SAC"), "FACTURA", p, 2, 70);
        Map<String, Object> c2 = comprobanteDeVenta(v2);
        sql(base(), "UPDATE comprobante SET fecha_emision = DATE '" + Fechas.hoy().minusDays(5) + "' WHERE id = '"
                + c2.get("id") + "'");
        // Una boleta de hoy, con más de un día de plazo, no avisa.
        Map<String, Object> boleta = comprobanteDeVenta(venderOk(null, "BOLETA", p, 1, 35));

        JsonNode porVencer = aviso(e.token(), "Factura " + c1.get("serie") + "-" + c1.get("numero")
                + " por vencer su plazo de envío");
        assertThat(porVencer.path("vencimiento").asText()).isEqualTo(Fechas.hoy().plusDays(1).toString());
        assertThat(porVencer.path("contraparte").asText()).isEqualTo("SIN RESPUESTA SAC");
        assertThat(porVencer.path("monto").decimalValue()).isEqualByComparingTo("35");
        JsonNode vencido = aviso(e.token(), "Factura " + c2.get("serie") + "-" + c2.get("numero")
                + " fuera de su plazo de envío");
        assertThat(vencido.path("vencido").asBoolean()).isTrue();
        assertThat(avisos(e.token())).noneMatch(a -> a.path("titulo").asText().contains(boleta.get("serie") + "-"
                + boleta.get("numero")));

        // Un resumen diario rechazado con una boleta sin aceptar.
        sql(base(), "INSERT INTO resumen_diario (id, fecha_referencia, identificador, estado, creado_en, "
                + "actualizado_en) VALUES ('11111111-1111-1111-1111-111111111111', DATE '" + Fechas.hoy().minusDays(1)
                + "', 'RC-20270310-1', 'RECHAZADO', now(), now())");
        sql(base(), "INSERT INTO resumen_item (resumen_id, comprobante_id, condicion) VALUES "
                + "('11111111-1111-1111-1111-111111111111', '" + boleta.get("id") + "', 'ADICIONAR')");
        JsonNode resumen = aviso(e.token(), "Resumen diario RC-20270310-1 rechazado");
        assertThat(resumen.path("vencimiento").asText()).isEqualTo(Fechas.hoy().plusDays(2).toString());

        // Una venta por emitir en una sede sin serie.
        String norte = nuevaSede("NORTE", "Norte");
        Map<String, Object> v = solicitudVenta(null, null, List.of(linea(p, 1)), List.of(pago("EFECTIVO", 35)));
        v.put("sedeId", norte);
        v.put("almacenId", tiendaDeSede(norte, "T-NOR", p, 10));
        JsonNode venta = exigir(post_(VENTAS, e.token(), v), 201);
        JsonNode porEmitir = aviso(e.token(), "Venta " + venta.path("numero").asLong()
                + " por emitir: sin serie en la sede");
        assertThat(porEmitir.path("monto").decimalValue()).isEqualByComparingTo("35");
        assertThat(porEmitir.path("vencimiento").asText()).isEqualTo(Fechas.hoy().plusDays(3).toString());

        // Un usuario de la sede Norte ve solo el aviso de su sede.
        String encargado = usuarioDeSede("Encargado", Set.of("NOTIFICACIONES:VER", "FACTURACION:EMITIR"), norte);
        assertThat(avisos(encargado)).extracting(a -> a.path("titulo").asText())
                .containsExactly(porEmitir.path("titulo").asText());
    }

    @Test
    void facturacionInactiva() {
        facturaRechazada("RECHAZAR SAC");
        assertThat(avisos(e.token())).hasSize(1);
        desactivarFacturacion();
        assertThat(avisos(e.token())).isEmpty();
    }

    @Test
    void cajeroSinFacturacion() {
        facturaRechazada("RECHAZAR SAC");
        String cajero = usuario("Cajero", Set.of("NOTIFICACIONES:VER", "VENTAS:VER", "VENTAS:CREAR"));
        assertThat(avisos(cajero)).isEmpty();
        String facturador = usuario("Facturador", Set.of("NOTIFICACIONES:VER", "FACTURACION:EMITIR"));
        assertThat(avisos(facturador)).hasSize(1);
    }
}
