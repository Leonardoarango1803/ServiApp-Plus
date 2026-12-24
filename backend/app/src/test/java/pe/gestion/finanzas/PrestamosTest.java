package pe.gestion.finanzas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.finanzas.servicio.CalculoPrestamos;

/** Cambio cuentas-y-prestamos, tareas 2.2 y 5.1 a 5.12: préstamos recibidos y otorgados. */
class PrestamosTest extends PruebaFinanzas {

    private static String hoy() {
        return Fechas.hoy().toString();
    }

    private static String dias(int n) {
        return Fechas.hoy().plusDays(n).toString();
    }

    /** Préstamo de Lucy: 5000.00 a 100.00 por mes, recibido por fuera del sistema. */
    private JsonNode lucy(String desembolso) {
        return prestamoOk("direccion", "RECIBIDO", "contraparte", "Lucy Quispe", "telefono", "987654321",
                "fechaDesembolso", desembolso, "capital", 5000, "modalidad", "INTERES_MENSUAL", "interesTipo", "MONTO",
                "interes", 100, "destino", "EXTERNO", "medio", "Efectivo al dueño");
    }

    private static JsonNode cuotaN(JsonNode prestamo, int numero) {
        for (JsonNode c : prestamo.path("cuotas")) {
            if (c.path("numero").asInt() == numero) return c;
        }
        throw new AssertionError("Cuota " + numero + " no encontrada en " + prestamo);
    }

    private List<JsonNode> movimientosCaja(String sesion, String categoria) {
        List<JsonNode> r = new ArrayList<>();
        for (JsonNode m : sesion(e.token(), sesion).path("movimientos")) {
            if (m.path("categoria").asText().equals(categoria)) r.add(m);
        }
        return r;
    }

    private static JsonNode pagoDe(JsonNode resultado) {
        return resultado.path("pago");
    }

    // ---------- 5.1 a 5.3 Interés mensual: Lucy ----------

    @Test
    void lucyInteresMensualPagosYCancelacion() {
        JsonNode p = lucy("2025-12-01");
        String id = p.path("id").asText();
        assertThat(p.path("numero").asText()).isEqualTo("PR-0001");
        assertThat(p.path("estado").asText()).isEqualTo("VIGENTE");
        assertThat(d(p.path("capitalPendiente"))).isEqualByComparingTo("5000");
        // Períodos vencidos de 100.00 sin descontar del capital
        assertThat(cuotaN(p, 1).path("vencimiento").asText()).isEqualTo("2026-01-01");
        assertThat(cuotaN(p, 2).path("vencimiento").asText()).isEqualTo("2026-02-01");
        assertThat(d(cuotaN(p, 1).path("interes"))).isEqualByComparingTo("100");
        assertThat(cuotaN(p, 1).path("estado").asText()).isEqualTo("VENCIDA");
        List<JsonNode> cuotas = lista(p.path("cuotas"));
        assertThat(LocalDate.parse(cuotas.get(cuotas.size() - 1).path("vencimiento").asText()))
                .isAfter(Fechas.hoy());
        assertThat(d(p.path("interesPendiente"))).isEqualByComparingTo(String.valueOf(100 * cuotas.size()));

        // Validaciones de registro
        assertThat(registrarPrestamo("direccion", "RECIBIDO", "contraparte", "X", "capital", 0,
                "modalidad", "INTERES_MENSUAL", "interesTipo", "MONTO", "interes", 10, "destino", "EXTERNO").estado())
                .isEqualTo(400);
        assertThat(registrarPrestamo("direccion", "RECIBIDO", "contraparte", "X", "capital", 10,
                "modalidad", "OTRA", "destino", "EXTERNO").estado()).isEqualTo(400);

        // Interés de meses futuros: al 2026-01-02 solo hay 100.00 vencidos y 100.00 en curso
        Respuesta futuro = pagar(id, "fecha", "2026-01-02", "interes", 300, "origen", "EXTERNO");
        assertThat(futuro.codigo()).isEqualTo("PAGO_EXCEDE_DEUDA");
        assertThat(futuro.decimal("pendiente")).isEqualByComparingTo("200");
        // Cancelación sin elegir y con interés vencido
        assertThat(pagar(id, "fecha", "2026-01-16", "capital", 5000, "origen", "EXTERNO").estado()).isEqualTo(400);
        Respuesta vencido = pagar(id, "fecha", "2026-01-16", "capital", 5000, "eleccion", "PROPORCIONAL",
                "origen", "EXTERNO");
        assertThat(vencido.codigo()).isEqualTo("INTERES_PENDIENTE");
        assertThat(vencido.decimal("monto")).isEqualByComparingTo("100");

        // Lucy cobra su interés el 2026-01-02
        JsonNode r = pagarOk(id, "fecha", "2026-01-02", "interes", 100, "origen", "EXTERNO");
        assertThat(cuotaN(r.path("prestamo"), 1).path("estado").asText()).isEqualTo("PAGADA");
        assertThat(d(r.path("prestamo").path("capitalPendiente"))).isEqualByComparingTo("5000");

        // Lucy recibe su capital a mitad del mes con interés proporcional
        JsonNode cancelacion = pagarOk(id, "fecha", "2026-01-16", "capital", 5000, "eleccion", "PROPORCIONAL",
                "origen", "EXTERNO");
        assertThat(d(pagoDe(cancelacion).path("interes"))).isEqualByComparingTo("48.39");
        assertThat(d(pagoDe(cancelacion).path("monto"))).isEqualByComparingTo("5048.39");
        JsonNode cancelado = cancelacion.path("prestamo");
        assertThat(cancelado.path("estado").asText()).isEqualTo("CANCELADO");
        assertThat(cancelado.path("cuotas")).hasSize(2);
        assertThat(d(cancelado.path("totalPendiente"))).isEqualByComparingTo("0");

        // Anular la cancelación devuelve el préstamo a VIGENTE; el dueño decide pagar el mes completo
        JsonNode anulado = exigir(post_(PRESTAMOS + "/pagos/" + pagoDe(cancelacion).path("id").asText()
                + "/anulacion", e.token(), Map.of("motivo", "Se eligió mal")), 200);
        assertThat(anulado.path("estado").asText()).isEqualTo("ANULADO");
        JsonNode vigente = prestamo(id);
        assertThat(vigente.path("estado").asText()).isEqualTo("VIGENTE");
        assertThat(d(vigente.path("capitalPendiente"))).isEqualByComparingTo("5000");
        JsonNode completo = pagarOk(id, "fecha", "2026-01-16", "capital", 5000, "eleccion", "COMPLETO",
                "origen", "EXTERNO");
        assertThat(d(pagoDe(completo).path("interes"))).isEqualByComparingTo("100");
        assertThat(completo.path("prestamo").path("estado").asText()).isEqualTo("CANCELADO");
    }

