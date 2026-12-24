package pe.gestion.finanzas;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** Cambio gastos-fijos-y-alquileres, tareas 3.2 a 3.5: contratos, cuotas, ajustes, servicios repartidos y mora. */
class AlquileresContratosTest extends PruebaGastosAlquileres {

    private JsonNode local(String inicio) {
        return contratoOk("direccion", "PAGADO", "contraparte", "Inmobiliaria Sol", "espacio", "Local de la avenida",
                "inicio", inicio, "diaPago", 1, "renta", 2500);
    }

    private JsonNode stand(String inicio, Object... extra) {
        Map<String, Object> d = mapa("direccion", "COBRADO", "contraparte", "Rosa Huamán", "espacio",
                "Stand 2 de la entrada", "inicio", inicio, "diaPago", 5, "renta", 600);
        d.putAll(mapa(extra));
        return exigir(post_(ALQUILERES, e.token(), d), 201);
    }

    // ---------- 3.2 Registro y cuotas ----------

    @Test
    void registroYCuotasMensuales() {
        JsonNode local = local(mes(-3) + "-01");
        assertThat(local.path("numero").asText()).isEqualTo("AL-0001");
        assertThat(local.path("estado").asText()).isEqualTo("VIGENTE");
        assertThat(local.path("direccion").asText()).isEqualTo("PAGADO");

        JsonNode stand = stand(mes(-3) + "-01", "contratoLocalId", local.path("id").asText());
        assertThat(stand.path("numero").asText()).isEqualTo("AL-0002");
        assertThat(stand.path("contratoLocalId").asText()).isEqualTo(local.path("id").asText());

        List<JsonNode> cuotas = lista(stand.path("cuotas"));
        assertThat(cuotas.get(0).path("mes").asText()).isEqualTo(mes(-3));
        assertThat(cuotas.get(0).path("vencimiento").asText()).isEqualTo(mes(-3) + "-05");
        assertThat(d(cuotas.get(0).path("renta"))).isEqualByComparingTo("600");
        assertThat(cuotas.get(0).path("estado").asText()).isEqualTo("VENCIDA");
        assertThat(LocalDate.parse(cuotas.get(cuotas.size() - 1).path("vencimiento").asText())).isAfter(hoy());
        assertThat(LocalDate.parse(cuotas.get(cuotas.size() - 2).path("vencimiento").asText()))
                .isBeforeOrEqualTo(hoy());

        // Inicio después del día de pago: la primera cuota vence en el inicio
        JsonNode tardio = stand(mes(-1) + "-10");
        assertThat(lista(tardio.path("cuotas")).get(0).path("vencimiento").asText()).isEqualTo(mes(-1) + "-10");
        assertThat(lista(tardio.path("cuotas")).get(1).path("vencimiento").asText()).isEqualTo(mes(0) + "-05");

        // Con fin: no hay cuotas después de él
        JsonNode corto = stand(mes(-3) + "-01", "fin", mes(-2) + "-20");
        assertThat(lista(corto.path("cuotas"))).hasSize(2);

        // Validaciones
        assertThat(registrarContrato("direccion", "COBRADO", "contraparte", "X", "espacio", "Y", "inicio", mes(0) + "-01",
                "diaPago", 5, "renta", 0).estado()).isEqualTo(400);
        assertThat(registrarContrato("direccion", "COBRADO", "contraparte", "X", "espacio", "Y", "inicio", mes(0) + "-01",
                "diaPago", 5, "renta", 100, "contratoLocalId", stand.path("id").asText()).estado()).isEqualTo(400);
        assertThat(registrarContrato("direccion", "PAGADO", "contraparte", "X", "espacio", "Y", "inicio", mes(0) + "-01",
                "diaPago", 5, "renta", 100, "contratoLocalId", local.path("id").asText()).estado()).isEqualTo(400);
        assertThat(registrarContrato("direccion", "OTRO", "contraparte", "X", "espacio", "Y", "inicio", mes(0) + "-01",
                "diaPago", 5, "renta", 100).estado()).isEqualTo(400);

        // Consulta de contratos
        JsonNode lista = exigir(get_(ALQUILERES + "?direccion=COBRADO&estado=VIGENTE", e.token()), 200);
        assertThat(lista.path("contratos")).hasSize(3);
        assertThat(d(lista.path("deuda"))).isPositive();
    }

