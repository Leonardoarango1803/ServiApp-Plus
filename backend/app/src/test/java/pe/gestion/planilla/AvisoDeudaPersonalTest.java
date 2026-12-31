package pe.gestion.planilla;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** Cambio permisos-ventas-y-aviso-deuda: aviso cuando lo cargado al sueldo supera el próximo pago estimado. */
class AvisoDeudaPersonalTest extends PruebaPlanilla {

    private static final String AVISO = "superaProximoPago";

    /** Precio 1.00: la cantidad vendida es el total de la venta. */
    String unidad;

    @BeforeEach
    void prepararUnidad() {
        unidad = producto("UNI", 1, 10000);
    }

    private Map<String, Object> solicitud(String empleado, Object cantidad, Object porPlanilla) {
        return new HashMap<>(Map.of("lineas", List.of(Map.of("productoId", unidad, "cantidad", cantidad)),
                "pagos", List.of(pago("PLANILLA", porPlanilla)), "empleadoId", empleado));
    }

    private JsonNode vender(String empleado, Object monto) {
        Respuesta r = post_("/api/v1/ventas", e.token(), solicitud(empleado, monto, monto));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.cuerpo();
    }

    private JsonNode calculo(Map<String, Object> venta) {
        Respuesta r = post_("/api/v1/ventas/calculo", e.token(), venta);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        return r.cuerpo();
    }

    private String conSueldo(String nombres, Object sueldo) {
        Respuesta r = altaEmpleado(nombres, puesto("Puesto " + nombres, "SEMANAL", sueldo), hoy().minusDays(10),
                Map.of("modalidad", "SUELDO_FIJO", "sueldo", sueldo, "frecuenciaPago", "SEMANAL"), null);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.texto("id");
    }

    /** Por día con un periodo semanal confirmado de 5 días completos y 1 medio: 220 de ingresos. */
    private String[] porDiaConfirmado() {
        LocalDate w = pasado(DayOfWeek.WEDNESDAY);
        String empleado = porDia("Anyi", w, 40, 20, 0, DayOfWeek.TUESDAY);
        marcarOk(empleado, w, "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO", "MEDIO_DIA", "DESCANSO");
        String periodo = post_("/api/v1/planillas/periodos", e.token(), Map.of("empleadoId", empleado)).cuerpo()
                .get(0).path("id").asText();
        Respuesta r = post_("/api/v1/planillas/periodos/" + periodo + "/confirmacion", e.token(), Map.of());
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        return new String[] {empleado, periodo};
    }

    private static List<String> campos(JsonNode n) {
        List<String> r = new ArrayList<>();
        n.fieldNames().forEachRemaining(r::add);
        return r;
    }

    private static List<String> conAviso(JsonNode sinAviso) {
        List<String> r = campos(sinAviso);
        assertThat(r).doesNotContain(AVISO);
        r.add(AVISO);
        return r;
    }

    @Test
    void avisaAntesYDespuesDeConfirmarSinMostrarMontos() {
        String melany = conSueldo("Melany", 240);
        assertThat(vender(melany, 200).has(AVISO)).isFalse();

        assertThat(calculo(solicitud(melany, 40, 40)).has(AVISO)).isFalse();
        JsonNode previo = calculo(solicitud(melany, 60, 60));
        assertThat(previo.path(AVISO).asBoolean()).isTrue();
        // Lo único nuevo es el aviso: ni el sueldo, ni el pago estimado, ni la deuda
        JsonNode sinAviso = calculo(solicitud(melany, 40, 40));
        assertThat(campos(previo)).containsExactlyInAnyOrderElementsOf(conAviso(sinAviso));
        // El cálculo previo no guarda nada
        assertThat(d(cargos(melany).path("totalPendiente"))).isEqualByComparingTo("200");

        JsonNode ventaSinAviso = vender(conSueldo("Rosa", 240), 60);
        JsonNode venta = vender(melany, 60);
        assertThat(venta.path(AVISO).asBoolean()).isTrue();
        assertThat(venta.path("estado").asText()).isNotEqualTo("ANULADA");
        assertThat(campos(venta)).containsExactlyInAnyOrderElementsOf(conAviso(ventaSinAviso));
        assertThat(d(cargos(melany).path("totalPendiente"))).isEqualByComparingTo("260");
        // Es un aviso del momento: al consultarla después ya no viene
        assertThat(get_("/api/v1/ventas/" + venta.path("id").asText(), e.token()).cuerpo().has(AVISO)).isFalse();
    }