    @Test
    void porcentajeCondonacionYCambioDeInteres() {
        // Porcentaje sobre lo que se debe
        JsonNode pct = prestamoOk("direccion", "RECIBIDO", "contraparte", "Don Julio", "fechaDesembolso",
                "2025-10-01", "capital", 5000, "modalidad", "INTERES_MENSUAL", "interesTipo", "PORCENTAJE",
                "interes", 5, "destino", "EXTERNO");
        JsonNode devolucion = pagarOk(pct.path("id").asText(), "fecha", "2025-10-10", "capital", 2000,
                "origen", "EXTERNO").path("prestamo");
        assertThat(d(cuotaN(devolucion, 1).path("interes"))).isEqualByComparingTo("250");
        assertThat(d(cuotaN(devolucion, 2).path("interes"))).isEqualByComparingTo("150");
        assertThat(d(devolucion.path("capitalPendiente"))).isEqualByComparingTo("3000");
        assertThat(devolucion.path("estado").asText()).isEqualTo("VIGENTE");

        // Lucy perdona un mes
        JsonNode p = lucy("2025-12-01");
        String id = p.path("id").asText();
        String segunda = cuotaN(p, 2).path("id").asText();
        assertThat(post_(PRESTAMOS + "/" + id + "/condonaciones", e.token(), Map.of("cuotaId", segunda,
                "monto", 100)).estado()).isEqualTo(400);
        assertThat(post_(PRESTAMOS + "/" + id + "/condonaciones", e.token(), Map.of("cuotaId", segunda,
                "monto", 150, "nota", "Demasiado")).estado()).isEqualTo(400);
        JsonNode condonado = exigir(post_(PRESTAMOS + "/" + id + "/condonaciones", e.token(), Map.of(
                "cuotaId", segunda, "monto", 100, "nota", "Acuerdo con Lucy")), 200);
        assertThat(d(cuotaN(condonado, 2).path("pendiente"))).isEqualByComparingTo("0");
        assertThat(d(cuotaN(condonado, 2).path("condonado"))).isEqualByComparingTo("100");
        assertThat(condonado.path("historial").findValuesAsText("tipo")).contains("CONDONACION");
        assertThat(condonado.path("historial").get(0).path("usuarioId").asText()).isNotBlank();

        // Lucy baja el interés: el período en curso mantiene 100.00 y desde el siguiente es 80.00
        List<CalculoPrestamos.Periodo> periodos = CalculoPrestamos.periodosHasta(LocalDate.parse("2025-12-01"),
                Fechas.hoy());
        CalculoPrestamos.Periodo enCurso = periodos.get(periodos.size() - 1);
        JsonNode cambiado = exigir(put_(PRESTAMOS + "/" + id + "/interes", e.token(), Map.of("tipo", "MONTO",
                "valor", 80, "nota", "Acuerdo")), 200);
        assertThat(d(cuotaN(cambiado, periodos.size()).path("interes"))).isEqualByComparingTo("100");
        JsonNode ultimo = cambiado.path("interesPactado").get(cambiado.path("interesPactado").size() - 1);
        assertThat(ultimo.path("desde").asText()).isEqualTo(enCurso.fin().toString());
        assertThat(d(ultimo.path("valor"))).isEqualByComparingTo("80");
        assertThat(cambiado.path("historial").findValuesAsText("tipo")).contains("CAMBIO_INTERES");
    }

