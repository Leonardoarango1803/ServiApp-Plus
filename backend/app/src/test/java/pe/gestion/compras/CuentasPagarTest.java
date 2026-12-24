package pe.gestion.compras;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;

/** Tareas 7.1 a 7.3: documentos por pagar, deuda inicial, abonos y su origen, anulación, estado de cuenta y antigüedad. */
class CuentasPagarTest extends PruebaCompras {

    private static final String CXP = "/api/v1/cuentas-por-pagar";

    private JsonNode deudaInicial(String proveedor, Object monto, String emision, String vencimiento) {
        return exigir(post_(CXP + "/deudas-iniciales", e.token(), mapa("proveedorId", proveedor, "monto", monto,
                "emision", emision, "vencimiento", vencimiento, "nota", "Saldo del cuaderno")), 201);
    }

    private java.math.BigDecimal deuda(String proveedor) {
        return d(exigir(get_("/api/v1/proveedores/" + proveedor, e.token()), 200).path("deuda"));
    }

    private JsonNode documento(String proveedor, String vencimiento) {
        for (JsonNode x : exigir(get_(CXP + "/documentos?proveedorId=" + proveedor, e.token()), 200)) {
            if (x.path("vencimiento").asText().equals(vencimiento)) return x;
        }
        throw new AssertionError("Documento no encontrado: " + vencimiento);
    }

    @Test
    void documentoPorCompraACreditoYDeudaInicial() {
        String rosita = proveedor("Confecciones Rosita");
        assertThat(post_("/api/v1/fondo-guardado/entradas", e.token(), Map.of("categoria", "APORTE_DUENO",
                "monto", 500, "motivo", "Aporte")).estado()).isEqualTo(201);
        JsonNode c = comprarOk(mapa("proveedorId", rosita, "fecha", "2026-12-03", "pagos",
                List.of(pagoCompra("FONDO", 500)), "lineas", List.of(lineaCompra("Polo", 100, 18.40))));
        JsonNode doc = c.path("documento");
        assertThat(d(doc.path("monto"))).isEqualByComparingTo("1340");
        assertThat(doc.path("vencimiento").asText()).isEqualTo("2026-12-18");
        assertThat(deuda(rosita)).isEqualByComparingTo("1340");

        JsonNode contado = comprarOk(mapa("proveedorId", rosita, "pagos", List.of(pagoCompra("EXTERNO", 50,
                "medio", "YAPE")), "lineas", List.of(lineaCompra("Short", 5, 10))));
        assertThat(contado.path("documento").isMissingNode() || contado.path("documento").isNull()).isTrue();

        String norte = proveedor("Textil Norte");
        JsonNode ini = deudaInicial(norte, 2500, "2026-11-20", null);
        assertThat(ini.path("compraId").isMissingNode() || ini.path("compraId").isNull()).isTrue();
        assertThat(ini.path("nota").asText()).isEqualTo("Saldo del cuaderno");
        assertThat(ini.path("vencimiento").asText()).isEqualTo("2026-12-05");
        assertThat(deuda(norte)).isEqualByComparingTo("2500");
        Respuesta sinNota = post_(CXP + "/deudas-iniciales", e.token(), Map.of("proveedorId", norte, "monto", 10));
        assertThat(sinNota.estado()).isEqualTo(400);
    }

