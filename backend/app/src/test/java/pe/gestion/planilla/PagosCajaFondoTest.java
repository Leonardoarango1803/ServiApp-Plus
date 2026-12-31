package pe.gestion.planilla;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** Tarea 5.1: pagos de planilla en la caja y el fondo, y sus reversiones en los resúmenes. */
class PagosCajaFondoTest extends PruebaPlanilla {

    private static final String P = "/api/v1/planillas";

    /** Empleado pagado a diario con la tarifa indicada y su periodo de hoy, en BORRADOR. */
    private String periodoDeHoy(String nombre, Object tarifa) {
        Respuesta r = altaEmpleado(nombre, puesto("Puesto " + nombre, "DIARIA", tarifa), hoy(),
                Map.of("modalidad", "POR_DIA", "tarifaCompleto", tarifa, "frecuenciaPago", "DIARIA"), null);
        marcarOk(r.texto("id"), hoy(), "COMPLETO");
        return post_(P + "/periodos", e.token(), Map.of("empleadoId", r.texto("id"))).cuerpo().get(0).path("id")
                .asText();
    }

    @Test
    void pagoEnLaCajaYSuReversionEnElResumen() {
        modoVentas("DETALLADO");
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 500);
        String angel = periodoDeHoy("Ángel", 230);
        String grande = periodoDeHoy("Grande", 600);

        Respuesta insuficiente = post_(P + "/pagos", e.token(), Map.of("periodos", List.of(grande), "origen", "CAJA"));
        assertThat(insuficiente.estado()).isEqualTo(422);
        assertThat(insuficiente.codigo()).isEqualTo("EFECTIVO_INSUFICIENTE");
        assertThat(get_(P + "/periodos/" + grande, e.token()).cuerpo().path("estado").asText()).isEqualTo("BORRADOR");

        Respuesta pago = post_(P + "/pagos", e.token(), Map.of("periodos", List.of(angel), "origen", "CAJA"));
        assertThat(pago.estado()).as(pago.cuerpo().toString()).isEqualTo(201);
        String pagoId = pago.cuerpo().path("pagos").get(0).path("id").asText();
        JsonNode s = sesion(e.token(), sesion);
        JsonNode egreso = s.path("movimientos").get(0);
        assertThat(egreso.path("referenciaId").asText()).isEqualTo(pagoId);
        assertThat(egreso.path("origen").asText()).isEqualTo("PAGO_PLANILLA");
        assertThat(d(s.path("resumen").path("egresosPorNaturaleza").path("PAGO_PERSONAL"))).isEqualByComparingTo("230");
        assertThat(d(s.path("resumen").path("gastoNegocio"))).isEqualByComparingTo("230");
        assertThat(d(s.path("esperado"))).isEqualByComparingTo("270");
        // Un egreso manual no puede usar la categoría reservada a la planilla
        assertThat(movimiento(e.token(), sesion, "EGRESO", "PAGO_PLANILLA", 10, "Manual", null).estado()).isEqualTo(400);

