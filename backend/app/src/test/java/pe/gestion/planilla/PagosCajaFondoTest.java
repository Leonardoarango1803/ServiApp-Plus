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
}
