package pe.gestion.finanzas;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** Cambio gastos-fijos-y-alquileres, tareas 4.1 a 4.5: cobros, dinero, anulación, garantía, consultas y API. */
class AlquileresCobrosTest extends PruebaGastosAlquileres {

    private String stand(String inicio, Object renta, Object... extra) {
        Map<String, Object> d = mapa("direccion", "COBRADO", "contraparte", "Rosa Huamán", "espacio", "Stand 2",
                "inicio", inicio, "diaPago", 5, "renta", renta);
        d.putAll(mapa(extra));
        return exigir(post_(ALQUILERES, e.token(), d), 201).path("id").asText();
    }

    private String local(String inicio, Object... extra) {
        Map<String, Object> d = mapa("direccion", "PAGADO", "contraparte", "Inmobiliaria Sol", "espacio", "Local",
                "inicio", inicio, "diaPago", 1, "renta", 2500);
        d.putAll(mapa(extra));
        return exigir(post_(ALQUILERES, e.token(), d), 201).path("id").asText();
    }

    private void cargo(String contrato, String mes, Object monto) {
        exigir(post_(ALQUILERES + "/cuotas/" + cuota(contrato, mes).path("id").asText() + "/cargos", e.token(),
                mapa("concepto", "Luz " + mes, "monto", monto)), 200);
    }

    private JsonNode garantia(String contrato, Object... kv) {
        return exigir(post_(ALQUILERES + "/" + contrato + "/garantia", e.token(), mapa(kv)), 200);
    }

    private Respuesta finalizar(String contrato, Object... kv) {
        return post_(ALQUILERES + "/" + contrato + "/finalizacion", e.token(), mapa(kv));
    }

    private static String pagoId(JsonNode r) {
        return r.path("pago").path("id").asText();
    }

    // ---------- 4.1 Cobros y dinero ----------

    @Test
    void cobrosEnOrdenYDineroEnLaCuenta() {
        String stand = stand(mes(-3) + "-01", 600);
        cargo(stand, mes(-3), 58.92);

        // Rosa paga enero y parte de febrero
        JsonNode r = cobrarOk(stand, "monto", 900, "origen", "EXTERNO", "medio", "Efectivo al dueño");
        assertThat(cuota(stand, mes(-3)).path("estado").asText()).isEqualTo("PAGADA");
        JsonNode feb = cuota(stand, mes(-2));
        assertThat(d(feb.path("pagado"))).isEqualByComparingTo("241.08");
        assertThat(d(feb.path("saldo"))).isEqualByComparingTo("358.92");
        assertThat(r.path("pago").path("aplicaciones")).extracting(x -> x.path("concepto").asText())
                .containsExactly("CARGO", "RENTA", "RENTA");

        // Cobro mayor que la deuda
        BigDecimal deuda = d(contrato(stand).path("deuda"));
        Respuesta excede = cobrar(stand, "monto", deuda.add(BigDecimal.ONE), "origen", "EXTERNO");
        assertThat(excede.codigo()).isEqualTo("PAGO_EXCEDE_DEUDA");
        assertThat(d(excede.cuerpo().path("pendiente"))).isEqualByComparingTo(deuda);

        // Cobro del stand en la cuenta: un ingreso por categoría, OTRO_INGRESO, con la referencia al cobro
        String otro = stand(mes(-1) + "-01", 600);
        cargo(otro, mes(-1), 58.92);
        String bcp = banco("BCP Tienda", 0, mes(-2) + "-01");
        JsonNode yape = cobrarOk(otro, "monto", 658.92, "origen", "CUENTA", "cuentaId", bcp, "medio", "Yape");
        assertThat(saldo(bcp)).isEqualByComparingTo("658.92");
        List<JsonNode> movs = lista(movimientosHoy(bcp));
        assertThat(movs).hasSize(2);
        assertThat(movs).allMatch(m -> m.path("naturaleza").asText().equals("OTRO_INGRESO")
                && m.path("tipo").asText().equals("INGRESO")
                && m.path("referenciaId").asText().equals(pagoId(yape)));
        assertThat(movs).extracting(m -> m.path("categoria").asText() + " " + d(m.path("monto")).stripTrailingZeros()
                .toPlainString()).containsExactlyInAnyOrder("ALQUILER_COBRADO 600", "REEMBOLSO_SERVICIOS 58.92");

        // Yape que no llegó: vuelven los saldos y la cuenta registra la reversión
        exigir(post_(ALQUILERES + "/pagos/" + pagoId(yape) + "/anulacion", e.token(),
                mapa("motivo", "El Yape no llegó")), 200);
        assertThat(d(cuota(otro, mes(-1)).path("saldo"))).isEqualByComparingTo("658.92");
        assertThat(saldo(bcp)).isEqualByComparingTo("0");
        assertThat(lista(movimientosHoy(bcp))).filteredOn(m -> m.path("tipo").asText().equals("EGRESO")).hasSize(2);
        assertThat(post_(ALQUILERES + "/pagos/" + pagoId(yape) + "/anulacion", e.token(),
                mapa("motivo", "Otra vez")).estado()).isEqualTo(409);
        JsonNode anulado = lista(contrato(otro).path("pagos")).get(0);
        assertThat(anulado.path("estado").asText()).isEqualTo("ANULADO");
    }

