package pe.gestion.planilla;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** Tareas 4.1 y 4.2: precio de personal, medio "Descuento por planilla" y consumos en modo reporte diario. */
class ConsumoPersonalTest extends PruebaPlanilla {

    private Respuesta venta(String empleado, boolean descuento, String producto, Map<String, Object> pago) {
        Map<String, Object> v = new HashMap<>(Map.of("lineas", List.of(Map.of("productoId", producto, "cantidad", 1)),
                "pagos", List.of(pago), "aplicarDescuentoPersonal", descuento));
        if (empleado != null) v.put("empleadoId", empleado);
        return post_("/api/v1/ventas", e.token(), v);
    }

    private JsonNode consumos(String empleado) {
        return get_("/api/v1/personal/empleados/" + empleado + "/cargos?tipo=CONSUMO", e.token()).cuerpo()
                .path("cargos");
    }

    @Test
    void precioDePersonalYDescuentoPorPlanilla() {
        assertThat(put_("/api/v1/parametros/DESCUENTO_PERSONAL", e.token(), Map.of("valor", "20")).estado())
                .isEqualTo(200);
        LocalDate w = pasado(DayOfWeek.WEDNESDAY);
        String melany = porDia("Melany", w, 40, 20, 0, DayOfWeek.TUESDAY);
        abrirOk(e.token(), caja("CAJA-1"), 100);
        String prenda = producto("PRENDA-1", 50, 10);

        Respuesta conDescuento = venta(melany, true, prenda, pago("EFECTIVO", 40));
        assertThat(conDescuento.estado()).as(conDescuento.cuerpo().toString()).isEqualTo(201);
        assertThat(conDescuento.decimal("total")).isEqualByComparingTo("40");
        assertThat(d(conDescuento.cuerpo().path("lineas").get(0).path("descuento"))).isEqualByComparingTo("10");
        assertThat(conDescuento.cuerpo().path("descuentoPersonal").asBoolean()).isTrue();
        assertThat(venta(melany, false, prenda, pago("EFECTIVO", 50)).decimal("total")).isEqualByComparingTo("50");

        assertThat(venta(null, false, prenda, pago("PLANILLA", 50)).estado()).isEqualTo(400);
        Respuesta aDescontar = venta(melany, false, prenda, pago("PLANILLA", 50));
        assertThat(aDescontar.estado()).as(aDescontar.cuerpo().toString()).isEqualTo(201);
        JsonNode consumo = consumos(melany).get(0);
        assertThat(d(consumo.path("monto"))).isEqualByComparingTo("50");
        assertThat(consumo.path("estado").asText()).isEqualTo("PENDIENTE");
        assertThat(consumo.path("referenciaId").asText()).isEqualTo(aDescontar.texto("id"));

        // Anular una venta cuyo consumo no se descontó anula el cargo
        Respuesta otra = venta(melany, false, prenda, pago("PLANILLA", 50));
        assertThat(post_("/api/v1/ventas/" + otra.texto("id") + "/anulacion", e.token(),
                Map.of("motivo", "Devolvió la prenda")).estado()).isEqualTo(200);
        assertThat(consumos(melany).findValuesAsText("estado")).containsExactlyInAnyOrder("PENDIENTE", "ANULADO");

        // Ya descontado en un periodo confirmado, la venta no se anula
        marcarOk(melany, w, "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO");
        String periodo = post_("/api/v1/planillas/periodos", e.token(), Map.of("empleadoId", melany)).cuerpo()
                .get(0).path("id").asText();
        assertThat(post_("/api/v1/planillas/periodos/" + periodo + "/confirmacion", e.token(), Map.of()).estado())
                .isEqualTo(200);
        Respuesta descontado = post_("/api/v1/ventas/" + aDescontar.texto("id") + "/anulacion", e.token(),
                Map.of("motivo", "Devolución"));
        assertThat(descontado.estado()).isEqualTo(422);
        assertThat(descontado.codigo()).isEqualTo("CONSUMO_DESCONTADO");
    }

    @Test
    void consumoAnotadoEnElReporteDiario() {
        modoVentas("REPORTE_DIARIO");
        String anyi = porDia("Anyi", pasado(DayOfWeek.WEDNESDAY), 40, 20, 0, DayOfWeek.TUESDAY);
        // El reporte declarado no acepta el medio de planilla
        assertThat(post_("/api/v1/ventas/reportes-diarios", e.token(), Map.of("total", 25,
                "pagos", List.of(pago("PLANILLA", 25)))).estado()).isEqualTo(400);

        Respuesta r = post_("/api/v1/ventas/consumos-personal", e.token(), Map.of("empleadoId", anyi, "monto", 25,
                "descripcion", "Blusa"));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        assertThat(r.texto("cargoId")).isNotBlank();
        assertThat(d(consumos(anyi).get(0).path("monto"))).isEqualByComparingTo("25");
        String url = "/api/v1/ventas/reportes-diarios?desde=" + hoy() + "&hasta=" + hoy();
        JsonNode reporte = get_(url, e.token()).cuerpo().get(0);
        assertThat(d(reporte.path("pagos").path("PLANILLA"))).isEqualByComparingTo("25");
        assertThat(d(reporte.path("total"))).isEqualByComparingTo("25");

        // Corregir el reporte declarado conserva el consumo anotado
        Respuesta corregido = put_("/api/v1/ventas/reportes-diarios/" + reporte.path("id").asText(), e.token(),
                Map.of("total", 100, "pagos", List.of(pago("EFECTIVO", 100))));
        assertThat(corregido.estado()).as(corregido.cuerpo().toString()).isEqualTo(200);
        assertThat(corregido.decimal("total")).isEqualByComparingTo("125");
        assertThat(d(corregido.cuerpo().path("pagos").path("PLANILLA"))).isEqualByComparingTo("25");

        assertThat(post_("/api/v1/ventas/consumos-personal/" + r.texto("id") + "/anulacion", e.token(), Map.of())
                .estado()).isEqualTo(400);
        Respuesta anulado = post_("/api/v1/ventas/consumos-personal/" + r.texto("id") + "/anulacion", e.token(),
                Map.of("motivo", "Se equivocó de prenda"));
        assertThat(anulado.estado()).as(anulado.cuerpo().toString()).isEqualTo(200);
        assertThat(anulado.texto("estado")).isEqualTo("ANULADO");
        assertThat(consumos(anyi).get(0).path("estado").asText()).isEqualTo("ANULADO");
        JsonNode despues = get_(url, e.token()).cuerpo().get(0);
        assertThat(d(despues.path("total"))).isEqualByComparingTo("100");
        assertThat(get_("/api/v1/ventas/consumos-personal", e.token()).cuerpo()).hasSize(1);
    }
}
