package pe.gestion.planilla;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.DriverManager;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** Cambio corregir-planilla-simultanea (issues #35 a #37): operaciones de planilla que coinciden. */
class PlanillaSimultaneaTest extends PruebaPlanilla {

    private static final String P = "/api/v1/planillas";

    private static JsonNode ok(Respuesta r, int estado) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(estado);
        return r.cuerpo();
    }

    /** Empleado que cobra a diario desde ese día, con todos sus días marcados. */
    private String empleadoDiario(String nombre, Object tarifa, LocalDate desde) {
        String id = ok(altaEmpleado(nombre, puesto("Puesto " + nombre, "DIARIA", tarifa), desde,
                Map.of("modalidad", "POR_DIA", "tarifaCompleto", tarifa, "frecuenciaPago", "DIARIA"), null), 201)
                .path("id").asText();
        for (LocalDate f = desde; !f.isAfter(hoy()); f = f.plusDays(1)) marcarOk(id, f, "COMPLETO");
        return id;
    }

    private String generar(String empleado) {
        return ok(post_(P + "/periodos", e.token(), Map.of("empleadoId", empleado)), 201).get(0).path("id").asText();
    }

    private void anulaUnaSolaVez(String periodo, String pago) throws Exception {
        Supplier<Respuesta> anular = () -> post_(P + "/pagos/" + pago + "/anulacion", e.token(),
                Map.of("motivo", "Error"));
        List<Respuesta> r = aLaVez(fila("periodo_pago", periodo), List.of(), anular, anular);
        assertThat(r).extracting(Respuesta::estado).containsExactlyInAnyOrder(200, 409);
    }

    @Test
    void dosAnulacionesALaVezEnLaCaja() throws Exception {
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 500);
        String periodo = generar(empleadoDiario("Brígida", 179, hoy()));
        String pago = ok(pagarPlanilla(null, List.of(periodo), "CAJA"), 201).path("pagos").get(0).path("id").asText();
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("321");
        anulaUnaSolaVez(periodo, pago);
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("500");
    }

    @Test
    void dosAnulacionesALaVezEnElFondo() throws Exception {
        ok(post_("/api/v1/fondo-guardado/entradas", e.token(), Map.of("categoria", "APORTE_DUENO", "monto", 2000,
                "motivo", "Aporte")), 201);
        String periodo = generar(empleadoDiario("Cajero", 500, hoy()));
        String pago = ok(pagarPlanilla(null, List.of(periodo), "FONDO"), 201).path("pagos").get(0).path("id").asText();
        assertThat(d(fondo().path("saldoGeneral"))).isEqualByComparingTo("1500");
        anulaUnaSolaVez(periodo, pago);
        assertThat(d(fondo().path("saldoGeneral"))).isEqualByComparingTo("2000");
    }

    @Test
    void elMismoEnvioDosVecesALaVez() throws Exception {
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 500);
        String periodo = generar(empleadoDiario("Ángel", 230, hoy()));
        Supplier<Respuesta> pagar = () -> pagarPlanilla("MISMO-ENVIO", List.of(periodo), "CAJA");
        List<Respuesta> r = aLaVez(fila("periodo_pago", periodo), List.of(), pagar, pagar);
        assertThat(r).extracting(Respuesta::estado).containsExactlyInAnyOrder(201, 200);
        assertThat(r.get(0).cuerpo().path("pagos").get(0).path("id").asText())
                .isEqualTo(r.get(1).cuerpo().path("pagos").get(0).path("id").asText());
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("270");
    }

    /** Bloquear a un empleado para su planilla no impide registrar sus marcas: las dos terminan en cualquier orden. */
    @Test
    void generarLaPlanillaMientrasSeProponeLaAsistencia() throws Exception {
        LocalDate w = pasado(DayOfWeek.WEDNESDAY);
        List<String> ids = new ArrayList<>(List.of(porDia("Melany", w, 40, 20, 0, DayOfWeek.TUESDAY),
                porDia("Anyi", w, 40, 20, 0, DayOfWeek.TUESDAY)));
        ids.sort(null);
        String turno = ok(post_("/api/v1/personal/turnos", e.token(), Map.of("nombre", "Día", "horaInicio", "09:00",
                "horaFin", "21:00", "jornada", "COMPLETA")), 201).path("id").asText();
        for (String id : ids) {
            ok(post_("/api/v1/personal/horarios", e.token(), Map.of("empleadoId", id, "turnoId", turno, "fechas",
                    List.of(w.toString(), w.plusDays(1).toString()))), 201);
        }
        String sede = get_("/api/v1/personal/empleados/" + ids.get(0), e.token()).cuerpo().path("sedeId").asText();
        for (boolean homonimos : new boolean[] {false, true}) {
            // Primero, el nombre ordena al revés que el id; después, los dos se llaman igual.
            try (var c = DriverManager.getConnection(urlBase(baseDe(e.id())), "postgres", "");
                 var st = c.createStatement()) {
                st.execute("UPDATE empleado SET apellidos = '" + (homonimos ? "Ríos" : "Zeta") + "', nombres = 'Ana' "
                        + "WHERE id = '" + ids.get(0) + "'");
                st.execute("UPDATE empleado SET apellidos = '" + (homonimos ? "Ríos" : "Alfa") + "', nombres = 'Ana' "
                        + "WHERE id = '" + ids.get(1) + "'");
                st.execute("DELETE FROM asistencia");
                st.execute("DELETE FROM periodo_pago");
            }
            List<Respuesta> r = aLaVez(fila("empleado", ids.get(1)), List.of(),
                    () -> post_(P + "/periodos", e.token(), Map.of("sedeId", sede, "fecha", hoy().toString())),
                    () -> post_("/api/v1/asistencia/propuesta", e.token(), Map.of("sedeId", sede, "desde",
                            w.toString(), "hasta", w.plusDays(6).toString())));
            assertThat(ok(r.get(0), 201)).hasSizeGreaterThanOrEqualTo(4);
            assertThat(ok(r.get(1), 200).path("propuestas").asInt()).isEqualTo(4);
        }
    }

    @Test
    void dosPagosDeLosMismosEmpleadosEnOrdenContrario() throws Exception {
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 500);
        List<String> ids = new ArrayList<>();
        for (String nombre : List.of("Ana", "Berta", "Carla")) {
            String id = empleadoDiario(nombre, 100, hoy().minusDays(1));
            ok(movimiento(e.token(), sesion, "EGRESO", "ADELANTO_PERSONAL", 30, "Adelanto", id), 201);
            ids.add(id);
        }
        ids.sort(null);
        List<List<String>> periodos = new ArrayList<>();
        for (String id : ids) {
            List<String> suyos = List.of(generar(id), generar(id));
            // Sin descuento, el adelanto sigue pendiente y los dos pagos lo bloquean.
            for (String p : suyos) {
                ok(patch_(P + "/periodos/" + p, e.token(), Map.of("descuentoCargos", 0)), 200);
            }
            periodos.add(suyos);
        }
        String retenido = cargos(ids.get(2)).path("cargos").get(0).path("id").asText();
        // El primero espera el cargo del último empleado, y el segundo pide a los otros dos en el orden contrario.
        List<Respuesta> r = aLaVez(fila("cargo_personal", retenido), List.of(),
                () -> pagarPlanilla(null, List.of(periodos.get(0).get(0), periodos.get(2).get(0),
                        periodos.get(1).get(0)), "EXTERNO"),
                () -> pagarPlanilla(null, List.of(periodos.get(1).get(1), periodos.get(0).get(1)), "EXTERNO"));
        assertThat(ok(r.get(0), 201).path("pagos")).hasSize(3);
        assertThat(ok(r.get(1), 201).path("pagos")).hasSize(2);
    }

    /** Cada sede tiene su fondo: dos pagos que comparten sedes los toman en el mismo orden aunque los pidan al revés. */
    @Test
    void dosPagosDeVariasSedesDesdeElFondoEnOrdenContrario() throws Exception {
        List<String> sedes = new ArrayList<>();
        sedes.add(get_("/api/v1/personal/empleados/" + empleadoDiario("Principal", 100, hoy()), e.token()).cuerpo()
                .path("sedeId").asText());
        for (String codigo : List.of("NORTE", "SUR")) {
            sedes.add(ok(post_("/api/v1/sedes", e.token(), Map.of("codigo", codigo, "nombre", codigo)), 201)
                    .path("id").asText());
        }
        for (String sede : sedes) {
            ok(post_("/api/v1/fondo-guardado/entradas", e.token(), Map.of("sedeId", sede, "categoria",
                    "APORTE_DUENO", "monto", 1000, "motivo", "Aporte")), 201);
        }
        sedes.sort(null);
        String a = sedes.get(0), b = sedes.get(1), c = sedes.get(2);
        List<String> primero = List.of(deSede("Ana", a), deSede("Carla", c), deSede("Berta", b));
        List<String> segundo = List.of(deSede("Bruno", b), deSede("Abel", a));
        // El primero espera el fondo de la última sede con el de la primera ya tomado; el segundo pide las otras dos.
        List<Respuesta> r = aLaVez("SELECT 1 FROM fondo_guardado WHERE sede_id = '" + c + "' FOR UPDATE", List.of(),
                () -> pagarPlanilla(null, primero, "FONDO"), () -> pagarPlanilla(null, segundo, "FONDO"));
        assertThat(ok(r.get(0), 201).path("pagos").findValuesAsText("periodoId")).isEqualTo(primero);
        assertThat(ok(r.get(1), 201).path("pagos").findValuesAsText("periodoId")).isEqualTo(segundo);
        assertThat(sedes).extracting(x -> d(get_("/api/v1/fondo-guardado?sedeId=" + x, e.token()).cuerpo()
                .path("saldoGeneral")).intValue()).containsExactly(800, 800, 900);
    }

    private String deSede(String nombre, String sede) {
        String id = ok(altaEmpleado(nombre, puesto("Puesto " + nombre, "DIARIA", 100), hoy(), Map.of("modalidad",
                "POR_DIA", "tarifaCompleto", 100, "frecuenciaPago", "DIARIA"), Map.of("sedeId", sede)), 201)
                .path("id").asText();
        marcarOk(id, hoy(), "COMPLETO");
        return generar(id);
    }
}