    // ---------- 3.3 Ajuste de renta ----------

    @Test
    void renovacionConAumento() {
        String stand = stand(mes(-3) + "-01").path("id").asText();
        cobrarOk(stand, "monto", 600, "origen", "EXTERNO", "medio", "Efectivo al dueño");
        Respuesta sobrePagado = put_(ALQUILERES + "/" + stand + "/renta", e.token(),
                mapa("desde", mes(-3), "renta", 650));
        assertThat(sobrePagado.estado()).isEqualTo(409);

        JsonNode c = exigir(put_(ALQUILERES + "/" + stand + "/renta", e.token(),
                mapa("desde", mes(-2), "renta", 650, "nota", "Renovación anual")), 200);
        assertThat(d(cuota(stand, mes(-3)).path("renta"))).isEqualByComparingTo("600");
        assertThat(d(cuota(stand, mes(-2)).path("renta"))).isEqualByComparingTo("650");
        assertThat(d(cuota(stand, mes(-1)).path("renta"))).isEqualByComparingTo("650");
        assertThat(c.path("rentas")).hasSize(2);
        assertThat(c.path("rentas").get(1).path("desde").asText()).isEqualTo(mes(-2));
        assertThat(c.path("eventos").get(0).path("tipo").asText()).isEqualTo("AJUSTE_RENTA");
        assertThat(d(c.path("renta"))).isEqualByComparingTo("650");
    }

    // ---------- 3.4 Servicios repartidos y cargos ----------

    @Test
    void serviciosRepartidosYCargos() {
        String luz = gastoOk("nombre", "Luz del local", "categoria", "SERVICIOS", "frecuencia", "MENSUAL", "dia", 15,
                "mesInicio", mes(-3), "forma", "RECIBO", "estimado", 180).path("id").asText();
        String agua = gastoOk("nombre", "Agua", "categoria", "SERVICIOS", "frecuencia", "MENSUAL", "dia", 20,
                "mesInicio", mes(-3), "forma", "RECIBO").path("id").asText();
        // El agua de dos meses atrás ya tiene recibo antes de repartirla
        exigir(recibo(obligacionId(agua, mes(-2)), "monto", 88), 200);

        String stand = stand(mes(-3) + "-01").path("id").asText();
        JsonNode c = exigir(put_(ALQUILERES + "/" + stand + "/servicios", e.token(), Map.of("servicios", List.of(
                mapa("gastoId", luz, "tipo", "PORCENTAJE", "valor", 30),
                mapa("gastoId", agua, "tipo", "MONTO", "valor", 15)))), 200);
        assertThat(c.path("servicios")).hasSize(2);
        assertThat(d(cuota(stand, mes(-2)).path("cargos"))).isEqualByComparingTo("15");

        // Recibo de la luz: 30 % a la cuota del mes de su vencimiento
        String luzEnero = obligacionId(luz, mes(-3));
        exigir(recibo(luzEnero, "monto", 196.40, "vencimiento", mes(-3) + "-18"), 200);
        JsonNode enero = cuota(stand, mes(-3));
        assertThat(d(enero.path("cargos"))).isEqualByComparingTo("58.92");
        assertThat(enero.path("detalleCargos").get(0).path("concepto").asText()).startsWith("Luz del local");
        // Recibo corregido sin pagos: el cargo se recalcula
        exigir(recibo(luzEnero, "monto", 200), 200);
        assertThat(d(cuota(stand, mes(-3)).path("cargos"))).isEqualByComparingTo("60");

        // Un servicio solo se reparte en contratos COBRADOS
        String local = local(mes(-2) + "-01").path("id").asText();
        assertThat(put_(ALQUILERES + "/" + local + "/servicios", e.token(), Map.of("servicios", List.of(
                mapa("gastoId", luz, "tipo", "PORCENTAJE", "valor", 30)))).estado()).isEqualTo(400);

        // Arbitrios que cobra el arrendador
        String febreroLocal = cuota(local, mes(-2)).path("id").asText();
        JsonNode conCargo = exigir(post_(ALQUILERES + "/cuotas/" + febreroLocal + "/cargos", e.token(),
                mapa("concepto", "Arbitrios", "monto", 120)), 200);
        JsonNode feb = lista(conCargo.path("cuotas")).get(0);
        assertThat(d(feb.path("saldo"))).isEqualByComparingTo("2620");
        assertThat(feb.path("detalleCargos").get(0).path("categoria").asText()).isEqualTo("SERVICIOS");
        String cargo = feb.path("detalleCargos").get(0).path("id").asText();
        assertThat(delete_(ALQUILERES + "/cargos/" + cargo, e.token()).estado()).isEqualTo(200);
        assertThat(d(cuota(local, mes(-2)).path("saldo"))).isEqualByComparingTo("2500");
    }