        assertThat(post_(P + "/pagos/" + pagoId + "/anulacion", e.token(), Map.of("motivo", "Error")).estado())
                .isEqualTo(200);
        JsonNode r = sesion(e.token(), sesion);
        assertThat(d(r.path("resumen").path("egresosPorNaturaleza").path("PAGO_PERSONAL"))).isEqualByComparingTo("0");
        assertThat(d(r.path("resumen").path("gastoNegocio"))).isEqualByComparingTo("0");
        assertThat(d(r.path("resumen").path("totalEgresos"))).isEqualByComparingTo("0");
        assertThat(d(r.path("esperado"))).isEqualByComparingTo("500");
        // La reversión no es un ingreso por venta ni un ingreso no venta
        assertThat(r.path("resumen").path("ingresosPorNaturaleza").path("PAGO_PERSONAL").isMissingNode()).isTrue();
    }

    @Test
    void pagoDesdeElFondoYSuAnulacion() {
        assertThat(post_("/api/v1/fondo-guardado/entradas", e.token(), Map.of("categoria", "APORTE_DUENO",
                "monto", 2000, "motivo", "Aporte")).estado()).isEqualTo(201);
        String cajero = periodoDeHoy("Cajero", 1200);
        Respuesta pago = post_(P + "/pagos", e.token(), Map.of("periodos", List.of(cajero), "origen", "FONDO"));
        assertThat(pago.estado()).as(pago.cuerpo().toString()).isEqualTo(201);
        String pagoId = pago.cuerpo().path("pagos").get(0).path("id").asText();
        assertThat(d(fondo().path("saldoGeneral"))).isEqualByComparingTo("800");
        String url = "/api/v1/fondo-guardado/movimientos?desde=" + hoy() + "&hasta=" + hoy();
        JsonNode c = get_(url, e.token()).cuerpo();
        JsonNode salida = null;
        for (JsonNode m : c.path("movimientos")) {
            if (m.path("tipo").asText().equals("SALIDA")) salida = m;
        }
        assertThat(salida.path("naturaleza").asText()).isEqualTo("PAGO_PERSONAL");
        assertThat(salida.path("responsable").asText()).isEqualTo("Cajero Prueba");
        assertThat(salida.path("referenciaId").asText()).isEqualTo(pagoId);
        assertThat(d(c.path("salidasPorNaturaleza").path("PAGO_PERSONAL"))).isEqualByComparingTo("1200");

        assertThat(post_(P + "/pagos/" + pagoId + "/anulacion", e.token(), Map.of("motivo", "Error")).estado())
                .isEqualTo(200);
        assertThat(d(fondo().path("saldoGeneral"))).isEqualByComparingTo("2000");
        JsonNode despues = get_(url, e.token()).cuerpo();
        assertThat(d(despues.path("salidasPorNaturaleza").path("PAGO_PERSONAL"))).isEqualByComparingTo("0");
        assertThat(d(despues.path("entradas"))).isEqualByComparingTo("2000");
    }

    private String estado(String periodo) {
        return get_(P + "/periodos/" + periodo, e.token()).cuerpo().path("estado").asText();
    }

    private static JsonNode ok(Respuesta r, int estado) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(estado);
        return r.cuerpo();
    }

    /** Cambio corregir-planilla-simultanea (issue #36): solo la clave idéntica es una repetición. */
    @Test
    void clavesParecidasSonPagosDistintos() {
        String brigida = periodoDeHoy("Brígida", 100);
        String showy = periodoDeHoy("Showy", 80);
        ok(pagarPlanilla("abc:def", List.of(brigida), "EXTERNO"), 201);
        ok(pagarPlanilla("abc", List.of(showy), "EXTERNO"), 201);
        assertThat(estado(showy)).isEqualTo("PAGADO");
        assertThat(ok(pagarPlanilla(" abc ", List.of(showy), "EXTERNO"), 200).path("repetido").asBoolean()).isTrue();
    }

    @Test
    void laMismaClaveConOtroContenidoNoPaga() {
        String brigida = periodoDeHoy("Brígida", 100);
        String showy = periodoDeHoy("Showy", 80);
        String pago = ok(pagarPlanilla("K-1", List.of(brigida), "EXTERNO"), 201).path("pagos").get(0).path("id").asText();
        assertThat(pagarPlanilla("K-1", List.of(showy), "EXTERNO").codigo()).isEqualTo("CONFLICTO");
        assertThat(pagarPlanilla("K-1", List.of(brigida, showy), "EXTERNO").codigo()).isEqualTo("CONFLICTO");
        assertThat(pagarPlanilla("K-1", List.of(brigida), "CAJA").codigo()).isEqualTo("CONFLICTO");
        assertThat(estado(showy)).isEqualTo("BORRADOR");

        ok(post_(P + "/pagos/" + pago + "/anulacion", e.token(), Map.of("motivo", "Error")), 200);
        JsonNode repetido = ok(pagarPlanilla("K-1", List.of(brigida), "EXTERNO"), 200);
        assertThat(repetido.path("pagos").get(0).path("estado").asText()).isEqualTo("ANULADO");
        assertThat(estado(brigida)).as("para pagar de nuevo se usa otra clave").isEqualTo("CONFIRMADO");
        ok(pagarPlanilla("K-2", List.of(brigida), "EXTERNO"), 201);

        assertThat(pagarPlanilla("x".repeat(101), List.of(showy), "EXTERNO").estado()).isEqualTo(400);
        ok(pagarPlanilla("x".repeat(100), List.of(showy), "EXTERNO"), 201);
    }

    @Test
    void repetirUnLoteConUnNetoEnCero() {
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 500);
        String sinNeto = periodoDeHoy("Cero", 50);
        String empleado = get_(P + "/periodos/" + sinNeto, e.token()).cuerpo().path("empleadoId").asText();
        ok(movimiento(e.token(), sesion, "EGRESO", "ADELANTO_PERSONAL", 50, "Adelanto", empleado), 201);
        assertThat(d(ok(post_(P + "/periodos/" + sinNeto + "/recalculo", e.token(), Map.of()), 200).path("neto")))
                .isEqualByComparingTo("0");
        String angel = periodoDeHoy("Ángel", 230);
        String pago = ok(pagarPlanilla("LOTE", List.of(sinNeto, angel), "CAJA"), 201).path("pagos").get(0).path("id")
                .asText();
        JsonNode r = ok(pagarPlanilla("LOTE", List.of(sinNeto, angel), "CAJA"), 200);
        assertThat(r.path("pagos")).hasSize(1);
        assertThat(r.path("pagos").get(0).path("id").asText()).isEqualTo(pago);
        assertThat(r.path("periodos")).hasSize(2);
        ok(post_(P + "/periodos/" + sinNeto + "/anulacion", e.token(), Map.of("motivo", "Error")), 200);
        ok(pagarPlanilla("LOTE", List.of(sinNeto, angel), "CAJA"), 200);
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("220");
    }
}