    @Test
    void alquilerDelLocalDesdeElFondo() {
        String local = local(mes(-2) + "-01");
        exigir(post_(ALQUILERES + "/cuotas/" + cuota(local, mes(-2)).path("id").asText() + "/cargos", e.token(),
                mapa("concepto", "Arbitrios", "monto", 120)), 200);
        String apartado = apartado("Alquiler", null, null);
        assertThat(entradaFondo(apartado, 3000).estado()).isEqualTo(201);

        JsonNode pago = cobrarOk(local, "monto", 2620, "origen", "FONDO", "apartadoId", apartado);
        assertThat(cuota(local, mes(-2)).path("estado").asText()).isEqualTo("PAGADA");
        assertThat(d(apartadoDe(fondo(), apartado).path("saldo"))).isEqualByComparingTo("380");
        JsonNode consulta = exigir(get_("/api/v1/fondo-guardado/movimientos?desde=" + hoy() + "&hasta=" + hoy(),
                e.token()), 200);
        List<JsonNode> salidas = lista(consulta.path("movimientos")).stream()
                .filter(m -> m.path("referenciaId").asText().equals(pagoId(pago))).toList();
        assertThat(salidas).extracting(m -> m.path("categoria").asText()).containsExactlyInAnyOrder("ALQUILER",
                "SERVICIOS");
        assertThat(salidas).allMatch(m -> m.path("naturaleza").asText().equals("GASTO"));
        assertThat(d(consulta.path("salidasPorNaturaleza").path("GASTO"))).isEqualByComparingTo("2620");
    }

    // ---------- 4.2 Anulación de contratos ----------

    @Test
    void anulacionDeContratos() {
        String stand = stand(mes(-1) + "-01", 600);
        cobrarOk(stand, "monto", 100, "origen", "EXTERNO");
        assertThat(post_(ALQUILERES + "/" + stand + "/anulacion", e.token(), mapa("motivo", "Error")).codigo())
                .isEqualTo("CONTRATO_CON_MOVIMIENTOS");

        String errado = stand(mes(0) + "-01", 500);
        JsonNode anulado = exigir(post_(ALQUILERES + "/" + errado + "/anulacion", e.token(),
                mapa("motivo", "Registrado dos veces")), 200);
        assertThat(anulado.path("estado").asText()).isEqualTo("ANULADO");
        assertThat(cobrar(errado, "monto", 10, "origen", "EXTERNO").codigo()).isEqualTo("CONTRATO_NO_VIGENTE");
    }

    // ---------- 4.3 Garantía y finalización ----------