    // ---------- 5.4, 5.7, 5.8 y 5.9 Monto fijo con pagos, caja y anulaciones ----------

    @Test
    void montoFijoPagosDesdeLaCajaYAnulaciones() {
        String caja = caja("CAJA-1");
        String sesion = abrirOk(e.token(), caja, 1000);
        assertThat(registrarPrestamo("direccion", "RECIBIDO", "contraparte", "Don Pepe", "capital", 1000,
                "modalidad", "MONTO_FIJO", "totalDevolver", 900, "numeroCuotas", 10, "frecuencia", "SEMANAL",
                "primerVencimiento", dias(3), "destino", "EXTERNO").estado()).isEqualTo(400);
        JsonNode p = prestamoOk("direccion", "RECIBIDO", "contraparte", "Don Pepe", "capital", 1000,
                "modalidad", "MONTO_FIJO", "totalDevolver", 1200, "numeroCuotas", 10, "frecuencia", "SEMANAL",
                "primerVencimiento", dias(3), "destino", "CAJA", "cajaId", caja);
        String id = p.path("id").asText();
        assertThat(p.path("cuotas")).hasSize(10);
        assertThat(d(cuotaN(p, 1).path("total"))).isEqualByComparingTo("120");
        assertThat(d(cuotaN(p, 1).path("interes"))).isEqualByComparingTo("20");
        assertThat(cuotaN(p, 10).path("vencimiento").asText()).isEqualTo(Fechas.hoy().plusDays(3).plusWeeks(9)
                .toString());
        JsonNode desembolso = movimientosCaja(sesion, "PRESTAMO_RECIBIDO").get(0);
        assertThat(desembolso.path("naturaleza").asText()).isEqualTo("FINANCIAMIENTO");
        assertThat(desembolso.path("referenciaId").asText()).isEqualTo(id);
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("2000");

        // Pago parcial por fuera de la caja
        JsonNode parcial = pagarOk(id, "monto", 60, "origen", "EXTERNO", "medio", "Transferencia del dueño",
                "referencia", "OP-55123");
        JsonNode c1 = cuotaN(parcial.path("prestamo"), 1);
        assertThat(d(c1.path("pagadoInteres"))).isEqualByComparingTo("20");
        assertThat(d(c1.path("pagadoCapital"))).isEqualByComparingTo("40");
        assertThat(c1.path("estado").asText()).isEqualTo("PARCIAL");
        assertThat(d(c1.path("pendiente"))).isEqualByComparingTo("60");
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("2000");

        // Adelanto desde la caja: cuotas 1 y 2 pagadas, la 3 con 20.00 de interés y 40.00 de capital
        JsonNode adelanto = pagarOk(id, "monto", 240, "origen", "CAJA", "cajaId", caja);
        JsonNode pr = adelanto.path("prestamo");
        assertThat(cuotaN(pr, 1).path("estado").asText()).isEqualTo("PAGADA");
        assertThat(cuotaN(pr, 2).path("estado").asText()).isEqualTo("PAGADA");
        assertThat(cuotaN(pr, 3).path("estado").asText()).isEqualTo("PARCIAL");
        assertThat(d(cuotaN(pr, 3).path("pagadoInteres"))).isEqualByComparingTo("20");
        assertThat(d(cuotaN(pr, 3).path("pagadoCapital"))).isEqualByComparingTo("40");
        assertThat(d(pagoDe(adelanto).path("interes"))).isEqualByComparingTo("40");
        assertThat(d(pagoDe(adelanto).path("capital"))).isEqualByComparingTo("200");
        JsonNode interes = movimientosCaja(sesion, "INTERES_PRESTAMO").get(0);
        assertThat(d(interes.path("monto"))).isEqualByComparingTo("40");
        assertThat(interes.path("naturaleza").asText()).isEqualTo("GASTO_FINANCIERO");
        assertThat(interes.path("referenciaId").asText()).isEqualTo(pagoDe(adelanto).path("id").asText());
        assertThat(d(movimientosCaja(sesion, "PAGO_PRESTAMO").get(0).path("monto"))).isEqualByComparingTo("200");
        JsonNode resumen = sesion(e.token(), sesion).path("resumen");
        assertThat(d(resumen.path("gastoNegocio"))).isEqualByComparingTo("40");
        assertThat(d(resumen.path("egresosPorNaturaleza").path("FINANCIAMIENTO"))).isEqualByComparingTo("200");

        // Pago registrado por error: las cuotas vuelven y la caja registra las reversiones
        String anular = PRESTAMOS + "/pagos/" + pagoDe(adelanto).path("id").asText() + "/anulacion";
        assertThat(post_(anular, e.token(), Map.of()).estado()).isEqualTo(400);
        exigir(post_(anular, e.token(), Map.of("motivo", "Error de monto")), 200);
        JsonNode devuelto = prestamo(id);
        assertThat(d(cuotaN(devuelto, 1).path("pendiente"))).isEqualByComparingTo("60");
        assertThat(cuotaN(devuelto, 2).path("estado").asText()).isEqualTo("PENDIENTE");
        assertThat(cuotaN(devuelto, 3).path("estado").asText()).isEqualTo("PENDIENTE");
        assertThat(movimientosCaja(sesion, "INTERES_PRESTAMO")).hasSize(2);
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("2000");
        assertThat(d(sesion(e.token(), sesion).path("resumen").path("gastoNegocio"))).isEqualByComparingTo("0");
        assertThat(post_(anular, e.token(), Map.of("motivo", "Otra vez")).estado()).isEqualTo(409);

        // Idempotencia del pago
        Map<String, Object> pago = Map.of("monto", 900, "origen", "EXTERNO", "medio", "Dueño");
        Respuesta primero = ejecutar(post(PRESTAMOS + "/" + id + "/pagos").header("Idempotency-Key", "pago-1"),
                e.token(), pago);
        assertThat(primero.estado()).as(primero.cuerpo().toString()).isEqualTo(201);
        Respuesta repetido = ejecutar(post(PRESTAMOS + "/" + id + "/pagos").header("Idempotency-Key", "pago-1"),
                e.token(), pago);
        assertThat(repetido.estado()).isEqualTo(200);
        assertThat(repetido.cuerpo().path("repetido").asBoolean()).isTrue();
        assertThat(d(prestamo(id).path("totalPendiente"))).isEqualByComparingTo("240");

        // Pago mayor que la deuda y último pago
        Respuesta exceso = pagar(id, "monto", 250, "origen", "EXTERNO", "medio", "Dueño");
        assertThat(exceso.codigo()).isEqualTo("PAGO_EXCEDE_DEUDA");
        assertThat(exceso.decimal("pendiente")).isEqualByComparingTo("240");
        JsonNode ultimo = pagarOk(id, "monto", 240, "origen", "EXTERNO", "medio", "Dueño");
        assertThat(ultimo.path("prestamo").path("estado").asText()).isEqualTo("CANCELADO");

        // Préstamo con pagos no se anula
        Respuesta conPagos = post_(PRESTAMOS + "/" + id + "/anulacion", e.token(), Map.of("motivo", "x"));
        assertThat(conPagos.codigo()).isEqualTo("PRESTAMO_CON_PAGOS");

        // Préstamo registrado dos veces: la misma clave no repite el desembolso y la anulación lo revierte
        Map<String, Object> datos = mapa("direccion", "RECIBIDO", "contraparte", "Tía Rosa", "capital", 500,
                "modalidad", "INTERES_MENSUAL", "interesTipo", "MONTO", "interes", 10, "destino", "CAJA",
                "cajaId", caja);
        Respuesta r1 = ejecutar(post(PRESTAMOS).header("Idempotency-Key", "rosa-1"), e.token(), datos);
        assertThat(r1.estado()).as(r1.cuerpo().toString()).isEqualTo(201);
        Respuesta r2 = ejecutar(post(PRESTAMOS).header("Idempotency-Key", "rosa-1"), e.token(), datos);
        assertThat(r2.estado()).isEqualTo(200);
        assertThat(r2.id()).isEqualTo(r1.id());
        assertThat(movimientosCaja(sesion, "PRESTAMO_RECIBIDO")).hasSize(2);
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("2500");
        JsonNode anuladoP = exigir(post_(PRESTAMOS + "/" + r1.id() + "/anulacion", e.token(),
                Map.of("motivo", "Registrado dos veces")), 200);
        assertThat(anuladoP.path("estado").asText()).isEqualTo("ANULADO");
        assertThat(movimientosCaja(sesion, "PRESTAMO_RECIBIDO")).hasSize(3);
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("2000");
    }

