package pe.gestion.finanzas;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** Cambio gastos-fijos-y-alquileres, tareas 2.2 a 2.6: gastos fijos programados. */
class GastosFijosTest extends PruebaGastosAlquileres {

    /** Luz con recibo desde hace dos meses, vence el 15. */
    private JsonNode luz() {
        return gastoOk("nombre", "Luz del local", "categoria", "SERVICIOS", "frecuencia", "MENSUAL", "dia", 15,
                "mesInicio", mes(-2), "forma", "RECIBO", "estimado", 180, "suministro", "1234567",
                "proveedor", "Electro Sur");
    }

    private JsonNode fijo(String nombre, Object monto, int dia, String mesInicio) {
        return gastoOk("nombre", nombre, "categoria", "SERVICIOS", "frecuencia", "MENSUAL", "dia", dia,
                "mesInicio", mesInicio, "forma", "FIJO", "monto", monto);
    }

    // ---------- 2.2 Registro, obligaciones, cambios y desactivación ----------

    @Test
    void registroYObligacionesPorPeriodo() {
        JsonNode luz = luz();
        assertThat(luz.path("forma").asText()).isEqualTo("RECIBO");
        assertThat(d(luz.path("estimado"))).isEqualByComparingTo("180");
        assertThat(luz.path("activo").asBoolean()).isTrue();
        assertThat(luz.path("categoriaNombre").asText()).isEqualTo("Servicios básicos");

        // Desde el inicio hasta el primer vencimiento posterior a hoy
        List<JsonNode> obs = obligaciones(luz.path("id").asText());
        assertThat(obs.get(0).path("periodoInicio").asText()).isEqualTo(mes(-2) + "-01");
        assertThat(obs.get(0).path("vencimiento").asText()).isEqualTo(mes(-2) + "-15");
        assertThat(d(obs.get(0).path("monto"))).isEqualByComparingTo("180");
        assertThat(obs.get(0).path("esperaRecibo").asBoolean()).isTrue();
        assertThat(obs.get(0).path("estado").asText()).isEqualTo("VENCIDA");
        LocalDate ultimo = LocalDate.parse(obs.get(obs.size() - 1).path("vencimiento").asText());
        LocalDate penultimo = LocalDate.parse(obs.get(obs.size() - 2).path("vencimiento").asText());
        assertThat(ultimo).isAfter(hoy());
        assertThat(penultimo).isBeforeOrEqualTo(hoy());

        JsonNode vigilancia = fijo("Vigilancia", 50, 5, mes(-1));
        assertThat(d(vigilancia.path("monto"))).isEqualByComparingTo("50");

        // Validaciones
        Respuesta sinMonto = registrarGasto("nombre", "X", "categoria", "SERVICIOS", "frecuencia", "MENSUAL", "dia", 5,
                "mesInicio", mes(0), "forma", "FIJO");
        assertThat(sinMonto.estado()).isEqualTo(400);
        Respuesta sistema = registrarGasto("nombre", "X", "categoria", "COMISION_TARJETA", "frecuencia", "MENSUAL",
                "dia", 5, "mesInicio", mes(0), "forma", "FIJO", "monto", 10);
        assertThat(sistema.estado()).isEqualTo(400);
        assertThat(registrarGasto("nombre", "X", "categoria", "SERVICIOS", "frecuencia", "QUINCENAL", "dia", 5,
                "mesInicio", mes(0), "forma", "FIJO", "monto", 10).estado()).isEqualTo(400);
        assertThat(registrarGasto("nombre", "X", "categoria", "SERVICIOS", "frecuencia", "MENSUAL", "dia", 32,
                "mesInicio", mes(0), "forma", "FIJO", "monto", 10).estado()).isEqualTo(400);

        // Bimestral: un período de dos meses que vence en el segundo
        JsonNode agua = gastoOk("nombre", "Agua", "categoria", "SERVICIOS", "frecuencia", "BIMESTRAL", "dia", 10,
                "mesInicio", mes(1), "forma", "RECIBO");
        JsonNode bim = obligaciones(agua.path("id").asText()).get(0);
        assertThat(bim.path("periodoFin").asText()).isEqualTo(YearMonth.parse(mes(2)).atEndOfMonth().toString());
        assertThat(bim.path("vencimiento").asText()).isEqualTo(mes(2) + "-10");
    }

