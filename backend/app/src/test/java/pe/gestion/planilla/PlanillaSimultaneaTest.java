package pe.gestion.planilla;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Cambio corregir-planilla-simultanea (issues #35 y #37): operaciones de planilla a la vez. Cada prueba fuerza el cruce
 * reteniendo un registro desde otra transacción hasta que las operaciones están esperando.
 */
class PlanillaSimultaneaTest extends PruebaPlanilla {

    private static final String P = "/api/v1/planillas";

    private Connection otra() throws SQLException {
        Connection c = DriverManager.getConnection(urlBase(baseDe(e.id())), "postgres", "");
        c.setAutoCommit(false);
        return c;
    }

    private int puestos;

    private String empleadoDiario(String nombre, Object tarifa, java.time.LocalDate ingreso) {
        Respuesta r = altaEmpleado(nombre, puesto("Puesto " + (++puestos), "DIARIA", tarifa), ingreso,
                Map.of("modalidad", "POR_DIA", "tarifaCompleto", tarifa, "frecuenciaPago", "DIARIA"), null);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.texto("id");
    }

    private String generar(String empleado) {
        Respuesta r = post_(P + "/periodos", e.token(), Map.of("empleadoId", empleado));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.cuerpo().get(0).path("id").asText();
    }

    /** Empleado pagado a diario y su periodo de hoy, en BORRADOR. */
    private String periodoDeHoy(String nombre, Object tarifa) {
        String id = empleadoDiario(nombre, tarifa, hoy());
        marcarOk(id, hoy(), "COMPLETO");
        return generar(id);
    }

    private Respuesta pagar(String clave, Map<String, Object> datos) {
        var peticion = MockMvcRequestBuilders.post(P + "/pagos");
        if (clave != null) peticion.header("Idempotency-Key", clave);
        return ejecutar(peticion, e.token(), datos);
    }

    private String pagoOk(String periodo, String origen) {
        Respuesta r = pagar(null, Map.of("periodos", List.of(periodo), "origen", origen));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.cuerpo().path("pagos").get(0).path("id").asText();
    }

    /** Lanza las dos operaciones mientras otra transacción retiene un registro, y las suelta juntas. */
    private List<Respuesta> aLaVez(String retener, java.util.function.Supplier<Respuesta> una,
                                   java.util.function.Supplier<Respuesta> otraOperacion, boolean esperan)
            throws Exception {
        try (Connection c = otra(); Statement st = c.createStatement()) {
            st.execute(retener);
            CompletableFuture<Respuesta> a = CompletableFuture.supplyAsync(una);
            Thread.sleep(1500);
            if (esperan) {
                assertThat(a.isDone()).as("la primera espera: %s", a.isDone() ? a.join().cuerpo() : "").isFalse();
            }
            CompletableFuture<Respuesta> b = CompletableFuture.supplyAsync(otraOperacion);
            Thread.sleep(1500);
            if (esperan) {
                assertThat(b.isDone()).as("la segunda espera: %s", b.isDone() ? b.join().cuerpo() : "").isFalse();
            }
            c.commit();
            return List.of(a.get(60, TimeUnit.SECONDS), b.get(60, TimeUnit.SECONDS));
        }
    }

    private static List<Integer> estados(List<Respuesta> rs) {
        return rs.stream().map(Respuesta::estado).toList();
    }

    // ---------- Anulación única (issue #35) ----------

    @Test
    void dosAnulacionesALaVezEnLaCaja() throws Exception {
        modoVentas("DETALLADO");
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 500);
        String periodo = periodoDeHoy("Brígida", 179);
        String pago = pagoOk(periodo, "CAJA");
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("321");

        List<Respuesta> rs = aLaVez("SELECT id FROM periodo_pago WHERE id = '" + periodo + "' FOR UPDATE",
                () -> post_(P + "/pagos/" + pago + "/anulacion", e.token(), Map.of("motivo", "Error")),
                () -> post_(P + "/pagos/" + pago + "/anulacion", e.token(), Map.of("motivo", "Error")), true);
        assertThat(estados(rs)).as(rs.get(0).cuerpo() + " " + rs.get(1).cuerpo()).containsExactlyInAnyOrder(200, 409);
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("500");
        assertThat(get_(P + "/periodos/" + periodo, e.token()).texto("estado")).isEqualTo("CONFIRMADO");
    }

    @Test
    void dosAnulacionesALaVezEnElFondo() throws Exception {
        assertThat(post_("/api/v1/fondo-guardado/entradas", e.token(), Map.of("categoria", "APORTE_DUENO",
                "monto", 2000, "motivo", "Aporte")).estado()).isEqualTo(201);
        String periodo = periodoDeHoy("Cajero", 500);
        String pago = pagoOk(periodo, "FONDO");
        assertThat(d(fondo().path("saldoGeneral"))).isEqualByComparingTo("1500");

        List<Respuesta> rs = aLaVez("SELECT id FROM periodo_pago WHERE id = '" + periodo + "' FOR UPDATE",
                () -> post_(P + "/pagos/" + pago + "/anulacion", e.token(), Map.of("motivo", "Error")),
                () -> post_(P + "/pagos/" + pago + "/anulacion", e.token(), Map.of("motivo", "Error")), true);
        assertThat(estados(rs)).as(rs.get(0).cuerpo() + " " + rs.get(1).cuerpo()).containsExactlyInAnyOrder(200, 409);
        assertThat(d(fondo().path("saldoGeneral"))).isEqualByComparingTo("2000");
    }

    // ---------- Operaciones a la vez sobre los mismos empleados (issue #37) ----------

    /**
     * Generar la planilla de la sede y proponer su asistencia, con dos homónimos cuyos apellidos ordenan al revés que su
     * id. No se esperan: el bloqueo del empleado al generar ({@code FOR NO KEY UPDATE}, el que usa Hibernate) no choca con
     * el que toma la clave foránea al guardar una marca ({@code FOR KEY SHARE}). Se retiene a un empleado con ese mismo
     * bloqueo y las dos terminan, sin que la base cancele ninguna (cambio corregir-planilla-simultanea, D5).
     */
    @Test
    void planillaYPropuestaDeAsistenciaALaVez() throws Exception {
        String uno = empleadoDiario("Rosa", 60, hoy().minusDays(3));
        String dos = empleadoDiario("Rosa", 60, hoy().minusDays(3));
        String menor = uno.compareTo(dos) < 0 ? uno : dos;
        String mayor = menor.equals(uno) ? dos : uno;
        try (Connection c = otra(); Statement st = c.createStatement()) {
            st.execute("UPDATE empleado SET apellidos = 'Zapata' WHERE id = '" + menor + "'");
            st.execute("UPDATE empleado SET apellidos = 'Alva' WHERE id = '" + mayor + "'");
            c.commit();
        }
        String turno = post_("/api/v1/personal/turnos", e.token(), Map.of("nombre", "Mañana", "horaInicio", "08:00",
                "horaFin", "16:00")).texto("id");
        for (String emp : List.of(uno, dos)) {
            Respuesta h = post_("/api/v1/personal/horarios", e.token(), Map.of("empleadoId", emp, "turnoId", turno,
                    "fechas", List.of(hoy().minusDays(2).toString())));
            assertThat(h.estado()).as(h.cuerpo().toString()).isEqualTo(201);
        }

        List<Respuesta> rs = aLaVez("SELECT id FROM empleado WHERE id = '" + menor + "' FOR KEY SHARE",
                () -> post_(P + "/periodos", e.token(), Map.of("fecha", hoy().toString())),
                () -> post_("/api/v1/asistencia/propuesta", e.token(), Map.of("desde", hoy().minusDays(2).toString(),
                        "hasta", hoy().minusDays(2).toString())), false);
        Respuesta planilla = rs.get(0);
        Respuesta propuesta = rs.get(1);
        assertThat(planilla.estado()).as(planilla.cuerpo().toString()).isEqualTo(201);
        assertThat(propuesta.estado()).as(propuesta.cuerpo().toString()).isEqualTo(200);
        assertThat(planilla.cuerpo()).hasSize(8);
        // La respuesta sigue por apellidos: primero Alva, el de id mayor.
        assertThat(planilla.cuerpo().get(0).path("empleadoId").asText()).isEqualTo(mayor);
        assertThat(propuesta.cuerpo().path("propuestas").asInt()).isEqualTo(2);
    }

    /** Dos pagos de periodos distintos de los mismos dos empleados, pedidos en orden contrario. */
    @Test
    void dosPagosDeLosMismosEmpleadosEnOrdenContrario() throws Exception {
        String uno = empleadoDiario("Showy", 50, hoy().minusDays(1));
        String dos = empleadoDiario("Brígida", 50, hoy().minusDays(1));
        String menor = uno.compareTo(dos) < 0 ? uno : dos;
        String mayor = menor.equals(uno) ? dos : uno;
        Map<String, List<String>> periodos = new HashMap<>();
        for (String emp : List.of(menor, mayor)) {
            marcarOk(emp, hoy().minusDays(1), "COMPLETO", "COMPLETO");
            periodos.put(emp, List.of(generar(emp), generar(emp)));
        }
        // Un cargo pendiente por empleado: confirmar un periodo bloquea los cargos de su empleado.
        try (Connection c = otra(); Statement st = c.createStatement()) {
            for (String emp : List.of(menor, mayor)) {
                st.execute("INSERT INTO cargo_personal (id, empleado_id, fecha, monto, saldo, estado, tipo) VALUES ('"
                        + UUID.randomUUID() + "', '" + emp + "', '" + hoy() + "', 5, 5, 'PENDIENTE', 'ADELANTO')");
            }
            c.commit();
        }
        List<String> primero = List.of(periodos.get(menor).get(0), periodos.get(mayor).get(0));
        List<String> segundo = List.of(periodos.get(mayor).get(1), periodos.get(menor).get(1));

        List<Respuesta> rs = aLaVez("SELECT id FROM cargo_personal WHERE empleado_id = '" + menor + "' FOR UPDATE",
                () -> pagar(null, Map.of("periodos", primero, "origen", "EXTERNO", "medio", "Transferencia")),
                () -> pagar(null, Map.of("periodos", segundo, "origen", "EXTERNO", "medio", "Transferencia")), true);
        assertThat(estados(rs)).as(rs.get(0).cuerpo() + " " + rs.get(1).cuerpo()).containsExactly(201, 201);
        // Cada respuesta conserva el orden pedido.
        assertThat(rs.get(1).cuerpo().path("periodos").get(0).path("id").asText()).isEqualTo(segundo.get(0));
        for (List<String> ps : periodos.values()) {
            for (String p : ps) {
                assertThat(get_(P + "/periodos/" + p, e.token()).texto("estado")).isEqualTo("PAGADO");
            }
        }
    }

    /** El mismo pago enviado dos veces a la vez con la misma clave (issue #36, D4). */
    @Test
    void mismoPagoDosVecesALaVez() throws Exception {
        assertThat(post_("/api/v1/fondo-guardado/entradas", e.token(), Map.of("categoria", "APORTE_DUENO",
                "monto", 2000, "motivo", "Aporte")).estado()).isEqualTo(201);
        String periodo = periodoDeHoy("Cajero", 500);
        Map<String, Object> datos = Map.of("periodos", List.of(periodo), "origen", "FONDO");

        List<Respuesta> rs = aLaVez("SELECT id FROM periodo_pago WHERE id = '" + periodo + "' FOR UPDATE",
                () -> pagar("pago-doble", datos), () -> pagar("pago-doble", datos), true);
        assertThat(estados(rs)).as(rs.get(0).cuerpo() + " " + rs.get(1).cuerpo()).containsExactly(201, 200);
        assertThat(rs.get(1).cuerpo().path("pagos").get(0).path("id").asText())
                .isEqualTo(rs.get(0).cuerpo().path("pagos").get(0).path("id").asText());
        assertThat(d(fondo().path("saldoGeneral"))).isEqualByComparingTo("1500");
        assertThat(new BigDecimal(rs.get(1).cuerpo().path("total").asText())).isEqualByComparingTo("500");
    }
}