    // ---------- 5.5, 5.8 y 5.10 Cronograma desde la cuenta y reprogramación ----------

    @Test
    void cronogramaDelBancoPagadoDesdeLaCuentaYReprogramado() {
        String bcp = banco("BCP Tienda", 0, null);
        List<Map<String, Object>> cuotas = List.of(cuota("2027-01-10", 980, 90, 5), cuota("2027-02-10", 1000, 60, 5),
                cuota("2027-03-10", 1020, 30.60, 5));
        List<Map<String, Object>> malas = List.of(cuota("2027-01-10", 980, 90, 5), cuota("2027-02-10", 1000, 60, 5),
                cuota("2027-03-10", 1010, 30.60, 5));
        Respuesta noCuadra = registrarPrestamo("direccion", "RECIBIDO", "contraparte", "Caja Arequipa",
                "capital", 3000, "modalidad", "CRONOGRAMA", "cuotas", malas, "destino", "CUENTA", "cuentaId", bcp);
        assertThat(noCuadra.codigo()).isEqualTo("CRONOGRAMA_NO_CUADRA");
        assertThat(noCuadra.decimal("diferencia").abs()).isEqualByComparingTo("10");

        JsonNode p = prestamoOk("direccion", "RECIBIDO", "contraparte", "Caja Arequipa", "capital", 3000,
                "modalidad", "CRONOGRAMA", "cuotas", cuotas, "destino", "CUENTA", "cuentaId", bcp);
        String id = p.path("id").asText();
        assertThat(d(cuotaN(p, 1).path("total"))).isEqualByComparingTo("1075");
        assertThat(d(cuotaN(p, 2).path("total"))).isEqualByComparingTo("1065");
        assertThat(d(cuotaN(p, 3).path("total"))).isEqualByComparingTo("1055.60");
        assertThat(saldo(bcp)).isEqualByComparingTo("3000");
        JsonNode ingreso = movimientosHoy(bcp).get(0);
        assertThat(ingreso.path("naturaleza").asText()).isEqualTo("FINANCIAMIENTO");
        assertThat(ingreso.path("referenciaId").asText()).isEqualTo(id);
        assertThat(ingreso.path("proveedor").asText()).isEqualTo("Caja Arequipa");

        // Cuota 1 pagada desde la cuenta: cargos e interés como gasto financiero y capital como financiamiento
        JsonNode pago = pagarOk(id, "monto", 1075, "origen", "CUENTA", "cuentaId", bcp, "referencia", "OP-1");
        assertThat(saldo(bcp)).isEqualByComparingTo("1925");
        String pagoId = pagoDe(pago).path("id").asText();
        JsonNode movs = movimientos(bcp, hoy(), hoy());
        assertThat(d(movs.path("egresosPorNaturaleza").path("GASTO_FINANCIERO"))).isEqualByComparingTo("95");
        assertThat(d(movs.path("egresosPorNaturaleza").path("FINANCIAMIENTO"))).isEqualByComparingTo("980");
        long conPago = lista(movs.path("movimientos")).stream()
                .filter(m -> m.path("referenciaId").asText().equals(pagoId)).count();
        assertThat(conPago).isEqualTo(2);

        // Reprogramación de las cuotas 2 y 3 (capital 2020.00) en 4 cuotas
        List<Map<String, Object>> nuevas = List.of(cuota("2027-02-10", 505, 40, 5), cuota("2027-03-10", 505, 30, 5),
                cuota("2027-04-10", 505, 20, 5), cuota("2027-05-10", 505, 10, 5));
        Respuesta noSuma = post_(PRESTAMOS + "/" + id + "/reprogramacion", e.token(), Map.of("cuotas",
                List.of(cuota("2027-02-10", 2000, 40, 5)), "nota", "x"));
        assertThat(noSuma.codigo()).isEqualTo("CRONOGRAMA_NO_CUADRA");
        JsonNode reprogramado = exigir(post_(PRESTAMOS + "/" + id + "/reprogramacion", e.token(),
                Map.of("cuotas", nuevas, "nota", "Reprogramación por campaña")), 200);
        assertThat(reprogramado.path("cuotas")).hasSize(5);
        assertThat(cuotaN(reprogramado, 1).path("estado").asText()).isEqualTo("PAGADA");
        assertThat(reprogramado.path("cuotasReemplazadas")).hasSize(2);
        assertThat(d(reprogramado.path("capitalPendiente"))).isEqualByComparingTo("2020");
        assertThat(reprogramado.path("historial").findValuesAsText("tipo")).contains("REPROGRAMACION");

        // La anulación del pago desde la cuenta devuelve el dinero
        exigir(post_(PRESTAMOS + "/pagos/" + pagoId + "/anulacion", e.token(), Map.of("motivo", "Error")), 200);
        assertThat(saldo(bcp)).isEqualByComparingTo("3000");
    }