    @Test
    void aumentoDeLaVigilanciaYDesactivacion() {
        String banco = banco("BCP Tienda", 1000, null);
        String vig = fijo("Vigilancia", 50, 5, mes(-2)).path("id").asText();
        pagarGastoOk(obligacionId(vig, mes(-2)), "monto", 50, "origen", "CUENTA", "cuentaId", banco);

        JsonNode editado = exigir(put_(GASTOS + "/" + vig, e.token(), mapa("nombre", "Vigilancia", "categoria",
                "SERVICIOS", "frecuencia", "MENSUAL", "dia", 5, "mesInicio", mes(-2), "forma", "FIJO", "monto", 60)), 200);
        assertThat(d(editado.path("monto"))).isEqualByComparingTo("60");
        assertThat(d(obligacion(vig, mes(-2)).path("monto"))).isEqualByComparingTo("50");
        assertThat(obligacion(vig, mes(-2)).path("estado").asText()).isEqualTo("PAGADA");
        assertThat(d(obligacion(vig, mes(-1)).path("monto"))).isEqualByComparingTo("60");

        // Cambiar la frecuencia con pagos no se permite
        assertThat(put_(GASTOS + "/" + vig, e.token(), mapa("nombre", "Vigilancia", "categoria", "SERVICIOS",
                "frecuencia", "BIMESTRAL", "dia", 5, "mesInicio", mes(-2), "forma", "FIJO", "monto", 60)).estado())
                .isEqualTo(409);

        int antes = obligaciones(vig).size();
        JsonNode baja = exigir(patch_(GASTOS + "/" + vig + "/estado", e.token(), Map.of("activo", false)), 200);
        assertThat(baja.path("activo").asBoolean()).isFalse();
        assertThat(obligaciones(vig)).hasSize(antes);
        assertThat(obligacion(vig, mes(-2)).path("estado").asText()).isEqualTo("PAGADA");
    }

    // ---------- 2.3 y 2.4 Recibos, pagos y anulación ----------

    @Test
    void reciboYPagoDeLaLuzDesdeElBanco() {
        String banco = banco("BCP Tienda", 1000, null);
        String luz = luz().path("id").asText();
        String enero = obligacionId(luz, mes(-2));

        // Sin recibo no se paga
        Respuesta sinRecibo = pagarGasto(obligacionId(luz, mes(-1)), "monto", 100, "origen", "CUENTA",
                "cuentaId", banco);
        assertThat(sinRecibo.estado()).isEqualTo(422);
        assertThat(sinRecibo.codigo()).isEqualTo("RECIBO_PENDIENTE");

        JsonNode r = exigir(recibo(enero, "monto", 196.40, "numero", "S001-88412", "vencimiento", mes(-2) + "-18"), 200);
        assertThat(d(r.path("monto"))).isEqualByComparingTo("196.40");
        assertThat(r.path("vencimiento").asText()).isEqualTo(mes(-2) + "-18");
        assertThat(r.path("reciboNumero").asText()).isEqualTo("S001-88412");
        assertThat(r.path("esperaRecibo").asBoolean()).isFalse();

        JsonNode pago = pagarGastoOk(enero, "monto", 196.40, "origen", "CUENTA", "cuentaId", banco,
                "referencia", "OP-77120");
        assertThat(pago.path("obligacion").path("estado").asText()).isEqualTo("PAGADA");
        String pagoId = pago.path("pago").path("id").asText();
        JsonNode mov = lista(movimientosHoy(banco)).stream()
                .filter(m -> m.path("referenciaId").asText().equals(pagoId)).findFirst().orElseThrow();
        assertThat(mov.path("tipo").asText()).isEqualTo("EGRESO");
        assertThat(mov.path("naturaleza").asText()).isEqualTo("GASTO");
        assertThat(mov.path("categoria").asText()).isEqualTo("SERVICIOS");
        assertThat(d(mov.path("monto"))).isEqualByComparingTo("196.40");
        assertThat(saldo(banco)).isEqualByComparingTo("803.60");

        // Con pagos el recibo ya no se corrige
        assertThat(recibo(enero, "monto", 200).estado()).isEqualTo(409);

        // Resumen del mes: estimado contra real
        JsonNode resumen = exigir(get_(GASTOS + "/resumen?desde=" + mes(-2) + "&hasta=" + mes(-2), e.token()), 200);
        JsonNode servicios = resumen.path("categorias").get(0);
        assertThat(servicios.path("categoria").asText()).isEqualTo("SERVICIOS");
        JsonNode luzResumen = servicios.path("gastos").get(0);
        assertThat(d(luzResumen.path("estimado"))).isEqualByComparingTo("180");
        assertThat(d(luzResumen.path("real"))).isEqualByComparingTo("196.40");
        assertThat(d(luzResumen.path("pagado"))).isEqualByComparingTo("196.40");
        assertThat(d(luzResumen.path("diferencia"))).isEqualByComparingTo("16.40");
    }

