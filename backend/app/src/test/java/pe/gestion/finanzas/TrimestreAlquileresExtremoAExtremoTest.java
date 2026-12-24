package pe.gestion.finanzas;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Cambio gastos-fijos-y-alquileres, tarea 5.1: un trimestre de la tienda con el local alquilado y un stand
 * subarrendado, la luz y la vigilancia como gastos fijos, cobros por cuenta y caja, un atraso con mora y la
 * finalización del stand. Comprueba los saldos de caja, cuenta y fondo, el resumen de gastos y el neto del local.
 */
class TrimestreAlquileresExtremoAExtremoTest extends PruebaGastosAlquileres {

    @Test
    void unTrimestreConLocalStandYGastosFijos() {
        // 1. Dinero: BCP con 20 000 y el apartado "Alquiler" del fondo con 9 000
        String bcp = banco("BCP Tienda", 20000, mes(-4) + "-01");
        String alquiler = apartado("Alquiler", null, null);
        assertThat(entradaFondo(alquiler, 9000).estado()).isEqualTo(201);

        // 2. Contrato del local con garantía de 5 000 entregada desde el BCP
        String local = exigir(post_(ALQUILERES, e.token(), mapa("direccion", "PAGADO", "contraparte",
                "Inmobiliaria Sol", "espacio", "Local de la avenida", "inicio", mes(-3) + "-01", "diaPago", 1,
                "renta", 2500, "garantia", 5000)), 201).path("id").asText();
        exigir(post_(ALQUILERES + "/" + local + "/garantia", e.token(),
                mapa("origen", "CUENTA", "cuentaId", bcp, "fecha", mes(-3) + "-01")), 200);

        // 3. Gastos fijos: luz por recibo y vigilancia de monto fijo
        String luz = gastoOk("nombre", "Luz del local", "categoria", "SERVICIOS", "frecuencia", "MENSUAL", "dia", 15,
                "mesInicio", mes(-3), "forma", "RECIBO", "estimado", 200).path("id").asText();
        String vigilancia = gastoOk("nombre", "Vigilancia", "categoria", "SERVICIOS", "frecuencia", "MENSUAL",
                "dia", 10, "mesInicio", mes(-3), "forma", "FIJO", "monto", 300).path("id").asText();

        // 4. Stand subarrendado con 30 % de la luz, mora diaria y garantía de 1 200
        String stand = exigir(post_(ALQUILERES, e.token(), mapa("direccion", "COBRADO", "contraparte",
                "Rosa Huamán", "espacio", "Stand 2", "inicio", mes(-3) + "-01", "diaPago", 5, "renta", 600,
                "contratoLocalId", local, "garantia", 1200, "moraTipo", "POR_DIA", "moraMonto", 5,
                "moraGracia", 3, "servicios", List.of(mapa("gastoId", luz, "tipo", "PORCENTAJE", "valor", 30)))),
                201).path("id").asText();

        // 5. Recibos de luz: 200, 180 y 220; el stand recibe su 30 % en la cuota del mes
        exigir(recibo(obligacionId(luz, mes(-3)), "monto", 200), 200);
        exigir(recibo(obligacionId(luz, mes(-2)), "monto", 180), 200);
        exigir(recibo(obligacionId(luz, mes(-1)), "monto", 220), 200);
        assertThat(d(cuota(stand, mes(-3)).path("cargos"))).isEqualByComparingTo("60");
        assertThat(d(cuota(stand, mes(-2)).path("cargos"))).isEqualByComparingTo("54");
        assertThat(d(cuota(stand, mes(-1)).path("cargos"))).isEqualByComparingTo("66");

        // 6. Pagos de gastos: dos recibos de luz desde el BCP, la vigilancia y la renta del local desde el fondo
        pagarGastoOk(obligacionId(luz, mes(-3)), "monto", 200, "origen", "CUENTA", "cuentaId", bcp);
        pagarGastoOk(obligacionId(luz, mes(-2)), "monto", 180, "origen", "CUENTA", "cuentaId", bcp);
        for (int m = -3; m <= -1; m++) {
            pagarGastoOk(obligacionId(vigilancia, mes(m)), "monto", 300, "origen", "FONDO", "apartadoId", alquiler);
        }
        cobrarOk(local, "monto", 7500, "origen", "FONDO", "apartadoId", alquiler);
        for (int m = -3; m <= -1; m++) {
            assertThat(cuota(local, mes(m)).path("estado").asText()).isEqualTo("PAGADA");
        }

        // 7. Cobros del stand en el BCP: el primero a tiempo, el segundo con 4 días de atraso, el tercero a tiempo
        cobrarOk(stand, "fecha", mes(-3) + "-05", "monto", 660, "origen", "CUENTA", "cuentaId", bcp, "medio", "Yape");
        JsonNode atrasado = cobrarOk(stand, "fecha", mes(-2) + "-12", "monto", 674, "origen", "CUENTA",
                "cuentaId", bcp, "medio", "Yape");
        assertThat(atrasado.path("pago").path("aplicaciones").get(0).path("concepto").asText()).isEqualTo("MORA");
        assertThat(d(cuota(stand, mes(-2)).path("mora"))).isEqualByComparingTo("20");
        cobrarOk(stand, "fecha", mes(-1) + "-05", "monto", 666, "origen", "CUENTA", "cuentaId", bcp, "medio", "Yape");
        for (int m = -3; m <= -1; m++) {
            assertThat(cuota(stand, mes(m)).path("estado").asText()).isEqualTo("PAGADA");
        }

        // 8. Hoy: la garantía del stand entra en la caja y el stand se finaliza devolviendo el resto
        String caja = caja("CAJA-1");
        String sesion = abrirOk(e.token(), caja, 500);
        exigir(post_(ALQUILERES + "/" + stand + "/garantia", e.token(), mapa("origen", "CAJA", "cajaId", caja)), 200);
        // Deuda hasta el mes de fin (la cuota del mes siguiente se quita al finalizar), con la mora a hoy
        BigDecimal deuda = lista(contrato(stand).path("cuotas")).stream()
                .filter(q -> q.path("mes").asText().compareTo(mes(0)) <= 0).map(q -> d(q.path("saldo")))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(deuda).isGreaterThanOrEqualTo(new BigDecimal("600")).isLessThan(new BigDecimal("1200"));
        JsonNode fin = exigir(post_(ALQUILERES + "/" + stand + "/finalizacion", e.token(), mapa("fin",
                hoy().toString(), "origen", "CAJA", "cajaId", caja, "nota", "Rosa deja el stand")), 200);
        assertThat(fin.path("estado").asText()).isEqualTo("FINALIZADO");
        assertThat(fin.path("garantiaEstado").asText()).isEqualTo("LIQUIDADA");
        assertThat(d(fin.path("deuda"))).isEqualByComparingTo("0");

        // Saldos: caja, cuenta y fondo
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo(deuda.add(new BigDecimal("500")));
        // 20 000 − 5 000 de garantía − 380 de luz + 660 + 674 + 666 cobrados
        assertThat(saldo(bcp)).isEqualByComparingTo("16620");
        // 9 000 − 900 de vigilancia − 7 500 del local
        assertThat(d(apartadoDe(fondo(), alquiler).path("saldo"))).isEqualByComparingTo("600");
        JsonNode resumenCaja = sesion(e.token(), sesion).path("resumen");
        assertThat(d(resumenCaja.path("ingresosPorNaturaleza").path("OTRO_INGRESO"))).isEqualByComparingTo(deuda);
        assertThat(d(resumenCaja.path("gastoNegocio"))).isEqualByComparingTo("0");

        // Resumen de gastos del trimestre
        JsonNode resumen = exigir(get_(GASTOS + "/resumen?desde=" + mes(-3) + "&hasta=" + mes(-1), e.token()), 200);
        assertThat(d(resumen.path("estimado"))).isEqualByComparingTo("1500");
        assertThat(d(resumen.path("real"))).isEqualByComparingTo("1500");
        assertThat(d(resumen.path("pagado"))).isEqualByComparingTo("1280");
        assertThat(d(resumen.path("pendiente"))).isEqualByComparingTo("220");

        // Neto del local en el trimestre: 7 500 contra 1 980 del stand (renta y servicios, sin mora)
        JsonNode neto = exigir(get_(ALQUILERES + "/" + local + "/neto?desde=" + mes(-3) + "&hasta=" + mes(-1),
                e.token()), 200);
        assertThat(d(neto.path("local"))).isEqualByComparingTo("7500");
        assertThat(d(neto.path("cobrado"))).isEqualByComparingTo("1980");
        assertThat(d(neto.path("neto"))).isEqualByComparingTo("5520");
        assertThat(neto.path("meses")).hasSize(3);

        // El local sigue vigente con su cuota del mes pendiente
        JsonNode lista = exigir(get_(ALQUILERES + "?direccion=PAGADO", e.token()), 200);
        assertThat(lista.path("contratos")).hasSize(1);
        assertThat(d(lista.path("deuda"))).isGreaterThanOrEqualTo(new BigDecimal("2500"));
        assertThat(Map.of("estado", contrato(local).path("estado").asText())).containsEntry("estado", "VIGENTE");
    }
}