    @Test
    void abonosAplicadosPorVencimientoODocumentoIdempotentesYSinExceso() {
        String rosita = proveedor("Confecciones Rosita");
        deudaInicial(rosita, 600, "2026-12-01", "2026-12-28");
        deudaInicial(rosita, 1340, "2026-12-03", "2026-12-18");

        Respuesta exceso = post_(CXP + "/abonos", e.token(), Map.of("proveedorId", rosita, "origen", "EXTERNO",
                "medio", "TRANSFERENCIA", "monto", 2000));
        assertThat(exceso.estado()).isEqualTo(422);
        assertThat(exceso.codigo()).isEqualTo("ABONO_EXCEDE_DEUDA");
        assertThat(exceso.decimal("deuda")).isEqualByComparingTo("1940");

        // Indicando el documento: solo ese se paga
        String del28 = documento(rosita, "2026-12-28").path("id").asText();
        JsonNode dirigido = exigir(post_(CXP + "/abonos", e.token(), Map.of("proveedorId", rosita, "origen", "EXTERNO",
                "medio", "TRANSFERENCIA", "monto", 600, "documentos", List.of(del28))), 201);
        assertThat(documento(rosita, "2026-12-28").path("estado").asText()).isEqualTo("PAGADO");
        assertThat(d(documento(rosita, "2026-12-18").path("saldo"))).isEqualByComparingTo("1340");
        exigir(post_(CXP + "/abonos/" + dirigido.path("id").asText() + "/anulacion", e.token(),
                Map.of("motivo", "Prueba")), 200);
        assertThat(d(documento(rosita, "2026-12-28").path("saldo"))).isEqualByComparingTo("600");

        // Sin indicar documentos: primero el que vence antes
        Map<String, Object> abono = Map.of("proveedorId", rosita, "origen", "EXTERNO", "medio", "TRANSFERENCIA",
                "referencia", "OP-778812", "monto", 1500);
        Respuesta a1 = ejecutar(post(CXP + "/abonos").header("Idempotency-Key", "abono-1"), e.token(), abono);
        assertThat(a1.estado()).as(a1.cuerpo().toString()).isEqualTo(201);
        Respuesta a2 = ejecutar(post(CXP + "/abonos").header("Idempotency-Key", "abono-1"), e.token(), abono);
        assertThat(a2.estado()).isEqualTo(200);
        assertThat(a2.id()).isEqualTo(a1.id());
        assertThat(a1.cuerpo().path("aplicaciones")).hasSize(2);
        assertThat(documento(rosita, "2026-12-18").path("estado").asText()).isEqualTo("PAGADO");
        assertThat(d(documento(rosita, "2026-12-28").path("saldo"))).isEqualByComparingTo("440");
        assertThat(deuda(rosita)).isEqualByComparingTo("440");
        assertThat(a1.cuerpo().path("referencia").asText()).isEqualTo("OP-778812");
        assertThat(d(fondo().path("saldoGeneral"))).isEqualByComparingTo("0");
    }

    @Test
    void abonoDesdeElFondoYDesdeLaCajaConAnulacion() {
        String rosita = proveedor("Confecciones Rosita");
        deudaInicial(rosita, 1940, "2026-12-01", null);
        String mercaderia = apartado("Mercadería", null, null);
        assertThat(post_("/api/v1/fondo-guardado/entradas", e.token(), Map.of("categoria", "APORTE_DUENO",
                "monto", 900, "motivo", "Aporte", "apartadoId", mercaderia)).estado()).isEqualTo(201);

        JsonNode a = exigir(post_(CXP + "/abonos", e.token(), Map.of("proveedorId", rosita, "origen", "FONDO",
                "apartadoId", mercaderia, "monto", 800)), 201);
        assertThat(d(apartadoDe(fondo(), mercaderia).path("saldo"))).isEqualByComparingTo("100");
        String url = "/api/v1/fondo-guardado/movimientos?desde=" + Fechas.hoy() + "&hasta=" + Fechas.hoy();
        JsonNode movs = get_(url, e.token()).cuerpo();
        JsonNode salida = null;
        for (JsonNode m : movs.path("movimientos")) {
            if (m.path("tipo").asText().equals("SALIDA")) salida = m;
        }
        assertThat(salida.path("naturaleza").asText()).isEqualTo("COMPRA_MERCADERIA");
        assertThat(salida.path("proveedor").asText()).isEqualTo("Confecciones Rosita");
        assertThat(salida.path("referenciaId").asText()).isEqualTo(a.path("id").asText());
        assertThat(d(movs.path("salidasPorNaturaleza").path("COMPRA_MERCADERIA"))).isEqualByComparingTo("800");
        assertThat(deuda(rosita)).isEqualByComparingTo("1140");

        JsonNode anulado = exigir(post_(CXP + "/abonos/" + a.path("id").asText() + "/anulacion", e.token(),
                Map.of("motivo", "Monto equivocado")), 200);
        assertThat(anulado.path("estado").asText()).isEqualTo("ANULADO");
        assertThat(deuda(rosita)).isEqualByComparingTo("1940");
        assertThat(d(apartadoDe(fondo(), mercaderia).path("saldo"))).isEqualByComparingTo("900");
        movs = get_(url, e.token()).cuerpo();
        assertThat(d(movs.path("salidasPorNaturaleza").path("COMPRA_MERCADERIA"))).isEqualByComparingTo("0");
        assertThat(exigir(post_(CXP + "/abonos/" + a.path("id").asText() + "/anulacion", e.token(),
                Map.of("motivo", "Otra vez")), 409)).isNotNull();

        // Desde la caja: egreso "Pago a proveedor"
        modoVentas("DETALLADO");
        String caja = caja("CAJA-1");
        String sesion = abrirOk(e.token(), caja, 300);
        JsonNode c = exigir(post_(CXP + "/abonos", e.token(), Map.of("proveedorId", rosita, "origen", "CAJA",
                "cajaId", caja, "monto", 200)), 201);
        JsonNode s = sesion(e.token(), sesion);
        assertThat(d(s.path("esperado"))).isEqualByComparingTo("100");
        JsonNode egreso = null;
        for (JsonNode m : s.path("movimientos")) {
            if (m.path("referenciaId").asText().equals(c.path("id").asText())) egreso = m;
        }
        assertThat(egreso.path("categoria").asText()).isEqualTo("PAGO_PROVEEDOR");
        assertThat(egreso.path("proveedor").asText()).isEqualTo("Confecciones Rosita");
        exigir(post_(CXP + "/abonos/" + c.path("id").asText() + "/anulacion", e.token(),
                Map.of("motivo", "Error", "cajaId", caja)), 200);
        s = sesion(e.token(), sesion);
        assertThat(d(s.path("esperado"))).isEqualByComparingTo("300");
        assertThat(d(s.path("resumen").path("egresosPorNaturaleza").path("COMPRA_MERCADERIA")))
                .isEqualByComparingTo("0");

        // Con un medio externo no hay movimientos de dinero
        JsonNode ext = exigir(post_(CXP + "/abonos", e.token(), Map.of("proveedorId", rosita, "origen", "EXTERNO",
                "medio", "Transferencia", "referencia", "OP-1", "monto", 1000)), 201);
        assertThat(ext.path("movimientoId").isMissingNode() || ext.path("movimientoId").isNull()).isTrue();
        assertThat(deuda(rosita)).isEqualByComparingTo("940");
        Respuesta sinMedio = post_(CXP + "/abonos", e.token(), Map.of("proveedorId", rosita, "origen", "EXTERNO",
                "monto", 10));
        assertThat(sinMedio.estado()).isEqualTo(400);
    }

