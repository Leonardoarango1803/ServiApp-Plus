package pe.gestion.caja;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Cambio proteger-arqueo-y-fondo (issue #25): el cajero no ve el efectivo esperado de su sesión abierta y cuenta antes
 * de cerrar. Fondo de 100.00, 30.00 vendidos en efectivo y 20.00 por Yape: debía haber 130.00.
 */
class ArqueoCajeroTest extends PruebaCaja {

    private String cajero;
    private String caja;
    private String producto;

    @BeforeEach
    void preparar() {
        modoVentas("DETALLADO");
        cajero = cajero("Cajera");
        caja = caja("CAJA-1");
        producto = producto("POLO", 25, 50);
    }

    /** Sesión del cajero con 30.00 en efectivo y 20.00 por Yape sobre un fondo de 100.00. */
    private String sesionConVentas() {
        String s = abrirOk(cajero, caja, 100);
        Respuesta v = vender(cajero, producto, 2, List.of(pago("EFECTIVO", 30), pago("YAPE", 20)), caja);
        assertThat(v.estado()).as(v.cuerpo().toString()).isEqualTo(201);
        return s;
    }

    private Respuesta contar(String token, String sesion, Object contado) {
        return post_("/api/v1/cajas/sesiones/" + sesion + "/conteos", token, Map.of("contado", contado));
    }

    private JsonNode contarOk(String token, String sesion, Object contado) {
        Respuesta r = contar(token, sesion, contado);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.cuerpo();
    }

    /** El error no dice cuánto hay: ni en el mensaje ni en un campo. */
    private static void sinMonto(Respuesta r, String... montos) {
        JsonNode c = r.cuerpo();
        assertThat(c.has("disponible")).as(c.toString()).isFalse();
        assertThat(c.has("esperado")).as(c.toString()).isFalse();
        assertThat(c.has("faltante")).as(c.toString()).isFalse();
        assertThat(c.path("detail").asText()).doesNotContain(montos);
    }

    // ---------- Efectivo esperado reservado ----------

    @Test
    void cajeroNoVeElEsperadoDeSuSesionAbierta() {
        String s = sesionConVentas();
        JsonNode propia = sesion(cajero, s);
        assertThat(propia.has("esperado")).as(propia.toString()).isFalse();
        assertThat(d(propia.path("fondoInicial"))).isEqualByComparingTo("100");
        assertThat(d(propia.path("resumen").path("porMedioPago").path("YAPE"))).isEqualByComparingTo("20");
        assertThat(propia.path("resumen").path("porMedioPago").has("EFECTIVO")).isFalse();
        assertThat(propia.path("movimientos").size()).isGreaterThan(0);

        JsonNode actual = get_("/api/v1/cajas/sesiones/actual", cajero).cuerpo();
        assertThat(actual.has("esperado")).isFalse();
        assertThat(actual.path("resumen").path("porMedioPago").has("EFECTIVO")).isFalse();
        for (JsonNode x : get_("/api/v1/cajas/sesiones", cajero).cuerpo()) {
            assertThat(x.has("esperado")).isFalse();
        }

        JsonNode supervisada = sesion(e.token(), s);
        assertThat(d(supervisada.path("esperado"))).isEqualByComparingTo("130");
        assertThat(d(supervisada.path("resumen").path("porMedioPago").path("EFECTIVO"))).isEqualByComparingTo("30");
    }

    @Test
    void egresoMayorAlEfectivoNoDiceCuantoHay() {
        String s = sesionConVentas();
        Respuesta r = movimiento(cajero, s, "EGRESO", "GASTO_MENOR", 200, "Compra", null);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("EFECTIVO_INSUFICIENTE");
        sinMonto(r, "130");
        // Quien supervisa sí ve el efectivo disponible.
        Respuesta sup = movimiento(e.token(), s, "EGRESO", "GASTO_MENOR", 200, "Compra", null);
        assertThat(sup.codigo()).isEqualTo("EFECTIVO_INSUFICIENTE");
        assertThat(d(sup.cuerpo().path("disponible"))).isEqualByComparingTo("130");
    }

    @Test
    void enReporteDiarioSeVeComoAntes() {
        modoVentas("REPORTE_DIARIO");
        String s = abrirOk(cajero, caja, 100);
        assertThat(d(sesion(cajero, s).path("esperado"))).isEqualByComparingTo("100");
        Respuesta conteo = contar(cajero, s, 100);
        assertThat(conteo.estado()).as(conteo.cuerpo().toString()).isEqualTo(422);
        assertThat(conteo.codigo()).isEqualTo("CONTEO_NO_APLICA");
    }

    // ---------- Conteo antes de cerrar ----------

    @Test
    void contarGuardaCadaConteoConLoQueDebiaHaber() {
        String s = sesionConVentas();
        JsonNode primero = contarOk(cajero, s, 120);
        assertThat(d(primero.path("contado"))).isEqualByComparingTo("120");
        assertThat(d(primero.path("esperado"))).isEqualByComparingTo("130");
        assertThat(d(primero.path("diferencia"))).isEqualByComparingTo("-10");
        assertThat(primero.path("numero").asInt()).isEqualTo(1);

        contarOk(cajero, s, 130);
        JsonNode conteos = sesion(cajero, s).path("conteos");
        assertThat(conteos).hasSize(2);
        assertThat(d(conteos.get(0).path("contado"))).isEqualByComparingTo("120");
        assertThat(d(conteos.get(1).path("contado"))).isEqualByComparingTo("130");

        // Otra venta después de contar: ve lo que debía haber al contar, no el esperado actual.
        assertThat(vender(cajero, producto, 1, List.of(pago("EFECTIVO", 25)), caja).estado()).isEqualTo(201);
        JsonNode despues = sesion(cajero, s);
        assertThat(despues.has("esperado")).isFalse();
        assertThat(d(despues.path("conteos").get(1).path("esperado"))).isEqualByComparingTo("130");
    }

    @Test
    void conteoPorDenominacion() {
        String s = sesionConVentas();
        Respuesta r = post_("/api/v1/cajas/sesiones/" + s + "/conteos", cajero, Map.of("desglose", List.of(
                Map.of("denominacion", 100, "cantidad", 1), Map.of("denominacion", 20, "cantidad", 1),
                Map.of("denominacion", 5, "cantidad", 2))));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        assertThat(d(r.cuerpo().path("contado"))).isEqualByComparingTo("130");
        assertThat(r.cuerpo().path("desglose").path("100").asInt()).isEqualTo(1);
    }

    @Test
    void conteoDeUnaSesionAjena() {
        String s = sesionConVentas();
        String otro = cajero("Otro");
        Respuesta r = contar(otro, s, 130);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(403);
        assertThat(sesion(e.token(), s).path("conteos")).isEmpty();
    }

    // ---------- Cierre con arqueo ----------

    @Test
    void cajeroCierraSinHaberContado() {
        String s = sesionConVentas();
        Respuesta r = cerrar(cajero, s, Map.of("contado", 110));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("CONTEO_REQUERIDO");
        sinMonto(r, "130", "20");
        assertThat(sesion(e.token(), s).path("estado").asText()).isEqualTo("ABIERTA");
    }

    @Test
    void cajeroDeclaraUnMontoDistintoAlQueConto() {
        String s = sesionConVentas();
        contarOk(cajero, s, 127);
        Respuesta r = cerrar(cajero, s, Map.of("contado", 130));
        assertThat(r.codigo()).as(r.cuerpo().toString()).isEqualTo("CONTEO_REQUERIDO");
        sinMonto(r, "130", "127");
    }

    @Test
    void ventaDespuesDelConteoObligaAContarOtraVez() {
        configurarCaja(Map.of("modoCaja", "COMPARTIDA"));
        String s = sesionConVentas();
        String vendedor = cajero("Vendedor");
        contarOk(cajero, s, 130);
        assertThat(vender(vendedor, producto, 1, List.of(pago("EFECTIVO", 25)), caja).estado()).isEqualTo(201);
        Respuesta r = cerrar(cajero, s, Map.of("contado", 130));
        assertThat(r.codigo()).as(r.cuerpo().toString()).isEqualTo("CONTEO_REQUERIDO");
        contarOk(cajero, s, 155);
        Respuesta cierre = cerrar(cajero, s, Map.of("contado", 155));
        assertThat(cierre.estado()).as(cierre.cuerpo().toString()).isEqualTo(200);
        assertThat(d(cierre.cuerpo().path("diferencia"))).isEqualByComparingTo("0");
        assertThat(d(cierre.cuerpo().path("esperado"))).isEqualByComparingTo("155");
    }

    @Test
    void faltanteFueraDeLaToleranciaDespuesDeContar() {
        String s = sesionConVentas();
        contarOk(cajero, s, 110);
        Respuesta r = cerrar(cajero, s, Map.of("contado", 110));
        assertThat(r.codigo()).as(r.cuerpo().toString()).isEqualTo("JUSTIFICACION_REQUERIDA");
        Respuesta ok = cerrar(cajero, s, Map.of("contado", 110, "justificacion", "Vuelto mal dado"));
        assertThat(ok.estado()).as(ok.cuerpo().toString()).isEqualTo(200);
        assertThat(d(ok.cuerpo().path("diferencia"))).isEqualByComparingTo("-20");
    }

    @Test
    void supervisorCierraSinConteoPrevio() {
        String s = sesionConVentas();
        Respuesta r = cerrar(e.token(), s, Map.of("contado", 130));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        assertThat(d(r.cuerpo().path("diferencia"))).isEqualByComparingTo("0");
    }

    @Test
    void supervisorVeLosConteosDeUnaSesionCerrada() {
        String s = sesionConVentas();
        contarOk(cajero, s, 120);
        contarOk(cajero, s, 130);
        Respuesta cierre = cerrar(cajero, s, Map.of("contado", 130));
        assertThat(cierre.estado()).as(cierre.cuerpo().toString()).isEqualTo(200);
        // Cerrada, su titular la ve completa.
        assertThat(d(sesion(cajero, s).path("esperado"))).isEqualByComparingTo("130");

        JsonNode conteos = sesion(e.token(), s).path("conteos");
        assertThat(conteos).hasSize(2);
        String titular = sesion(e.token(), s).path("usuarioId").asText();
        for (int i = 0; i < 2; i++) {
            JsonNode c = conteos.get(i);
            assertThat(c.path("numero").asInt()).isEqualTo(i + 1);
            assertThat(d(c.path("esperado"))).isEqualByComparingTo("130");
            assertThat(c.path("usuarioId").asText()).isEqualTo(titular);
            assertThat(c.path("fechaHora").asText()).isNotBlank();
        }
        assertThat(d(conteos.get(0).path("contado"))).isEqualByComparingTo("120");
    }

    /** Revisión de seguridad: el conteo de la encargada no le dice al cajero el esperado ni le sirve para cerrar. */
    @Test
    void conteoDeLaEncargadaNoSirveAlCajero() {
        String s = sesionConVentas();
        contarOk(e.token(), s, 130);
        JsonNode conteo = sesion(cajero, s).path("conteos").get(0);
        assertThat(d(conteo.path("contado"))).isEqualByComparingTo("130");
        assertThat(conteo.has("esperado")).as(conteo.toString()).isFalse();
        assertThat(conteo.has("diferencia")).isFalse();
        assertThat(d(sesion(e.token(), s).path("conteos").get(0).path("esperado"))).isEqualByComparingTo("130");
        Respuesta r = cerrar(cajero, s, Map.of("contado", 130));
        assertThat(r.codigo()).as(r.cuerpo().toString()).isEqualTo("CONTEO_REQUERIDO");
    }
}