    @Test
    void garantiaRecibidaYEntregada() {
        String caja = caja("CAJA-1");
        String sesion = abrirOk(e.token(), caja, 500);
        String stand = stand(mes(0) + "-01", 600, "garantia", 1200);
        assertThat(contrato(stand).path("garantiaEstado").asText()).isEqualTo("PENDIENTE");
        JsonNode c = garantia(stand, "origen", "CAJA", "cajaId", caja);
        assertThat(c.path("garantiaEstado").asText()).isEqualTo("RECIBIDA");
        JsonNode ingreso = movimientosCaja(sesion, "GARANTIA_RECIBIDA").get(0);
        assertThat(ingreso.path("naturaleza").asText()).isEqualTo("FINANCIAMIENTO");
        assertThat(d(ingreso.path("monto"))).isEqualByComparingTo("1200");
        assertThat(post_(ALQUILERES + "/" + stand + "/garantia", e.token(), mapa("origen", "EXTERNO")).estado())
                .isEqualTo(409);

        String bcp = banco("BCP Tienda", 10000, mes(-1) + "-01");
        String local = local(mes(0) + "-01");
        JsonNode l = garantia(local, "monto", 5000, "origen", "CUENTA", "cuentaId", bcp);
        assertThat(l.path("garantiaEstado").asText()).isEqualTo("ENTREGADA");
        JsonNode egreso = lista(movimientosHoy(bcp)).get(0);
        assertThat(egreso.path("tipo").asText()).isEqualTo("EGRESO");
        assertThat(egreso.path("naturaleza").asText()).isEqualTo("FINANCIAMIENTO");
        assertThat(saldo(bcp)).isEqualByComparingTo("5000");
    }

    @Test
    void rosaDejaElStand() {
        String caja = caja("CAJA-1");
        String sesion = abrirOk(e.token(), caja, 500);
        String stand = stand(mes(-1) + "-01", 600, "garantia", 1200);
        garantia(stand, "origen", "CAJA", "cajaId", caja);
        cobrarOk(stand, "monto", 841.08, "origen", "EXTERNO");
        assertThat(d(contrato(stand).path("deuda"))).isGreaterThanOrEqualTo(new BigDecimal("358.92"));
        BigDecimal esperado = d(sesion(e.token(), sesion).path("esperado"));
        assertThat(esperado).isEqualByComparingTo("1700");

        JsonNode c = exigir(finalizar(stand, "fin", hoy().toString(), "origen", "CAJA", "cajaId", caja,
                "danos", List.of(mapa("concepto", "Vidrio roto", "monto", 100)), "nota", "Deja el stand"), 200);
        assertThat(c.path("estado").asText()).isEqualTo("FINALIZADO");
        assertThat(c.path("garantiaEstado").asText()).isEqualTo("LIQUIDADA");
        assertThat(d(c.path("deuda"))).isEqualByComparingTo("0");
        assertThat(c.path("cuotas")).hasSize(2);
        JsonNode conGarantia = lista(c.path("pagos")).stream().filter(p -> p.path("conGarantia").asBoolean())
                .findFirst().orElseThrow();
        assertThat(d(conGarantia.path("monto"))).isEqualByComparingTo("358.92");
        assertThat(c.path("garantias")).extracting(g -> g.path("tipo").asText())
                .containsExactly("ENTRADA", "APLICACION_DEUDA", "DESCUENTO", "DEVOLUCION");

        JsonNode s = sesion(e.token(), sesion);
        assertThat(d(s.path("esperado"))).isEqualByComparingTo(esperado.subtract(new BigDecimal("741.08")));
        assertThat(d(s.path("resumen").path("ingresosPorNaturaleza").path("OTRO_INGRESO")))
                .isEqualByComparingTo("458.92");
        assertThat(d(movimientosCaja(sesion, "DANOS_COBRADOS").get(0).path("monto"))).isEqualByComparingTo("100");
        assertThat(movimientosCaja(sesion, "DEVOLUCION_GARANTIA")).extracting(m -> d(m.path("monto")))
                .usingComparatorForType(BigDecimal::compareTo, BigDecimal.class)
                .containsExactlyInAnyOrder(new BigDecimal("358.92"), new BigDecimal("100"), new BigDecimal("741.08"));
        // Un cobro hecho con la garantía no se anula
        assertThat(post_(ALQUILERES + "/pagos/" + conGarantia.path("id").asText() + "/anulacion", e.token(),
                mapa("motivo", "x")).estado()).isEqualTo(409);
    }