    @Test
    void aguaEnDosPartesDesdeLaCajaYLimites() {
        String caja = caja("CAJA-1");
        String sesion = abrirOk(e.token(), caja, 500);
        String agua = gastoOk("nombre", "Agua", "categoria", "SERVICIOS", "frecuencia", "MENSUAL", "dia", 20,
                "mesInicio", mes(-1), "forma", "RECIBO").path("id").asText();
        String ob = obligacionId(agua, mes(-1));
        exigir(recibo(ob, "monto", 88), 200);

        JsonNode parte = pagarGastoOk(ob, "monto", 50, "origen", "CAJA", "cajaId", caja);
        assertThat(parte.path("obligacion").path("estado").asText()).isIn("PARCIAL", "VENCIDA");
        assertThat(d(parte.path("obligacion").path("pendiente"))).isEqualByComparingTo("38");
        JsonNode egreso = movimientosCaja(sesion, "SERVICIOS").get(0);
        assertThat(d(egreso.path("monto"))).isEqualByComparingTo("50");
        assertThat(egreso.path("referenciaId").asText()).isEqualTo(parte.path("pago").path("id").asText());
        assertThat(d(sesion(e.token(), sesion).path("resumen").path("gastoNegocio"))).isEqualByComparingTo("50");

        Respuesta exceso = pagarGasto(ob, "monto", 40, "origen", "CAJA", "cajaId", caja);
        assertThat(exceso.codigo()).isEqualTo("PAGO_EXCEDE_DEUDA");
        assertThat(exceso.decimal("pendiente")).isEqualByComparingTo("38");

        // Reintento con la misma clave: no mueve dinero otra vez
        Respuesta primero = postClave(GASTOS + "/obligaciones/" + ob + "/pagos", "agua-1",
                mapa("monto", 38, "origen", "CAJA", "cajaId", caja));
        assertThat(primero.estado()).isEqualTo(201);
        Respuesta repetido = postClave(GASTOS + "/obligaciones/" + ob + "/pagos", "agua-1",
                mapa("monto", 38, "origen", "CAJA", "cajaId", caja));
        assertThat(repetido.estado()).isEqualTo(200);
        assertThat(repetido.cuerpo().path("pago").path("id").asText())
                .isEqualTo(primero.cuerpo().path("pago").path("id").asText());
        assertThat(movimientosCaja(sesion, "SERVICIOS")).hasSize(2);
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("412");
    }

    @Test
    void anulacionDeUnPagoDuplicado() {
        String banco = banco("BCP Tienda", 500, null);
        String internet = fijo("Internet", 99, 10, mes(0)).path("id").asText();
        String ob = obligacionId(internet, mes(0));
        String pago = pagarGastoOk(ob, "monto", 99, "origen", "CUENTA", "cuentaId", banco).path("pago").path("id")
                .asText();
        assertThat(saldo(banco)).isEqualByComparingTo("401");

        String anular = GASTOS + "/pagos/" + pago + "/anulacion";
        JsonNode anulado = exigir(post_(anular, e.token(), Map.of("motivo", "Pago duplicado")), 200);
        assertThat(anulado.path("estado").asText()).isEqualTo("ANULADO");
        assertThat(d(obligacion(internet, mes(0)).path("pendiente"))).isEqualByComparingTo("99");
        assertThat(saldo(banco)).isEqualByComparingTo("500");
        assertThat(lista(movimientosHoy(banco)).stream().anyMatch(m -> m.path("tipo").asText().equals("INGRESO")
                && m.path("referenciaId").asText().equals(pago))).isTrue();
        assertThat(post_(anular, e.token(), Map.of("motivo", "Otra vez")).estado()).isEqualTo(409);
    }

    // ---------- 2.5 Omisión, vencimientos ----------