    @Test
    void estadoDeCuentaAntiguedadYPorVencer() {
        String rosita = proveedor("Confecciones Rosita");
        String norte = proveedor("Textil Norte");
        deudaInicial(rosita, 300, "2026-11-10", "2026-11-25");
        comprarOk(mapa("proveedorId", rosita, "fecha", "2026-12-03", "lineas", List.of(lineaCompra("Polo", 10, 134))));
        exigir(post_(CXP + "/abonos", e.token(), Map.of("proveedorId", rosita, "origen", "EXTERNO", "medio", "YAPE",
                "monto", 1200, "fecha", "2026-12-05")), 201);

        JsonNode ec = exigir(get_(CXP + "/proveedores/" + rosita + "/estado-cuenta?desde=2026-12-01&hasta=2026-12-31",
                e.token()), 200);
        assertThat(d(ec.path("deudaInicial"))).isEqualByComparingTo("300");
        assertThat(ec.path("movimientos")).hasSize(2);
        assertThat(ec.path("movimientos").get(0).path("tipo").asText()).isEqualTo("COMPRA");
        assertThat(ec.path("movimientos").get(0).path("fecha").asText()).isEqualTo("2026-12-03");
        assertThat(ec.path("movimientos").get(1).path("tipo").asText()).isEqualTo("ABONO");
        assertThat(d(ec.path("cargos"))).isEqualByComparingTo("1340");
        assertThat(d(ec.path("abonos"))).isEqualByComparingTo("1200");
        assertThat(d(ec.path("deudaFinal"))).isEqualByComparingTo("440");

        // Al 2026-12-30 el saldo de 440 venció el 2026-12-18: tramo de 1 a 30 días
        JsonNode ant = exigir(get_(CXP + "/antiguedad?corte=2026-12-30", e.token()), 200);
        assertThat(ant.path("proveedores")).hasSize(1);
        JsonNode t = ant.path("proveedores").get(0).path("tramos");
        assertThat(ant.path("proveedores").get(0).path("proveedor").asText()).isEqualTo("Confecciones Rosita");
        assertThat(d(t.path("de1a30"))).isEqualByComparingTo("440");
        assertThat(d(t.path("total"))).isEqualByComparingTo("440");
        assertThat(d(ant.path("totales").path("total"))).isEqualByComparingTo("440");

        LocalDate hoy = Fechas.hoy();
        deudaInicial(norte, 100, hoy.toString(), hoy.plusDays(6).toString());
        deudaInicial(norte, 200, hoy.toString(), hoy.plusDays(2).toString());
        deudaInicial(norte, 300, hoy.toString(), hoy.plusDays(20).toString());
        JsonNode pv = exigir(get_(CXP + "/por-vencer?dias=7", e.token()), 200);
        List<String> venc = pv.findValuesAsText("vencimiento");
        assertThat(venc).containsSubsequence(hoy.plusDays(2).toString(), hoy.plusDays(6).toString());
        assertThat(venc).doesNotContain(hoy.plusDays(20).toString());
        assertThat(pv.get(0).path("proveedor").asText()).isNotBlank();
    }
}
