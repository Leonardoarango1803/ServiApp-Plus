package pe.gestion.planilla;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** Cambio corregir-ventas-simultaneas (issue #50): cargos que se anulan, descuentan o devuelven a la vez. */
class CargosSimultaneosTest extends PruebaPlanilla {

    private static final String PERIODOS = "/api/v1/planillas/periodos";
    private static final String VENTAS = "/api/v1/ventas";

    private String melany;
    private LocalDate w;

    @BeforeEach
    void prepararEmpleado() {
        modoVentas("AMBOS");
        w = pasado(DayOfWeek.WEDNESDAY);
        melany = porDia("Melany", w, 40, 20, 0, DayOfWeek.TUESDAY);
    }

    private static JsonNode ok(Respuesta r, int estado) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(estado);
        return r.cuerpo();
    }

    /** Borrador de la semana que empieza ese día, con la asistencia completa. */
    private String periodo(LocalDate desde) {
        marcarOk(melany, desde, "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO", "COMPLETO");
        Respuesta r = post_(PERIODOS, e.token(), Map.of("empleadoId", melany));
        assertThat(r.estado()).as(r.cuerpo().toString()).isLessThan(300);
        assertThat(r.cuerpo().get(0).path("desde").asText()).isEqualTo(desde.toString());
        return r.cuerpo().get(0).path("id").asText();
    }

    private Supplier<Respuesta> confirmar(String periodo) {
        return () -> post_(PERIODOS + "/" + periodo + "/confirmacion", e.token(), Map.of());
    }

    private Supplier<Respuesta> anular(String url) {
        return () -> post_(url + "/anulacion", e.token(), Map.of("motivo", "Error"));
    }

    private JsonNode consumo() {
        return ok(post_(VENTAS + "/consumos-personal", e.token(), Map.of("empleadoId", melany, "monto", 40,
                "descripcion", "Blusa")), 201);
    }

    private void cargo(String estado, String saldo, int descuentos) {
        JsonNode c = cargos(melany).path("cargos").get(0);
        assertThat(c.path("estado").asText()).as(c.toString()).isEqualTo(estado);
        assertThat(d(c.path("saldo"))).isEqualByComparingTo(saldo);
        assertThat(c.path("descuentos")).hasSize(descuentos);
    }

    private static void descontado(Respuesta r) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("CONSUMO_DESCONTADO");
    }

    @Test
    void anularUnConsumoQueLaPlanillaEstaDescontando() throws Exception {
        JsonNode consumo = consumo();
        List<Respuesta> r = aLaVez(fila("cargo_personal", consumo.path("cargoId").asText()), List.of(),
                confirmar(periodo(w)), anular(VENTAS + "/consumos-personal/" + consumo.path("id").asText()));
        ok(r.get(0), 200);
        descontado(r.get(1));
        cargo("DESCONTADO", "0", 1);
    }

    @Test
    void anularUnaVentaQueLaPlanillaEstaDescontando() throws Exception {
        String prenda = producto("PRENDA-1", 40, 10);
        JsonNode venta = ok(post_(VENTAS, e.token(), Map.of("empleadoId", melany, "lineas",
                List.of(Map.of("productoId", prenda, "cantidad", 1)), "pagos", List.of(pago("PLANILLA", 40)))), 201);
        String cargo = cargos(melany).path("cargos").get(0).path("id").asText();
        List<Respuesta> r = aLaVez(fila("cargo_personal", cargo), List.of(),
                confirmar(periodo(w)), anular(VENTAS + "/" + venta.path("id").asText()));
        ok(r.get(0), 200);
        descontado(r.get(1));
        cargo("DESCONTADO", "0", 1);
    }

    @Test
    void confirmarElPeriodoMientrasSeAnulaElConsumo() throws Exception {
        JsonNode consumo = consumo();
        List<Respuesta> r = aLaVez(fila("cargo_personal", consumo.path("cargoId").asText()), List.of(),
                anular(VENTAS + "/consumos-personal/" + consumo.path("id").asText()), confirmar(periodo(w)));
        ok(r.get(0), 200);
        assertThat(r.get(1).codigo()).as(r.get(1).cuerpo().toString()).isEqualTo("PERIODO_DESACTUALIZADO");
        cargo("ANULADO", "0", 0);
    }

    @Test
    void anularUnPeriodoMientrasOtroDescuentaElMismoCargo() throws Exception {
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 500);
        ok(movimiento(e.token(), sesion, "EGRESO", "ADELANTO_PERSONAL", 100, "Adelanto", melany), 201);
        String adelanto = cargos(melany).path("cargos").get(0).path("id").asText();
        String primero = periodo(w);
        ok(patch_(PERIODOS + "/" + primero, e.token(), Map.of("descuentoCargos", 60)), 200);
        ok(confirmar(primero).get(), 200);
        String segundo = periodo(w.plusDays(7));
        List<Respuesta> r = aLaVez(fila("cargo_personal", adelanto), List.of(),
                confirmar(segundo), anular(PERIODOS + "/" + primero));
        ok(r.get(0), 200);
        ok(r.get(1), 200);
        cargo("PENDIENTE", "60", 1);
    }

    /** Cambio no-mover-dinero-en-caja-cerrada (issue #51). */
    @Test
    void pagarUnPeriodoMientrasSeCierraLaCaja() throws Exception {
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 500);
        String periodo = periodo(w);
        ok(confirmar(periodo).get(), 200);
        List<Respuesta> r = aLaVez(fila("caja_sesion", sesion), List.of(),
                () -> cerrar(e.token(), sesion, Map.of("contado", 500)),
                () -> post_("/api/v1/planillas/pagos", e.token(), Map.of("periodos", List.of(periodo),
                        "origen", "CAJA")));
        ok(r.get(0), 200);
        assertThat(ok(r.get(1), 409).path("codigo").asText()).isEqualTo("SESION_CERRADA");
        assertThat(ok(get_(PERIODOS + "/" + periodo, e.token()), 200).path("estado").asText()).isEqualTo("CONFIRMADO");
        assertThat(sesion(e.token(), sesion).path("movimientos")).isEmpty();
    }
}