    // ---------- 3.5 Mora ----------

    @Test
    void moraDiariaGraciaYCondonacion() {
        String stand = stand(mes(-3) + "-01", "moraTipo", "POR_DIA", "moraMonto", 5, "moraGracia", 3)
                .path("id").asText();
        // Cuota de hace tres meses sin pagar: la mora crece hasta hoy
        assertThat(d(cuota(stand, mes(-3)).path("mora"))).isPositive();

        // Pagada completa el día 12: cuatro días de mora (9, 10, 11 y 12) y queda fijada
        JsonNode r = cobrarOk(stand, "fecha", mes(-3) + "-12", "monto", 620, "origen", "EXTERNO");
        JsonNode enero = cuota(stand, mes(-3));
        assertThat(d(enero.path("mora"))).isEqualByComparingTo("20");
        assertThat(enero.path("estado").asText()).isEqualTo("PAGADA");
        assertThat(r.path("pago").path("aplicaciones").get(0).path("concepto").asText()).isEqualTo("MORA");

        // Pagada dentro de la gracia: sin mora
        cobrarOk(stand, "fecha", mes(-2) + "-08", "monto", 600, "origen", "EXTERNO");
        assertThat(d(cuota(stand, mes(-2)).path("mora"))).isEqualByComparingTo("0");
        assertThat(cuota(stand, mes(-2)).path("estado").asText()).isEqualTo("PAGADA");

        // Mora fija perdonada
        String otro = stand(mes(-2) + "-01", "moraTipo", "FIJA", "moraMonto", 30).path("id").asText();
        JsonNode atrasada = cuota(otro, mes(-2));
        assertThat(d(atrasada.path("saldoMora"))).isEqualByComparingTo("30");
        assertThat(post_(ALQUILERES + "/" + otro + "/condonaciones", e.token(),
                mapa("cuotaId", atrasada.path("id").asText())).estado()).isEqualTo(400);
        JsonNode perdonada = exigir(post_(ALQUILERES + "/" + otro + "/condonaciones", e.token(),
                mapa("cuotaId", atrasada.path("id").asText(), "nota", "Primer atraso")), 200);
        assertThat(d(cuota(otro, mes(-2)).path("saldoMora"))).isEqualByComparingTo("0");
        assertThat(d(cuota(otro, mes(-2)).path("saldo"))).isEqualByComparingTo("600");
        assertThat(perdonada.path("eventos").get(0).path("tipo").asText()).isEqualTo("CONDONACION");
        assertThat(d(perdonada.path("eventos").get(0).path("monto"))).isEqualByComparingTo("30");
    }
}