    @Test
    void justoHastaElProximoPagoNoAvisa() {
        String melany = conSueldo("Melany", 240);
        vender(melany, 200);
        assertThat(vender(melany, 40).has(AVISO)).isFalse();
    }

    @Test
    void elCalculoPrevioComparaHastaElTotalYSoloConMedioDePlanilla() {
        String melany = conSueldo("Melany", 240);
        // Un pago mayor que la venta no se registraría
        assertThat(calculo(solicitud(melany, 10, 9999)).has(AVISO)).isFalse();
        Map<String, Object> enEfectivo = solicitud(melany, 300, 300);
        enEfectivo.put("pagos", List.of(pago("EFECTIVO", 300)));
        assertThat(calculo(enEfectivo).has(AVISO)).isFalse();
        enEfectivo.remove("pagos");
        assertThat(calculo(enEfectivo).has(AVISO)).isFalse();
        assertThat(calculo(solicitud(melany, 300, 300)).path(AVISO).asBoolean()).isTrue();
        // Un pago vacío se ignora, como antes
        enEfectivo.put("pagos", Arrays.asList((Object) null));
        assertThat(calculo(enEfectivo).has(AVISO)).isFalse();
    }

    @Test
    void porDiaSeComparaConElUltimoPeriodoConfirmado() {
        String[] anyi = porDiaConfirmado();
        assertThat(calculo(solicitud(anyi[0], 220, 220)).has(AVISO)).isFalse();
        assertThat(vender(anyi[0], 230).path(AVISO).asBoolean()).isTrue();
    }

    @Test
    void sinPoderEstimarNoAvisa() {
        LocalDate w = pasado(DayOfWeek.WEDNESDAY);
        String nuevo = porDia("Nuevo", w, 40, 20, 0, DayOfWeek.TUESDAY);
        assertThat(vender(nuevo, 40).has(AVISO)).isFalse();
        // Un periodo en borrador todavía no cuenta
        marcarOk(nuevo, w, "COMPLETO", "FALTA_INJUSTIFICADA", "FALTA_INJUSTIFICADA", "FALTA_INJUSTIFICADA", "FALTA_INJUSTIFICADA", "FALTA_INJUSTIFICADA", "FALTA_INJUSTIFICADA");
        assertThat(post_("/api/v1/planillas/periodos", e.token(), Map.of("empleadoId", nuevo)).cuerpo()).isNotEmpty();
        assertThat(vender(nuevo, 500).has(AVISO)).isFalse();

        Respuesta alTermino = altaEmpleado("Angel", puesto("Apoyo", "DIARIA", 40), w, Map.of("modalidad", "POR_DIA",
                "tarifaCompleto", 40, "frecuenciaPago", "AL_TERMINO"), null);
        assertThat(alTermino.estado()).as(alTermino.cuerpo().toString()).isEqualTo(201);
        assertThat(vender(alTermino.texto("id"), 500).has(AVISO)).isFalse();

        String melany = conSueldo("Melany", 240);
        assertThat(patch_("/api/v1/modulos/PLANILLA", e.token(), Map.of("activo", false)).estado()).isEqualTo(200);
        assertThat(vender(melany, 300).has(AVISO)).isFalse();
    }

    @Test
    void elConsumoAnotadoTambienAvisa() {
        modoVentas("REPORTE_DIARIO");
        String melany = conSueldo("Melany", 240);
        Map<String, Object> consumo = Map.of("empleadoId", melany, "monto", 200, "descripcion", "Abrigo");
        Respuesta r = post_("/api/v1/ventas/consumos-personal", e.token(), consumo);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        assertThat(r.cuerpo().has(AVISO)).isFalse();
        r = post_("/api/v1/ventas/consumos-personal", e.token(), Map.of("empleadoId", melany, "monto", 60,
                "descripcion", "Blusa"));
        assertThat(r.estado()).isEqualTo(201);
        assertThat(r.cuerpo().path(AVISO).asBoolean()).isTrue();
        assertThat(r.cuerpo().path("cargoId").asText()).isNotBlank();
        assertThat(get_("/api/v1/ventas/consumos-personal", e.token()).cuerpo().toString()).doesNotContain(AVISO);
    }
}
