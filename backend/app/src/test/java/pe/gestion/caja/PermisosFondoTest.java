package pe.gestion.caja;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Cambio proteger-arqueo-y-fondo (issue #25): del fondo el cajero saca solo para gastos y mercadería; el resto, los
 * traspasos y el paso a la caja los hace quien supervisa o configura.
 */
class PermisosFondoTest extends PruebaCaja {

    private static final String F = "/api/v1/fondo-guardado";

    private String cajero;

    @BeforeEach
    void preparar() {
        modoVentas("DETALLADO");
        cajero = cajero("Cajera");
        Respuesta r = post_(F + "/entradas", e.token(), Map.of("categoria", "APORTE_DUENO", "monto", 1200,
                "motivo", "Aporte"));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
    }

    private Respuesta salida(String token, String categoria, Object monto, Map<String, Object> extra) {
        Map<String, Object> m = new java.util.HashMap<>(Map.of("categoria", categoria, "monto", monto,
                "responsable", "Melany", "motivo", "Prueba"));
        if (extra != null) m.putAll(extra);
        return post_(F + "/salidas", token, m);
    }

    private String saldoGeneral() {
        return fondo().path("saldoGeneral").asText();
    }

    private Respuesta pase(String token, String sesion, Object monto) {
        return post_(F + "/pases-a-caja", token, Map.of("sesionId", sesion, "monto", monto,
                "responsable", "Melany", "motivo", "Sencillo"));
    }

    // ---------- Salidas del fondo ----------

    @Test
    void cajeroPagaUnGastoYMercaderia() {
        Respuesta gasto = salida(cajero, "GASTO_MENOR", 50, null);
        assertThat(gasto.estado()).as(gasto.cuerpo().toString()).isEqualTo(201);
        assertThat(gasto.texto("naturaleza")).isEqualTo("GASTO");
        assertThat(salida(cajero, "COMPRA_MERCADERIA", 100, Map.of("proveedor", "Rosita")).estado()).isEqualTo(201);
        assertThat(d(fondo().path("saldoGeneral"))).isEqualByComparingTo("1050");
    }

    @Test
    void retiroDelDuenoYPagoDePrestamoSinSupervisar() {
        for (String categoria : new String[] {"RETIRO_DUENO", "PAGO_PRESTAMO", "INTERES_PRESTAMO", "PAGO_PERSONAL"}) {
            Respuesta r = salida(cajero, categoria, 500, null);
            assertThat(r.estado()).as(categoria + " " + r.cuerpo()).isEqualTo(403);
            assertThat(r.codigo()).isEqualTo("ACCESO_DENEGADO");
        }
        assertThat(d(fondo().path("saldoGeneral"))).isEqualByComparingTo("1200");
        assertThat(salida(e.token(), "RETIRO_DUENO", 500, null).estado()).isEqualTo(201);
        assertThat(d(fondo().path("saldoGeneral"))).isEqualByComparingTo("700");
    }

    @Test
    void depositoSinSupervisar() {
        sinFinanzas();
        Map<String, Object> banco = Map.of("banco", "BCP", "numeroOperacion", "123456");
        Respuesta r = salida(cajero, "DEPOSITO_BANCO", 700, banco);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(403);
        assertThat(d(fondo().path("saldoGeneral"))).isEqualByComparingTo("1200");
        assertThat(salida(e.token(), "DEPOSITO_BANCO", 700, banco).estado()).isEqualTo(201);
    }

    // ---------- Traspasos ----------

    @Test
    void traspasoSinPermisoParaConfigurar() {
        String casa = apartado("Casa semana 1", 500, null);
        Map<String, Object> t = Map.of("haciaApartadoId", casa, "monto", 100, "motivo", "Meta");
        Respuesta r = post_(F + "/traspasos", cajero, t);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(403);
        JsonNode antes = fondo();
        assertThat(d(antes.path("saldoGeneral"))).isEqualByComparingTo("1200");
        assertThat(d(apartadoDe(antes, casa).path("saldo"))).isEqualByComparingTo("0");

        String encargado = usuario("Encargado", java.util.Set.of("CAJA:VER", "CAJA:CONFIGURAR"));
        Respuesta ok = post_(F + "/traspasos", encargado, t);
        assertThat(ok.estado()).as(ok.cuerpo().toString()).isEqualTo(201);
        assertThat(d(apartadoDe(fondo(), casa).path("saldo"))).isEqualByComparingTo("100");
    }

    // ---------- Retiro del dueño desde la caja ----------

    @Test
    void retiroDelDuenoDesdeLaCajaSinSupervisar() {
        String s = abrirOk(cajero, caja("CAJA-1"), 500);
        Respuesta r = movimiento(cajero, s, "EGRESO", "RETIRO_DUENO", 200, "Para la casa", null);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(403);
        assertThat(r.codigo()).isEqualTo("ACCESO_DENEGADO");
        assertThat(d(sesion(e.token(), s).path("esperado"))).isEqualByComparingTo("500");
        // Los demás egresos siguen como antes.
        egreso(cajero, s, "GASTO_MENOR", 20, "Bolsas");
        assertThat(movimiento(e.token(), s, "EGRESO", "RETIRO_DUENO", 200, "Para la casa", null).estado())
                .isEqualTo(201);
        assertThat(d(sesion(e.token(), s).path("esperado"))).isEqualByComparingTo("280");
    }

    // ---------- Paso del fondo a la caja ----------

    @Test
    void sencilloParaLaCaja() {
        String s = abrirOk(cajero, caja("CAJA-1"), 100);
        Respuesta r = pase(e.token(), s, 200);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        assertThat(d(fondo().path("saldoGeneral"))).isEqualByComparingTo("1000");

        JsonNode sesion = sesion(e.token(), s);
        assertThat(d(sesion.path("esperado"))).isEqualByComparingTo("300");
        assertThat(sesion.path("resumen").path("porMedioPago")).isEmpty();
        assertThat(d(sesion.path("resumen").path("ingresosPorNaturaleza").path("TRASLADO"))).isEqualByComparingTo("200");
        JsonNode ingreso = sesion.path("movimientos").get(0);
        assertThat(ingreso.path("categoria").asText()).isEqualTo("REPOSICION_FONDO");
        assertThat(ingreso.path("naturaleza").asText()).isEqualTo("TRASLADO");

        String hoy = pe.gestion.compartido.tiempo.Fechas.hoy().toString();
        JsonNode salidaFondo = null;
        for (JsonNode m : get_(F + "/movimientos?desde=" + hoy + "&hasta=" + hoy, e.token()).cuerpo().path("movimientos")) {
            if ("SALIDA".equals(m.path("tipo").asText())) salidaFondo = m;
        }
        assertThat(salidaFondo).isNotNull();
        assertThat(salidaFondo.path("naturaleza").asText()).isEqualTo("TRASLADO");
        assertThat(salidaFondo.path("sesionId").asText()).isEqualTo(s);
        assertThat(ingreso.path("referenciaId").asText()).isEqualTo(salidaFondo.path("id").asText());
    }

    @Test
    void pasoSinSaldoNoCambiaNada() {
        String s = abrirOk(cajero, caja("CAJA-1"), 100);
        Respuesta r = pase(e.token(), s, 1500);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("SALDO_INSUFICIENTE");
        assertThat(d(fondo().path("saldoGeneral"))).isEqualByComparingTo("1200");
        assertThat(sesion(e.token(), s).path("movimientos")).isEmpty();
    }

    @Test
    void pasoAUnaSesionCerrada() {
        String s = abrirOk(e.token(), caja("CAJA-1"), 100);
        assertThat(cerrar(e.token(), s, Map.of("contado", 100)).estado()).isEqualTo(200);
        Respuesta r = pase(e.token(), s, 200);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(409);
        assertThat(d(fondo().path("saldoGeneral"))).isEqualByComparingTo("1200");
    }

    @Test
    void pasoSinSupervisar() {
        String s = abrirOk(cajero, caja("CAJA-1"), 100);
        Respuesta r = pase(cajero, s, 200);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(403);
        assertThat(d(fondo().path("saldoGeneral"))).isEqualByComparingTo("1200");
        assertThat(sesion(e.token(), s).path("movimientos")).isEmpty();
    }
}