    // ---------- 5.6 y 5.8 Cuota fija: simulación, cuenta y fondo ----------

    @Test
    void cuotaFijaSimuladaYPagadaDesdeLaCuentaYElFondo() {
        JsonNode sim = exigir(post_(PRESTAMOS + "/simulacion", e.token(), mapa("capital", 10000,
                "modalidad", "CUOTA_FIJA", "tasaTipo", "TEM", "tasa", 2, "numeroCuotas", 12,
                "primerVencimiento", dias(20))), 200);
        assertThat(d(sim.path("cuota"))).isEqualByComparingTo("945.60");
        assertThat(d(sim.path("cuotas").get(0).path("interes"))).isEqualByComparingTo("200");
        assertThat(d(sim.path("cuotas").get(0).path("capital"))).isEqualByComparingTo("745.60");
        assertThat(d(sim.path("cuotas").get(11).path("saldo"))).isEqualByComparingTo("0");
        JsonNode anual = exigir(post_(PRESTAMOS + "/simulacion", e.token(), mapa("capital", 10000,
                "modalidad", "CUOTA_FIJA", "tasaTipo", "TEA", "tasa", 30, "numeroCuotas", 12,
                "primerVencimiento", dias(20))), 200);
        // La TEM se muestra en porcentaje
        assertThat(d(anual.path("tem")).setScale(4, java.math.RoundingMode.HALF_UP)).isEqualByComparingTo("2.2104");
        // Simular no registra
        assertThat(exigir(get_(PRESTAMOS, e.token()), 200).path("prestamos")).isEmpty();

        String bcp = banco("BCP Tienda", 0, null);
        JsonNode p = prestamoOk("direccion", "RECIBIDO", "contraparte", "BCP", "capital", 10000,
                "modalidad", "CUOTA_FIJA", "tasaTipo", "TEM", "tasa", 2, "numeroCuotas", 12,
                "primerVencimiento", dias(20), "destino", "CUENTA", "cuentaId", bcp);
        String id = p.path("id").asText();
        JsonNode pago = pagarOk(id, "monto", 945.60, "origen", "CUENTA", "cuentaId", bcp);
        String pagoId = pagoDe(pago).path("id").asText();
        assertThat(saldo(bcp)).isEqualByComparingTo("9054.40");
        List<JsonNode> movs = lista(movimientosHoy(bcp)).stream()
                .filter(m -> m.path("referenciaId").asText().equals(pagoId)).toList();
        assertThat(movs).hasSize(2);
        assertThat(movs).anySatisfy(m -> {
            assertThat(m.path("naturaleza").asText()).isEqualTo("GASTO_FINANCIERO");
            assertThat(d(m.path("monto"))).isEqualByComparingTo("200");
        });
        assertThat(movs).anySatisfy(m -> {
            assertThat(m.path("naturaleza").asText()).isEqualTo("FINANCIAMIENTO");
            assertThat(d(m.path("monto"))).isEqualByComparingTo("745.60");
        });

        // Cuenta sin saldo para la cuota
        String vacia = banco("Interbank", 100, null);
        assertThat(pagar(id, "monto", 945.60, "origen", "CUENTA", "cuentaId", vacia).codigo())
                .isEqualTo("SALDO_CUENTA_INSUFICIENTE");
        // Fondo sin saldo para la cuota
        exigir(entradaFondo(null, 700), 201);
        assertThat(pagar(id, "monto", 945.60, "origen", "FONDO").codigo()).isEqualTo("SALDO_INSUFICIENTE");
    }

