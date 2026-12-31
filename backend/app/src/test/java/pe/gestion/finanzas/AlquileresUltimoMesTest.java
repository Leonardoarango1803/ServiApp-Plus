package pe.gestion.finanzas;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Cambio cobrar-ultimo-mes-alquiler (#29): el último mes completo o por días, y la renta pagada de más. Usa febrero y
 * abril de 2026, ya pasados, para que los días del mes no dependan de la fecha en que corre la prueba.
 */
class AlquileresUltimoMesTest extends PruebaGastosAlquileres {

    private static final String FEB = "2026-02";
    private static final String MAR = "2026-03";

    private String stand(Object... extra) {
        Map<String, Object> d = mapa("direccion", "COBRADO", "contraparte", "Rosa Huamán", "espacio", "Stand 2",
                "inicio", FEB + "-01", "diaPago", 5, "renta", 600);
        d.putAll(mapa(extra));
        return exigir(post_(ALQUILERES, e.token(), d), 201).path("id").asText();
    }

    private void cargo(String contrato, String mes, Object monto) {
        exigir(post_(ALQUILERES + "/cuotas/" + cuota(contrato, mes).path("id").asText() + "/cargos", e.token(),
                mapa("concepto", "Luz " + mes, "monto", monto)), 200);
    }

    private Respuesta finalizar(String contrato, Object... kv) {
        return post_(ALQUILERES + "/" + contrato + "/finalizacion", e.token(), mapa(kv));
    }

    private JsonNode finalizarOk(String contrato, Object... kv) {
        Respuesta r = finalizar(contrato, kv);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        return r.cuerpo();
    }

    private static JsonNode cuotaDe(JsonNode contrato, String mes) {
        for (JsonNode q : contrato.path("cuotas")) {
            if (q.path("mes").asText().equals(mes)) return q;
        }
        throw new AssertionError("Sin cuota de " + mes);
    }

    private static List<String> detalles(JsonNode contrato, String tipo) {
        return lista(contrato.path("eventos")).stream().filter(x -> x.path("tipo").asText().equals(tipo))
                .map(x -> x.path("detalle").asText()).toList();
    }

    private static List<BigDecimal> montos(List<JsonNode> movimientos) {
        return movimientos.stream().map(m -> d(m.path("monto"))).toList();
    }

    // ---------- Cobro del último mes ----------

    @Test
    void rosaSeVaAMitadDeFebrero() {
        String stand = stand();
        JsonNode c = finalizarOk(stand, "fin", FEB + "-14", "ultimoMes", "PROPORCIONAL");
        JsonNode feb = cuotaDe(c, FEB);
        assertThat(d(feb.path("renta"))).isEqualByComparingTo("300");
        assertThat(d(feb.path("rentaCompleta"))).isEqualByComparingTo("600");
        assertThat(d(feb.path("rentaDevuelta"))).isEqualByComparingTo("0");
        assertThat(d(c.path("deuda"))).isEqualByComparingTo("300");
        assertThat(c.path("cuotas")).hasSize(1);
        assertThat(detalles(c, "ULTIMO_MES")).singleElement().asString()
                .contains("2026-02: 14 de 28 días, de 600.00 a 300.00");

        // Sin indicar el último mes, se cobra completo como siempre.
        JsonNode completo = finalizarOk(stand(), "fin", FEB + "-14");
        assertThat(d(cuotaDe(completo, FEB).path("renta"))).isEqualByComparingTo("600");
        assertThat(cuotaDe(completo, FEB).path("rentaCompleta").isNull()
                || !cuotaDe(completo, FEB).has("rentaCompleta")).isTrue();
        assertThat(detalles(completo, "ULTIMO_MES")).isEmpty();
        JsonNode explicito = finalizarOk(stand(), "fin", FEB + "-14", "ultimoMes", "COMPLETO");
        assertThat(d(cuotaDe(explicito, FEB).path("renta"))).isEqualByComparingTo("600");

        // Empieza y termina el mismo mes: 10 de 30 días.
        JsonNode abril = finalizarOk(stand("inicio", "2026-04-11"), "fin", "2026-04-20", "ultimoMes", "PROPORCIONAL");
        assertThat(d(cuotaDe(abril, "2026-04").path("renta"))).isEqualByComparingTo("200");
        assertThat(detalles(abril, "ULTIMO_MES")).singleElement().asString().contains("10 de 30 días");

        // Valor no permitido.
        String otro = stand();
        Respuesta quincena = finalizar(otro, "fin", FEB + "-14", "ultimoMes", "QUINCENA");
        assertThat(quincena.estado()).isEqualTo(400);
        assertThat(quincena.cuerpo().toString()).contains("ultimoMes");
        assertThat(contrato(otro).path("estado").asText()).isEqualTo("VIGENTE");

        // Por días, el fin no puede ser futuro: los meses hasta el fin todavía no existen.
        Respuesta futuro = finalizar(otro, "fin", hoy().plusMonths(2).toString(), "ultimoMes", "PROPORCIONAL");
        assertThat(futuro.estado()).isEqualTo(400);
        assertThat(futuro.cuerpo().toString()).contains("fin");
        assertThat(contrato(otro).path("estado").asText()).isEqualTo("VIGENTE");
    }

    @Test
    void cargosMoraYMesesPosteriores() {
        // La luz se cobra completa.
        String conLuz = stand();
        cargo(conLuz, FEB, 58.92);
        JsonNode c = finalizarOk(conLuz, "fin", FEB + "-14", "ultimoMes", "PROPORCIONAL");
        assertThat(d(cuotaDe(c, FEB).path("saldo"))).isEqualByComparingTo("358.92");

        // La mora que ya corrió sigue completa aunque la renta quede pagada.
        String conMora = stand("moraTipo", "FIJA", "moraMonto", 20);
        cobrarOk(conMora, "monto", 300, "origen", "EXTERNO", "fecha", FEB + "-01");
        assertThat(d(cuota(conMora, FEB).path("mora"))).isEqualByComparingTo("20");
        JsonNode m = finalizarOk(conMora, "fin", FEB + "-14", "ultimoMes", "PROPORCIONAL");
        assertThat(d(cuotaDe(m, FEB).path("renta"))).isEqualByComparingTo("300");
        assertThat(d(cuotaDe(m, FEB).path("saldoMora"))).isEqualByComparingTo("20");
        assertThat(d(cuotaDe(contrato(conMora), FEB).path("saldo"))).isEqualByComparingTo("20");

        // Marzo pagado por adelantado: queda en cero y todo lo de más se devuelve.
        String adelantado = stand();
        cobrarOk(adelantado, "monto", 1200, "origen", "EXTERNO", "fecha", MAR + "-01");
        JsonNode a = finalizarOk(adelantado, "fin", FEB + "-14", "ultimoMes", "PROPORCIONAL", "origen", "EXTERNO");
        assertThat(a.path("cuotas")).hasSize(2);
        assertThat(d(cuotaDe(a, FEB).path("renta"))).isEqualByComparingTo("300");
        assertThat(d(cuotaDe(a, FEB).path("rentaDevuelta"))).isEqualByComparingTo("300");
        assertThat(d(cuotaDe(a, MAR).path("renta"))).isEqualByComparingTo("0");
        assertThat(d(cuotaDe(a, MAR).path("rentaDevuelta"))).isEqualByComparingTo("600");
        assertThat(d(a.path("deuda"))).isEqualByComparingTo("0");
        assertThat(detalles(a, "ULTIMO_MES")).hasSize(2).anyMatch(x -> x.contains("pagado de más 600.00"));
        assertThat(detalles(a, "FINALIZACION")).singleElement().asString().contains("900.00");
        // Pide el origen para devolverlo.
        String sinOrigen = stand();
        cobrarOk(sinOrigen, "monto", 600, "origen", "EXTERNO", "fecha", FEB + "-01");
        assertThat(finalizar(sinOrigen, "fin", FEB + "-14", "ultimoMes", "PROPORCIONAL").estado()).isEqualTo(400);
        assertThat(contrato(sinOrigen).path("estado").asText()).isEqualTo("VIGENTE");
    }

    // ---------- Devolución de la renta pagada de más ----------

    @Test
    void garantiaYRentaDevueltasDesdeLaCaja() {
        String caja = caja("CAJA-1");
        String sesion = abrirOk(e.token(), caja, 800);
        String stand = stand("garantia", 1200);
        exigir(post_(ALQUILERES + "/" + stand + "/garantia", e.token(), mapa("origen", "CAJA", "cajaId", caja)), 200);
        cobrarOk(stand, "monto", 600, "origen", "EXTERNO", "fecha", FEB + "-01");
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("2000");

        JsonNode c = finalizarOk(stand, "fin", FEB + "-14", "ultimoMes", "PROPORCIONAL", "origen", "CAJA",
                "cajaId", caja);
        assertThat(c.path("garantiaEstado").asText()).isEqualTo("LIQUIDADA");
        assertThat(montos(movimientosCaja(sesion, "DEVOLUCION_GARANTIA")))
                .usingElementComparator(BigDecimal::compareTo).containsExactly(new BigDecimal("1200"));
        List<JsonNode> alquiler = movimientosCaja(sesion, "DEVOLUCION_ALQUILER");
        assertThat(montos(alquiler)).usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("300"));
        assertThat(alquiler.get(0).path("naturaleza").asText()).isEqualTo("GASTO");
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("500");

        // Sin garantía, solo sale la devolución de alquiler.
        String sinGarantia = stand();
        cobrarOk(sinGarantia, "monto", 600, "origen", "EXTERNO", "fecha", FEB + "-01");
        finalizarOk(sinGarantia, "fin", FEB + "-14", "ultimoMes", "PROPORCIONAL", "origen", "CAJA", "cajaId", caja);
        assertThat(montos(movimientosCaja(sesion, "DEVOLUCION_ALQUILER"))).hasSize(2);
        assertThat(movimientosCaja(sesion, "DEVOLUCION_GARANTIA")).hasSize(1);
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("200");
    }

    @Test
    void rentaDeMasCubreUnCargoYElArrendadorDevuelve() {
        // Sin garantía: los 58.92 de luz se cubren con la renta de más y se devuelven 241.08 a la cuenta.
        String bcp = banco("BCP Tienda", 1000, "2026-01-01");
        String stand = stand();
        cobrarOk(stand, "monto", 600, "origen", "EXTERNO", "fecha", FEB + "-01");
        cargo(stand, FEB, 58.92);
        JsonNode c = finalizarOk(stand, "fin", FEB + "-14", "ultimoMes", "PROPORCIONAL", "origen", "CUENTA",
                "cuentaId", bcp);
        assertThat(d(c.path("deuda"))).isEqualByComparingTo("0");
        JsonNode compensado = lista(c.path("pagos")).stream().filter(p -> p.path("conGarantia").asBoolean())
                .findFirst().orElseThrow();
        assertThat(d(compensado.path("monto"))).isEqualByComparingTo("58.92");
        assertThat(compensado.path("referencia").asText()).isEqualTo("Renta pagada de más");
        assertThat(saldo(bcp)).isEqualByComparingTo("758.92");
        assertThat(lista(movimientosHoy(bcp))).extracting(m -> m.path("tipo").asText() + " "
                + m.path("categoria").asText() + " " + d(m.path("monto")).stripTrailingZeros().toPlainString())
                .containsExactlyInAnyOrder("INGRESO REEMBOLSO_SERVICIOS 58.92", "EGRESO DEVOLUCION_ALQUILER 58.92",
                        "EGRESO DEVOLUCION_ALQUILER 241.08");
        // El cobro compensado no se anula.
        assertThat(post_(ALQUILERES + "/pagos/" + compensado.path("id").asText() + "/anulacion", e.token(),
                mapa("motivo", "x")).estado()).isEqualTo(409);

        // Un contrato PAGADO: el arrendador devuelve 1250.00 a la cuenta como "Alquiler devuelto".
        String cuenta = banco("BCP Local", 10000, "2026-01-01");
        String local = exigir(post_(ALQUILERES, e.token(), mapa("direccion", "PAGADO", "contraparte",
                "Inmobiliaria Sol", "espacio", "Local", "inicio", FEB + "-01", "diaPago", 1, "renta", 2500)), 201)
                .path("id").asText();
        cobrarOk(local, "monto", 2500, "origen", "CUENTA", "cuentaId", cuenta, "fecha", FEB + "-01");
        finalizarOk(local, "fin", FEB + "-14", "ultimoMes", "PROPORCIONAL", "origen", "CUENTA", "cuentaId", cuenta);
        JsonNode devuelto = lista(movimientosHoy(cuenta)).stream()
                .filter(m -> m.path("categoria").asText().equals("ALQUILER_DEVUELTO")).findFirst().orElseThrow();
        assertThat(devuelto.path("tipo").asText()).isEqualTo("INGRESO");
        assertThat(devuelto.path("naturaleza").asText()).isEqualTo("OTRO_INGRESO");
        assertThat(d(devuelto.path("monto"))).isEqualByComparingTo("1250");
        assertThat(saldo(cuenta)).isEqualByComparingTo("8750");
    }

    @Test
    void primeroLaGarantiaDespuesLaRenta() {
        // 58.92 de deuda, 1200.00 de garantía y 300.00 de renta de más: la garantía cubre la deuda y 1141.08 de los
        // daños; la renta, los 158.92 restantes, y se devuelven 141.08.
        String bcp = banco("BCP Tienda", 5000, "2026-01-01");
        String stand = stand("garantia", 1200);
        exigir(post_(ALQUILERES + "/" + stand + "/garantia", e.token(), mapa("origen", "EXTERNO")), 200);
        cobrarOk(stand, "monto", 600, "origen", "EXTERNO", "fecha", FEB + "-01");
        cargo(stand, FEB, 58.92);
        Respuesta excede = finalizar(stand, "fin", FEB + "-14", "ultimoMes", "PROPORCIONAL", "origen", "CUENTA",
                "cuentaId", bcp, "danos", List.of(mapa("concepto", "Vidrio", "monto", 1441.09)));
        assertThat(excede.estado()).isEqualTo(400);
        assertThat(excede.cuerpo().toString()).contains("danos");
        assertThat(d(cuota(stand, FEB).path("renta"))).isEqualByComparingTo("600");

        JsonNode c = finalizarOk(stand, "fin", FEB + "-14", "ultimoMes", "PROPORCIONAL", "origen", "CUENTA",
                "cuentaId", bcp, "danos", List.of(mapa("concepto", "Vidrio", "monto", 1300)));
        assertThat(d(c.path("deuda"))).isEqualByComparingTo("0");
        assertThat(c.path("garantias")).extracting(g -> g.path("tipo").asText() + " "
                + d(g.path("monto")).stripTrailingZeros().toPlainString())
                .containsExactly("ENTRADA 1200", "APLICACION_DEUDA 58.92", "DESCUENTO 1141.08");
        List<String> movs = lista(movimientosHoy(bcp)).stream().map(m -> m.path("tipo").asText() + " "
                + m.path("categoria").asText() + " " + d(m.path("monto")).stripTrailingZeros().toPlainString()).toList();
        assertThat(movs).containsExactlyInAnyOrder(
                "INGRESO REEMBOLSO_SERVICIOS 58.92", "EGRESO DEVOLUCION_GARANTIA 58.92",
                "INGRESO DANOS_COBRADOS 1141.08", "EGRESO DEVOLUCION_GARANTIA 1141.08",
                "INGRESO DANOS_COBRADOS 158.92", "EGRESO DEVOLUCION_ALQUILER 158.92",
                "EGRESO DEVOLUCION_ALQUILER 141.08");
        assertThat(saldo(bcp)).isEqualByComparingTo("4858.92");
    }

    @Test
    void sinEfectivoNoCambiaNada() {
        modoVentas("DETALLADO");
        String caja = caja("CAJA-1");
        String sesion = abrirOk(e.token(), caja, 100);
        String stand = stand();
        cobrarOk(stand, "monto", 600, "origen", "EXTERNO", "fecha", FEB + "-01");
        int cuotas = contrato(stand).path("cuotas").size();
        Respuesta r = finalizar(stand, "fin", FEB + "-14", "ultimoMes", "PROPORCIONAL", "origen", "CAJA",
                "cajaId", caja);
        assertThat(r.codigo()).isEqualTo("EFECTIVO_INSUFICIENTE");
        JsonNode c = contrato(stand);
        assertThat(c.path("estado").asText()).isEqualTo("VIGENTE");
        assertThat(c.path("cuotas")).hasSize(cuotas);
        assertThat(d(cuotaDe(c, FEB).path("renta"))).isEqualByComparingTo("600");
        assertThat(d(cuotaDe(c, FEB).path("rentaDevuelta"))).isEqualByComparingTo("0");
        assertThat(detalles(c, "ULTIMO_MES")).isEmpty();
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("100");
    }

    // ---------- Anulación ----------

    @Test
    void anularCobrosDelUltimoMes() {
        // El cobro de un mes con renta devuelta no se anula.
        String stand = stand();
        String pago = cobrarOk(stand, "monto", 600, "origen", "EXTERNO", "fecha", FEB + "-01").path("pago")
                .path("id").asText();
        finalizarOk(stand, "fin", FEB + "-14", "ultimoMes", "PROPORCIONAL", "origen", "EXTERNO");
        Respuesta r = post_(ALQUILERES + "/pagos/" + pago + "/anulacion", e.token(), mapa("motivo", "Error"));
        assertThat(r.estado()).isEqualTo(409);
        assertThat(d(cuota(stand, FEB).path("pagado"))).isEqualByComparingTo("300");
        assertThat(lista(contrato(stand).path("pagos")).get(0).path("estado").asText()).isNotEqualTo("ANULADO");

        // El Yape del último mes que no llegó sí se anula: vuelve la deuda sobre la renta por días.
        String bcp = banco("BCP Tienda", 0, "2026-01-01");
        String otro = stand();
        String yape = cobrarOk(otro, "monto", 200, "origen", "CUENTA", "cuentaId", bcp, "fecha", FEB + "-01")
                .path("pago").path("id").asText();
        finalizarOk(otro, "fin", FEB + "-14", "ultimoMes", "PROPORCIONAL");
        assertThat(d(cuota(otro, FEB).path("saldo"))).isEqualByComparingTo("100");
        exigir(post_(ALQUILERES + "/pagos/" + yape + "/anulacion", e.token(), mapa("motivo", "El Yape no llegó")), 200);
        assertThat(d(cuota(otro, FEB).path("saldo"))).isEqualByComparingTo("300");
        assertThat(saldo(bcp)).isEqualByComparingTo("0");
    }

    @Test
    void categoriasNuevasUnaSolaVez() {
        for (String[] l : new String[][] {{"CATEGORIA_EGRESO_CAJA", "DEVOLUCION_ALQUILER"},
                {"CATEGORIA_INGRESO_CAJA", "ALQUILER_DEVUELTO"}}) {
            List<JsonNode> items = lista(exigir(get_("/api/v1/listas/" + l[0], e.token()), 200)).stream()
                    .filter(x -> x.path("codigo").asText().equals(l[1])).toList();
            assertThat(items).as(l[1]).hasSize(1);
        }
    }
}