    @Test
    void omisionYVencimientos() {
        LocalDate hace5 = hoy().minusDays(5);
        LocalDate en3 = hoy().plusDays(3);
        String vig = fijo("Vigilancia", 50, hace5.getDayOfMonth(), YearMonth.from(hace5).toString()).path("id").asText();
        String internet = fijo("Internet", 99, en3.getDayOfMonth(), YearMonth.from(en3).toString()).path("id").asText();
        String agua = gastoOk("nombre", "Agua", "categoria", "SERVICIOS", "frecuencia", "MENSUAL", "dia",
                hace5.getDayOfMonth(), "mesInicio", YearMonth.from(hace5).toString(), "forma", "RECIBO", "estimado", 80)
                .path("id").asText();

        List<JsonNode> v = lista(exigir(get_(GASTOS + "/vencimientos?dias=7", e.token()), 200));
        assertThat(v).extracting(x -> x.path("gasto").asText()).containsExactlyInAnyOrder("Vigilancia", "Agua",
                "Internet");
        assertThat(v.get(v.size() - 1).path("gasto").asText()).isEqualTo("Internet");
        JsonNode vigilancia = v.stream().filter(x -> x.path("gasto").asText().equals("Vigilancia")).findFirst()
                .orElseThrow();
        assertThat(vigilancia.path("vencida").asBoolean()).isTrue();
        JsonNode aguaV = v.stream().filter(x -> x.path("gasto").asText().equals("Agua")).findFirst().orElseThrow();
        assertThat(aguaV.path("esperaRecibo").asBoolean()).isTrue();

        // Local cerrado: se omite el período del agua y sale de los vencimientos
        String ob = obligacionId(agua, YearMonth.from(hace5).toString());
        JsonNode omitida = exigir(post_(GASTOS + "/obligaciones/" + ob + "/omision", e.token(),
                Map.of("motivo", "Local cerrado por inventario")), 200);
        assertThat(omitida.path("estado").asText()).isEqualTo("OMITIDA");
        assertThat(lista(exigir(get_(GASTOS + "/vencimientos?dias=7", e.token()), 200)))
                .extracting(x -> x.path("gasto").asText()).doesNotContain("Agua");
        assertThat(post_(GASTOS + "/obligaciones/" + ob + "/reapertura", e.token(), Map.of()).estado())
                .isEqualTo(200);

        // Con pagos no se omite
        String vob = obligacionId(vig, YearMonth.from(hace5).toString());
        String caja = caja("CAJA-1");
        abrirOk(e.token(), caja, 100);
        pagarGastoOk(vob, "monto", 20, "origen", "CAJA", "cajaId", caja);
        assertThat(post_(GASTOS + "/obligaciones/" + vob + "/omision", e.token(), Map.of("motivo", "x")).estado())
                .isEqualTo(409);
        assertThat(internet).isNotBlank();
    }

    // ---------- 2.6 API: permisos y módulo ----------

    @Test
    void permisosYModulo() {
        String gasto = fijo("Vigilancia", 50, 5, mes(0)).path("id").asText();
        String lector = usuario("Lector", Set.of("FINANZAS:VER"));
        assertThat(get_(GASTOS, lector).estado()).isEqualTo(200);
        assertThat(post_(GASTOS, lector, mapa("nombre", "X", "categoria", "SERVICIOS", "frecuencia", "MENSUAL",
                "dia", 5, "mesInicio", mes(0), "forma", "FIJO", "monto", 10)).estado()).isEqualTo(403);
        assertThat(pagarGastoOk(obligacionId(gasto, mes(0)), "monto", 10, "origen", "EXTERNO", "medio", "Dueño")
                .path("pago").path("estado").asText()).isEqualTo("VIGENTE");
        String operador = usuario("Operador", Set.of("FINANZAS:VER", "FINANZAS:OPERAR"));
        assertThat(post_(GASTOS + "/obligaciones/" + obligacionId(gasto, mes(0)) + "/pagos", operador,
                mapa("monto", 10, "origen", "EXTERNO")).estado()).isEqualTo(201);
        assertThat(post_(GASTOS + "/obligaciones/" + obligacionId(gasto, mes(0)) + "/omision", operador,
                Map.of("motivo", "x")).estado()).isEqualTo(403);

        modulo("FINANZAS", false);
        assertThat(get_(GASTOS, e.token()).estado()).isEqualTo(403);
    }
}