    @Test
    void deudaMayorQueLaGarantiaYSinEfectivo() {
        String stand = stand(mes(-1) + "-01", 750, "garantia", 1200);
        garantia(stand, "origen", "EXTERNO");
        JsonNode c = exigir(finalizar(stand, "fin", hoy().toString(), "origen", "EXTERNO"), 200);
        assertThat(c.path("estado").asText()).isEqualTo("FINALIZADO");
        assertThat(d(c.path("deuda"))).isEqualByComparingTo("300");
        assertThat(c.path("garantias")).extracting(g -> g.path("tipo").asText())
                .containsExactly("ENTRADA", "APLICACION_DEUDA");
        // La deuda que queda se sigue cobrando
        cobrarOk(stand, "monto", 300, "origen", "EXTERNO");
        assertThat(d(contrato(stand).path("deuda"))).isEqualByComparingTo("0");

        // Devolución de garantía sin efectivo en la caja
        modoVentas("DETALLADO");
        String caja = caja("CAJA-1");
        String sesion = abrirOk(e.token(), caja, 500);
        String otro = stand(mes(-1) + "-01", 600, "garantia", 1200);
        garantia(otro, "origen", "EXTERNO");
        cobrarOk(otro, "monto", 841.08, "origen", "EXTERNO");
        Respuesta sinEfectivo = finalizar(otro, "fin", hoy().toString(), "origen", "CAJA", "cajaId", caja);
        assertThat(sinEfectivo.codigo()).isEqualTo("EFECTIVO_INSUFICIENTE");
        assertThat(contrato(otro).path("estado").asText()).isEqualTo("VIGENTE");
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("500");
    }

    // ---------- 4.4 Consultas ----------

    @Test
    void vencimientosYNetoDelLocal() {
        String local = local(mes(-2) + "-01");
        LocalDate en3 = hoy().plusDays(3);
        String a = stand(mes(-2) + "-01", 600, "contratoLocalId", local);
        exigir(post_(ALQUILERES, e.token(), mapa("direccion", "COBRADO", "contraparte", "Juan Pari", "espacio",
                "Stand 3", "inicio", mes(-2) + "-01", "diaPago", 5, "renta", 450, "contratoLocalId", local)), 201);
        String b = exigir(post_(ALQUILERES, e.token(), mapa("direccion", "COBRADO", "contraparte", "Ana Soto",
                "espacio", "Vitrina", "inicio", hoy().toString(), "diaPago", en3.getDayOfMonth(), "renta", 100)), 201)
                .path("id").asText();

        // Alquileres de la semana
        List<JsonNode> v = lista(exigir(get_(ALQUILERES + "/vencimientos?dias=7", e.token()), 200));
        assertThat(v).anyMatch(x -> x.path("contratoId").asText().equals(local)
                && x.path("vencimiento").asText().equals(mes(0) + "-01") && x.path("vencida").asBoolean());
        assertThat(v).anyMatch(x -> x.path("contratoId").asText().equals(b)
                && x.path("vencimiento").asText().equals(en3.toString()) && !x.path("vencida").asBoolean());
        assertThat(v).extracting(x -> x.path("vencimiento").asText()).isSorted();
        assertThat(v).noneMatch(x -> LocalDate.parse(x.path("vencimiento").asText()).isAfter(hoy().plusDays(7)));

        // Costo neto del local
        JsonNode neto = exigir(get_(ALQUILERES + "/" + local + "/neto?desde=" + mes(-1) + "&hasta=" + mes(-1),
                e.token()), 200);
        assertThat(d(neto.path("local"))).isEqualByComparingTo("2500");
        assertThat(d(neto.path("cobrado"))).isEqualByComparingTo("1050");
        assertThat(d(neto.path("neto"))).isEqualByComparingTo("1450");
        assertThat(neto.path("subarriendos")).hasSize(2);
        assertThat(get_(ALQUILERES + "/" + a + "/neto?desde=" + mes(-1) + "&hasta=" + mes(-1), e.token()).estado())
                .isEqualTo(400);

        // Inquilinos que deben
        JsonNode deben = exigir(get_(ALQUILERES + "?direccion=COBRADO&estado=VIGENTE", e.token()), 200);
        assertThat(deben.path("contratos")).hasSize(3);
        JsonNode rosa = lista(deben.path("contratos")).stream()
                .filter(x -> x.path("id").asText().equals(a)).findFirst().orElseThrow();
        assertThat(rosa.path("contraparte").asText()).isEqualTo("Rosa Huamán");
        assertThat(rosa.path("espacio").asText()).isEqualTo("Stand 2");
        assertThat(d(rosa.path("deuda"))).isGreaterThanOrEqualTo(new BigDecimal("1200"));
        assertThat(rosa.path("proximoVencimiento").asText()).isEqualTo(mes(-2) + "-05");
        BigDecimal suma = lista(deben.path("contratos")).stream().map(x -> d(x.path("deuda")))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(d(deben.path("deuda"))).isEqualByComparingTo(suma);
        assertThat(lista(exigir(get_(ALQUILERES + "?contraparte=rosa", e.token()), 200).path("contratos")))
                .hasSize(1);
    }