    // ---------- 5.1 y 5.8 Otorgados, cobros, fondo y externo ----------

    @Test
    void otorgadoDesdeLaCajaYCobroSinSerVenta() {
        String caja = caja("CAJA-1");
        String sesion = abrirOk(e.token(), caja, 300);
        Respuesta sinEfectivo = registrarPrestamo("direccion", "OTORGADO", "contraparte", "Pedro", "capital", 500,
                "modalidad", "INTERES_MENSUAL", "interesTipo", "MONTO", "interes", 50, "destino", "CAJA",
                "cajaId", caja);
        assertThat(sinEfectivo.codigo()).isEqualTo("EFECTIVO_INSUFICIENTE");
        assertThat(get_(PRESTAMOS, e.token()).cuerpo().path("prestamos")).isEmpty();

        JsonNode p = prestamoOk("direccion", "OTORGADO", "contraparte", "Pedro", "capital", 250,
                "modalidad", "INTERES_MENSUAL", "interesTipo", "MONTO", "interes", 50, "destino", "CAJA",
                "cajaId", caja);
        assertThat(movimientosCaja(sesion, "PRESTAMO_OTORGADO")).hasSize(1);
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("50");

        pagarOk(p.path("id").asText(), "interes", 50, "capital", 200, "origen", "CAJA", "cajaId", caja);
        JsonNode interes = movimientosCaja(sesion, "INTERES_COBRADO").get(0);
        assertThat(interes.path("naturaleza").asText()).isEqualTo("INGRESO_FINANCIERO");
        assertThat(d(interes.path("monto"))).isEqualByComparingTo("50");
        JsonNode cobro = movimientosCaja(sesion, "COBRO_PRESTAMO").get(0);
        assertThat(cobro.path("naturaleza").asText()).isEqualTo("FINANCIAMIENTO");
        assertThat(d(cobro.path("monto"))).isEqualByComparingTo("200");
        JsonNode s = sesion(e.token(), sesion);
        assertThat(d(s.path("esperado"))).isEqualByComparingTo("300");
        assertThat(d(s.path("resumen").path("ingresosPorNaturaleza").path("INGRESO_FINANCIERO")))
                .isEqualByComparingTo("50");
        assertThat(s.path("resumen").path("porMedioPago").path("EFECTIVO").isMissingNode()
                || d(s.path("resumen").path("porMedioPago").path("EFECTIVO")).signum() == 0).isTrue();

        // Dinero que no pasa por la tienda
        JsonNode externo = prestamoOk("direccion", "RECIBIDO", "contraparte", "Hermano", "capital", 2000,
                "modalidad", "INTERES_MENSUAL", "interesTipo", "MONTO", "interes", 0, "destino", "EXTERNO",
                "medio", "Cuenta personal del dueño");
        assertThat(externo.path("estado").asText()).isEqualTo("VIGENTE");
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("300");
    }

    @Test
    void cobroEnModoReporteDiario() {
        modoVentas("REPORTE_DIARIO");
        String caja = caja("CAJA-1");
        String sesion = abrirOk(e.token(), caja, 0);
        JsonNode p = prestamoOk("direccion", "OTORGADO", "contraparte", "Pedro", "capital", 1000,
                "modalidad", "INTERES_MENSUAL", "interesTipo", "MONTO", "interes", 50, "destino", "EXTERNO");
        pagarOk(p.path("id").asText(), "interes", 50, "capital", 200, "origen", "CAJA", "cajaId", caja);
        JsonNode cierre = exigir(cerrar(e.token(), sesion, Map.of("contado", 1250)), 200);
        assertThat(d(cierre.path("ventasEfectivoCalculadas"))).isEqualByComparingTo("1000");
    }

