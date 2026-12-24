package pe.gestion.finanzas;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;

/** Utilidades de las pruebas de gastos fijos y alquileres. */
public abstract class PruebaGastosAlquileres extends PruebaFinanzas {

    protected static final String GASTOS = "/api/v1/gastos-fijos";
    protected static final String ALQUILERES = "/api/v1/alquileres";

    protected static LocalDate hoy() {
        return Fechas.hoy();
    }

    /** Mes relativo al actual: -2 es dos meses atrás. */
    protected static String mes(int relativo) {
        return YearMonth.from(Fechas.hoy()).plusMonths(relativo).toString();
    }

    /** POST con la cabecera Idempotency-Key. */
    protected Respuesta postClave(String url, String clave, Object cuerpo) {
        return ejecutar(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(url)
                .header("Idempotency-Key", clave), e.token(), cuerpo);
    }

    // ---------- Gastos fijos ----------

    protected Respuesta registrarGasto(Object... kv) {
        return post_(GASTOS, e.token(), mapa(kv));
    }

    protected JsonNode gastoOk(Object... kv) {
        return exigir(registrarGasto(kv), 201);
    }

    protected List<JsonNode> obligaciones(String gasto) {
        return lista(exigir(get_(GASTOS + "/" + gasto + "/obligaciones", e.token()), 200));
    }

    /** Obligación del gasto cuyo período empieza en el mes indicado (YYYY-MM). */
    protected JsonNode obligacion(String gasto, String mes) {
        for (JsonNode o : obligaciones(gasto)) {
            if (o.path("periodoInicio").asText().startsWith(mes)) return o;
        }
        throw new AssertionError("Sin obligación de " + mes + " en " + obligaciones(gasto));
    }

    protected String obligacionId(String gasto, String mes) {
        return obligacion(gasto, mes).path("id").asText();
    }

    protected Respuesta recibo(String obligacion, Object... kv) {
        return put_(GASTOS + "/obligaciones/" + obligacion + "/recibo", e.token(), mapa(kv));
    }

    protected Respuesta pagarGasto(String obligacion, Object... kv) {
        return post_(GASTOS + "/obligaciones/" + obligacion + "/pagos", e.token(), mapa(kv));
    }

    protected JsonNode pagarGastoOk(String obligacion, Object... kv) {
        return exigir(pagarGasto(obligacion, kv), 201);
    }

    protected List<JsonNode> movimientosCaja(String sesion, String categoria) {
        List<JsonNode> r = new java.util.ArrayList<>();
        for (JsonNode m : sesion(e.token(), sesion).path("movimientos")) {
            if (m.path("categoria").asText().equals(categoria)) r.add(m);
        }
        return r;
    }

    // ---------- Alquileres ----------

    protected Respuesta registrarContrato(Object... kv) {
        return post_(ALQUILERES, e.token(), mapa(kv));
    }

    protected JsonNode contratoOk(Object... kv) {
        return exigir(registrarContrato(kv), 201);
    }

    protected JsonNode contrato(String id) {
        return exigir(get_(ALQUILERES + "/" + id, e.token()), 200);
    }

    /** Cuota del contrato del mes indicado (YYYY-MM). */
    protected JsonNode cuota(String contrato, String mes) {
        for (JsonNode q : contrato(contrato).path("cuotas")) {
            if (q.path("mes").asText().equals(mes)) return q;
        }
        throw new AssertionError("Sin cuota de " + mes + " en " + contrato(contrato).path("cuotas"));
    }

    protected Respuesta cobrar(String contrato, Object... kv) {
        return post_(ALQUILERES + "/" + contrato + "/pagos", e.token(), mapa(kv));
    }

    protected JsonNode cobrarOk(String contrato, Object... kv) {
        Respuesta r = cobrar(contrato, kv);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.cuerpo();
    }
}
