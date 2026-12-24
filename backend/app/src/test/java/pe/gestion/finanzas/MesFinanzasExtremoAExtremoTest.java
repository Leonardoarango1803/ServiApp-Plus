package pe.gestion.finanzas;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.finanzas.servicio.CalculoPrestamos;

/**
 * Tarea 7.2: un mes de la tienda con cuentas, tarjeta, depósitos y préstamos, comprobando saldos, posición de dinero,
 * intereses y el gasto del negocio de la caja.
 */
class MesFinanzasExtremoAExtremoTest extends PruebaFinanzas {

    @Test
    void unMesDeCuentasYPrestamos() {
        LocalDate hoy = Fechas.hoy();
        modoVentas("AMBOS");

        // 1. Cuentas BCP y POS; Yape al BCP y tarjeta al POS
        String bcp = banco("BCP Tienda", 1000, hoy.minusDays(10).toString());
        String pos = pos("POS Niubiz", 3.5, 2, bcp);
        asociar("YAPE", null, bcp);
        asociar("TARJETA", null, pos);

        // 2. Ventas con Yape y tarjeta, y el reporte diario de otro día corregido
        String p = producto("POLO", 1, 10000);
        String caja = caja("CAJA-1");
        String sesion = abrirOk(e.token(), caja, 500);
        assertThat(vender(e.token(), p, 120, List.of(pago("EFECTIVO", 70), pago("YAPE", 50)), caja).estado())
                .isEqualTo(201);
        assertThat(vender(e.token(), p, 200, List.of(pago("TARJETA", 200)), caja).estado()).isEqualTo(201);
        JsonNode reporte = exigir(post_("/api/v1/ventas/reportes-diarios", e.token(), Map.of("fecha",
                hoy.minusDays(3).toString(), "total", 900, "pagos", List.of(pago("EFECTIVO", 306),
                pago("YAPE", 594)))), 201);
        exigir(put_("/api/v1/ventas/reportes-diarios/" + reporte.path("id").asText(), e.token(), Map.of("total", 916,
                "pagos", List.of(pago("EFECTIVO", 306), pago("YAPE", 610)))), 200);
        assertThat(saldo(bcp)).isEqualByComparingTo("1660");

        // 3. Depósito de lo guardado
        exigir(entradaFondo(null, 2500), 201);
        exigir(post_("/api/v1/fondo-guardado/salidas", e.token(), Map.of("categoria", "DEPOSITO_BANCO",
                "monto", 2000, "responsable", "Melany", "numeroOperacion", "00123456", "motivo", "Depósito",
                "cuentaId", bcp)), 201);
        assertThat(saldo(bcp)).isEqualByComparingTo("3660");

        // 4. Préstamo de Lucy recibido en la caja hace 45 días, interés del primer mes y compra financiada
        LocalDate desembolso = hoy.minusDays(45);
        JsonNode lucy = prestamoOk("direccion", "RECIBIDO", "contraparte", "Lucy Quispe", "fechaDesembolso",
                desembolso.toString(), "capital", 5000, "modalidad", "INTERES_MENSUAL", "interesTipo", "MONTO",
                "interes", 100, "destino", "CAJA", "cajaId", caja);
        String lucyId = lucy.path("id").asText();
        assertThat(lucy.path("numero").asText()).isEqualTo("PR-0001");
        pagarOk(lucyId, "interes", 100, "origen", "CAJA", "cajaId", caja);
        String rosita = proveedor("Confecciones Rosita");
        String compra = comprarOk(mapa("proveedorId", rosita, "lineas", List.of(lineaCompra("Jean", 10, 184)),
                "pagos", List.of(pagoCompra("CAJA", 1840, "cajaId", caja)))).path("id").asText();
        JsonNode vinculado = exigir(post_(PRESTAMOS + "/" + lucyId + "/compras", e.token(),
                Map.of("compraId", compra, "monto", 1840)), 200);
        assertThat(d(vinculado.path("sinAsignar"))).isEqualByComparingTo("3160");

        // 5. Préstamo del banco con cuota fija, desembolsado y pagado desde la cuenta
        JsonNode banco = prestamoOk("direccion", "RECIBIDO", "contraparte", "BCP", "capital", 10000,
                "modalidad", "CUOTA_FIJA", "tasaTipo", "TEM", "tasa", 2, "numeroCuotas", 12,
                "primerVencimiento", hoy.plusDays(20).toString(), "destino", "CUENTA", "cuentaId", bcp);
        assertThat(banco.path("numero").asText()).isEqualTo("PR-0002");
        pagarOk(banco.path("id").asText(), "monto", 945.60, "origen", "CUENTA", "cuentaId", bcp);
        assertThat(saldo(bcp)).isEqualByComparingTo("12714.40");

        // 6. Liquidación de la tarjeta
        JsonNode grupo = liquidaciones(pos).get(0);
        assertThat(d(grupo.path("netoPropuesto"))).isEqualByComparingTo("193.00");
        exigir(post_(CUENTAS + "/liquidaciones/" + grupo.path("id").asText() + "/confirmacion", e.token(),
                Map.of("montoRecibido", 193.00, "fecha", hoy.toString())), 200);
        assertThat(saldo(bcp)).isEqualByComparingTo("12907.40");

        // 7. Devolución del capital de Lucy a mitad de mes con interés proporcional, desde el banco
        CalculoPrestamos.Periodo enCurso = CalculoPrestamos.periodo(desembolso, 1);
        BigDecimal proporcional = CalculoPrestamos.proporcional(new BigDecimal("100.00"), enCurso.inicio(),
                enCurso.fin(), hoy);
        JsonNode cancelacion = pagarOk(lucyId, "capital", 5000, "eleccion", "PROPORCIONAL", "origen", "CUENTA",
                "cuentaId", bcp);
        assertThat(d(cancelacion.path("pago").path("interes"))).isEqualByComparingTo(proporcional);
        assertThat(cancelacion.path("prestamo").path("estado").asText()).isEqualTo("CANCELADO");

        // 8. Saldos, posición, intereses y gasto del negocio de la caja
        BigDecimal saldoBcp = new BigDecimal("7907.40").subtract(proporcional);
        assertThat(saldo(bcp)).isEqualByComparingTo(saldoBcp);
        JsonNode cuentaPos = cuenta(pos);
        assertThat(d(cuentaPos.path("saldo"))).isEqualByComparingTo("0");
        assertThat(d(cuentaPos.path("porLiquidar"))).isEqualByComparingTo("0");
        JsonNode s = sesion(e.token(), sesion);
        assertThat(d(s.path("esperado"))).isEqualByComparingTo("3630");
        assertThat(d(s.path("resumen").path("gastoNegocio"))).isEqualByComparingTo("100");
        assertThat(d(s.path("resumen").path("ingresosPorNaturaleza").path("FINANCIAMIENTO")))
                .isEqualByComparingTo("5000");

        JsonNode posicion = exigir(get_(CUENTAS + "/posicion", e.token()), 200);
        assertThat(d(posicion.path("efectivoCaja"))).isEqualByComparingTo("3630");
        assertThat(d(posicion.path("fondoTotal"))).isEqualByComparingTo("500");
        assertThat(d(posicion.path("totalCuentas"))).isEqualByComparingTo(saldoBcp);
        assertThat(d(posicion.path("porLiquidar"))).isEqualByComparingTo("0");
        assertThat(d(posicion.path("total"))).isEqualByComparingTo(saldoBcp.add(new BigDecimal("4130")));

        JsonNode intereses = exigir(get_(PRESTAMOS + "/intereses?desde=" + hoy.minusDays(30) + "&hasta=" + hoy,
                e.token()), 200);
        assertThat(d(intereses.path("interesPagado"))).isEqualByComparingTo(new BigDecimal("300").add(proporcional));
        assertThat(d(intereses.path("interesCobrado"))).isEqualByComparingTo("0");

        JsonNode movsBcp = movimientos(bcp, hoy.minusDays(10), hoy);
        assertThat(d(movsBcp.path("saldoInicial"))).isEqualByComparingTo("1000");
        assertThat(d(movsBcp.path("saldoFinal"))).isEqualByComparingTo(saldoBcp);
        assertThat(d(movsBcp.path("egresosPorNaturaleza").path("GASTO_FINANCIERO")))
                .isEqualByComparingTo(new BigDecimal("200").add(proporcional));
        JsonNode movsPos = movimientos(pos, hoy, hoy);
        assertThat(d(movsPos.path("egresosPorNaturaleza").path("GASTO_FINANCIERO"))).isEqualByComparingTo("7.00");

        JsonNode recibidos = exigir(get_(PRESTAMOS + "?direccion=RECIBIDO&estado=VIGENTE", e.token()), 200);
        assertThat(recibidos.path("prestamos")).hasSize(1);
        assertThat(d(recibidos.path("capitalPendiente"))).isEqualByComparingTo("9254.40");
    }
}