    @Test
    void prestamoGuardadoEnElFondoEInteresDesdeElApartado() {
        String mercaderia = apartado("Mercadería", null, null);
        JsonNode p = prestamoOk("direccion", "RECIBIDO", "contraparte", "Lucy Quispe", "capital", 3000,
                "modalidad", "INTERES_MENSUAL", "interesTipo", "MONTO", "interes", 100, "destino", "FONDO",
                "apartadoId", mercaderia);
        assertThat(d(apartadoDe(fondo(), mercaderia).path("saldo"))).isEqualByComparingTo("3000");
        String url = "/api/v1/fondo-guardado/movimientos?desde=" + hoy() + "&hasta=" + hoy();
        JsonNode entrada = exigir(get_(url, e.token()), 200).path("movimientos").get(0);
        assertThat(entrada.path("naturaleza").asText()).isEqualTo("FINANCIAMIENTO");
        assertThat(entrada.path("referenciaId").asText()).isEqualTo(p.path("id").asText());

        JsonNode pago = pagarOk(p.path("id").asText(), "interes", 100, "origen", "FONDO", "apartadoId", mercaderia);
        assertThat(d(apartadoDe(fondo(), mercaderia).path("saldo"))).isEqualByComparingTo("2900");
        JsonNode consulta = exigir(get_(url, e.token()), 200);
        assertThat(d(consulta.path("salidasPorNaturaleza").path("GASTO_FINANCIERO"))).isEqualByComparingTo("100");
        assertThat(lista(consulta.path("movimientos")).stream()
                .anyMatch(m -> m.path("referenciaId").asText().equals(pagoDe(pago).path("id").asText()))).isTrue();

        // Sin el módulo CAJA no se usa el fondo
        modulo("CAJA", false);
        assertThat(registrarPrestamo("direccion", "RECIBIDO", "contraparte", "X", "capital", 100,
                "modalidad", "INTERES_MENSUAL", "interesTipo", "MONTO", "interes", 1, "destino", "FONDO").codigo())
                .isEqualTo("CAJA_NO_DISPONIBLE");
    }

    // ---------- 5.11 Compras ----------

    @Test
    void prestamoVinculadoACompras() {
        JsonNode p = lucy(hoy());
        String id = p.path("id").asText();
        String rosita = proveedor("Confecciones Rosita");
        String c1 = comprarOk(mapa("proveedorId", rosita, "lineas", List.of(lineaCompra("Jean", 10, 184)),
                "pagos", List.of(pagoCompra("EXTERNO", 1840, "medio", "Préstamo de Lucy")))).path("id").asText();
        String c2 = comprarOk(mapa("proveedorId", rosita, "lineas", List.of(lineaCompra("Polo", 100, 25)),
                "pagos", List.of(pagoCompra("EXTERNO", 2500, "medio", "Préstamo de Lucy")))).path("id").asText();
        String c3 = comprarOk(mapa("proveedorId", rosita, "lineas", List.of(lineaCompra("Casaca", 10, 70)),
                "pagos", List.of(pagoCompra("EXTERNO", 700, "medio", "Dueño")))).path("id").asText();

        exigir(post_(PRESTAMOS + "/" + id + "/compras", e.token(), Map.of("compraId", c1, "monto", 1840)), 200);
        JsonNode vinculado = exigir(post_(PRESTAMOS + "/" + id + "/compras", e.token(),
                Map.of("compraId", c2, "monto", 2500)), 200);
        assertThat(vinculado.path("compras")).hasSize(2);
        assertThat(d(vinculado.path("sinAsignar"))).isEqualByComparingTo("660");
        JsonNode compra = exigir(get_("/api/v1/compras/" + c1, e.token()), 200);
        assertThat(compra.path("prestamos").get(0).path("numero").asText()).isEqualTo("PR-0001");

        Respuesta excede = post_(PRESTAMOS + "/" + id + "/compras", e.token(), Map.of("compraId", c3, "monto", 700));
        assertThat(excede.codigo()).isEqualTo("ASIGNACION_EXCEDE_CAPITAL");
        assertThat(excede.decimal("disponible")).isEqualByComparingTo("660");

        // Una compra anulada deja de contar
        exigir(post_("/api/v1/compras/" + c1 + "/anulacion", e.token(), Map.of("motivo", "Devuelta")), 200);
        JsonNode trasAnular = prestamo(id);
        assertThat(d(trasAnular.path("asignado"))).isEqualByComparingTo("2500");
        assertThat(d(trasAnular.path("sinAsignar"))).isEqualByComparingTo("2500");
        exigir(post_(PRESTAMOS + "/" + id + "/compras", e.token(), Map.of("compraId", c3, "monto", 700)), 200);
        assertThat(delete_(PRESTAMOS + "/" + id + "/compras/" + c3, e.token()).estado()).isIn(200, 204);
        assertThat(d(prestamo(id).path("sinAsignar"))).isEqualByComparingTo("2500");

        // Un préstamo otorgado no financia compras
        JsonNode otorgado = prestamoOk("direccion", "OTORGADO", "contraparte", "Pedro", "capital", 100,
                "modalidad", "INTERES_MENSUAL", "interesTipo", "MONTO", "interes", 5, "destino", "EXTERNO");
        assertThat(post_(PRESTAMOS + "/" + otorgado.path("id").asText() + "/compras", e.token(),
                Map.of("compraId", c2, "monto", 10)).codigo()).isEqualTo("PRESTAMO_NO_RECIBIDO");
    }