    // ---------- 4.5 API: permisos, módulo e idempotencia ----------

    @Test
    void permisosModuloEIdempotencia() {
        String stand = stand(mes(-1) + "-01", 600);
        String bcp = banco("BCP Tienda", 0, mes(-2) + "-01");

        Respuesta primero = postClave(ALQUILERES + "/" + stand + "/pagos", "cobro-rosa-1",
                mapa("monto", 300, "origen", "CUENTA", "cuentaId", bcp));
        Respuesta repetido = postClave(ALQUILERES + "/" + stand + "/pagos", "cobro-rosa-1",
                mapa("monto", 300, "origen", "CUENTA", "cuentaId", bcp));
        assertThat(primero.estado()).isEqualTo(201);
        assertThat(repetido.estado()).isEqualTo(200);
        assertThat(pagoId(repetido.cuerpo())).isEqualTo(pagoId(primero.cuerpo()));
        assertThat(saldo(bcp)).isEqualByComparingTo("300");
        Map<String, Object> datos = mapa("direccion", "COBRADO", "contraparte", "Luis", "espacio", "Mesa",
                "inicio", mes(0) + "-01", "diaPago", 5, "renta", 100);
        Respuesta c1 = postClave(ALQUILERES, "contrato-luis", datos);
        Respuesta c2 = postClave(ALQUILERES, "contrato-luis", datos);
        assertThat(c1.estado()).isEqualTo(201);
        assertThat(c2.estado()).isEqualTo(200);
        assertThat(c2.texto("id")).isEqualTo(c1.texto("id"));

        String lector = usuario("Lector", Set.of("FINANZAS:VER"));
        assertThat(get_(ALQUILERES, lector).estado()).isEqualTo(200);
        assertThat(get_(ALQUILERES + "/vencimientos", lector).estado()).isEqualTo(200);
        assertThat(post_(ALQUILERES, lector, datos).estado()).isEqualTo(403);
        assertThat(post_(ALQUILERES + "/" + stand + "/pagos", lector, mapa("monto", 10, "origen", "EXTERNO"))
                .estado()).isEqualTo(403);
        String operador = usuario("Operador", Set.of("FINANZAS:VER", "FINANZAS:OPERAR"));
        JsonNode cobro = exigir(post_(ALQUILERES + "/" + stand + "/pagos", operador,
                mapa("monto", 10, "origen", "EXTERNO")), 201);
        assertThat(post_(ALQUILERES + "/pagos/" + pagoId(cobro) + "/anulacion", operador, mapa("motivo", "x"))
                .estado()).isEqualTo(403);
        assertThat(post_(ALQUILERES + "/" + stand + "/condonaciones", operador, mapa("cuotaId",
                cuota(stand, mes(-1)).path("id").asText(), "nota", "x")).estado()).isEqualTo(403);

        modulo("FINANZAS", false);
        assertThat(get_(ALQUILERES, e.token()).estado()).isEqualTo(403);
    }
}