    // ---------- 5.12 Consultas ----------

    @Test
    void consultasVencimientosEIntereses() {
        String bcp = banco("BCP Tienda", 5000, null);
        JsonNode lucy = lucy(Fechas.hoy().minusDays(40).toString());
        pagarOk(lucy.path("id").asText(), "interes", 100, "origen", "CUENTA", "cuentaId", bcp);
        JsonNode banco = prestamoOk("direccion", "RECIBIDO", "contraparte", "BCP", "capital", 10000,
                "modalidad", "CUOTA_FIJA", "tasaTipo", "TEM", "tasa", 2, "numeroCuotas", 12,
                "primerVencimiento", dias(5), "destino", "EXTERNO");
        pagarOk(banco.path("id").asText(), "monto", 945.60, "origen", "CUENTA", "cuentaId", bcp);
        JsonNode otorgado = prestamoOk("direccion", "OTORGADO", "contraparte", "Pedro", "capital", 1000,
                "modalidad", "INTERES_MENSUAL", "interesTipo", "MONTO", "interes", 50, "destino", "EXTERNO");
        pagarOk(otorgado.path("id").asText(), "interes", 50, "origen", "EXTERNO", "medio", "Efectivo");
        JsonNode pepe = prestamoOk("direccion", "RECIBIDO", "contraparte", "Don Pepe", "capital", 1000,
                "modalidad", "MONTO_FIJO", "totalDevolver", 1200, "numeroCuotas", 10, "frecuencia", "SEMANAL",
                "primerVencimiento", dias(2), "destino", "EXTERNO");

        JsonNode recibidos = exigir(get_(PRESTAMOS + "?direccion=RECIBIDO&estado=VIGENTE", e.token()), 200);
        assertThat(recibidos.path("prestamos")).hasSize(3);
        assertThat(recibidos.path("prestamos").findValuesAsText("contraparte")).contains("Lucy Quispe", "BCP");
        assertThat(d(recibidos.path("capitalPendiente"))).isEqualByComparingTo("15254.40");
        assertThat(recibidos.path("prestamos").get(0).path("proximoVencimiento").asText()).isNotBlank();
        assertThat(exigir(get_(PRESTAMOS + "?contraparte=lucy", e.token()), 200).path("prestamos")).hasSize(1);

        JsonNode vencen = exigir(get_(PRESTAMOS + "/vencimientos?dias=7", e.token()), 200);
        assertThat(lista(vencen).stream().anyMatch(v -> v.path("prestamoId").asText().equals(pepe.path("id").asText())
                && v.path("cuota").asInt() == 1 && v.path("vencimiento").asText().equals(dias(2)))).isTrue();
        assertThat(lista(vencen).stream().anyMatch(v -> v.path("prestamoId").asText().equals(pepe.path("id").asText())
                && v.path("cuota").asInt() == 2)).isFalse();
        // La cuota del banco ya pagada no aparece
        assertThat(lista(vencen).stream().anyMatch(v -> v.path("contraparte").asText().equals("BCP"))).isFalse();
        List<String> fechas = lista(vencen).stream().map(v -> v.path("vencimiento").asText()).toList();
        assertThat(fechas).isSorted();

        JsonNode intereses = exigir(get_(PRESTAMOS + "/intereses?desde=" + hoy() + "&hasta=" + hoy(), e.token()),
                200);
        assertThat(d(intereses.path("interesPagado"))).isEqualByComparingTo("300");
        assertThat(d(intereses.path("interesCobrado"))).isEqualByComparingTo("50");
        assertThat(intereses.path("prestamos")).hasSize(3);
    }

    /** Cambio maximo-numeros-en-solicitudes: tasa de un préstamo hasta 1000. */
    @Test
    void tasaMaxima() {
        Respuesta alta = post_(PRESTAMOS + "/simulacion", e.token(), mapa("capital", 10000,
                "modalidad", "CUOTA_FIJA", "tasaTipo", "TEA", "tasa", 2000, "numeroCuotas", 12,
                "primerVencimiento", dias(20)));
        assertThat(alta.estado()).as(alta.cuerpo().toString()).isEqualTo(400);
        assertThat(alta.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("tasa");
        JsonNode borde = exigir(post_(PRESTAMOS + "/simulacion", e.token(), mapa("capital", 10000,
                "modalidad", "CUOTA_FIJA", "tasaTipo", "TEM", "tasa", 1000, "numeroCuotas", 12,
                "primerVencimiento", dias(20))), 200);
        assertThat(borde.path("cuotas")).hasSize(12);
    }
}
