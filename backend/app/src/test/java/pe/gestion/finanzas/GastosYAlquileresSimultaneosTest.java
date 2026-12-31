package pe.gestion.finanzas;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.sql.DriverManager;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ClassFileImporter;

/** Cambio no-perder-pagos-de-gastos-y-alquileres (issue #53): operaciones que coinciden. */
class GastosYAlquileresSimultaneosTest extends PruebaGastosAlquileres {

    private String fijo() {
        return gastoOk("nombre", "Internet", "categoria", "SERVICIOS", "frecuencia", "MENSUAL", "dia", 15,
                "mesInicio", mes(-1), "forma", "FIJO", "monto", 100).path("id").asText();
    }

    /** Contrato COBRADO desde hace tres meses, con renta de 300 y mora por día. */
    private String contrato() {
        return contratoOk("direccion", "COBRADO", "contraparte", "Rosa Huamán", "espacio", "Stand 1", "inicio",
                mes(-3) + "-01", "diaPago", 1, "renta", 300, "moraTipo", "POR_DIA", "moraMonto", 5).path("id").asText();
    }

    private String sql(String consulta) {
        return filas(baseDe(e.id()), consulta).get(0).values().iterator().next().toString();
    }

    private void ejecutarSql(String x) throws Exception {
        try (var c = DriverManager.getConnection(urlBase(baseDe(e.id())), "postgres", "");
             var st = c.createStatement()) {
            st.execute(x);
        }
    }

    @Test
    void editarUnGastoMientrasSePaga() throws Exception {
        String g = fijo();
        String o = obligacionId(g, mes(-1));
        List<Respuesta> r = aLaVez(fila("gasto_obligacion", o), List.of(),
                () -> pagarGasto(o, "monto", 100, "origen", "EXTERNO"),
                () -> put_(GASTOS + "/" + g, e.token(), mapa("nombre", "Internet", "categoria", "SERVICIOS",
                        "frecuencia", "MENSUAL", "dia", 15, "mesInicio", mes(-1), "forma", "FIJO", "monto", 120)));
        exigir(r.get(0), 201);
        exigir(r.get(1), 200);
        assertThat(d(obligacion(g, mes(-1)).path("pagado"))).isEqualByComparingTo("100");
    }

    @Test
    void agregarUnCargoMientrasSeCobra() throws Exception {
        String c = contrato();
        JsonNode q = cuota(c, mes(-3));
        String id = q.path("id").asText();
        ejecutarSql("UPDATE alquiler_cuota SET mora = mora - 5 WHERE id = '" + id + "'");
        List<Respuesta> r = aLaVez(fila("alquiler_contrato", c), List.of(),
                () -> cobrar(c, "monto", d(q.path("saldo")), "origen", "EXTERNO"),
                () -> post_(ALQUILERES + "/cuotas/" + id + "/cargos", e.token(),
                        Map.of("concepto", "Llave", "monto", 20)));
        exigir(r.get(0), 201);
        exigir(r.get(1), 200);
        assertThat(new BigDecimal(sql("SELECT pagado_renta FROM alquiler_cuota WHERE id = '" + id + "'")))
                .isEqualByComparingTo("300");
        assertThat(d(cuota(c, mes(-3)).path("saldo"))).isEqualByComparingTo("20");
    }

    private String conCargo(String c) {
        String id = cuota(c, mes(-3)).path("id").asText();
        exigir(post_(ALQUILERES + "/cuotas/" + id + "/cargos", e.token(),
                Map.of("concepto", "Llave", "monto", 20)), 200);
        return sql("SELECT id FROM alquiler_cargo");
    }

    @Test
    void quitarUnCargoMientrasSeCobra() throws Exception {
        String c = contrato();
        String cargo = conCargo(c);
        BigDecimal saldo = d(cuota(c, mes(-3)).path("saldo"));
        List<Respuesta> r = aLaVez(fila("alquiler_contrato", c), List.of(),
                () -> cobrar(c, "monto", saldo, "origen", "EXTERNO"),
                () -> delete_(ALQUILERES + "/cargos/" + cargo, e.token()));
        exigir(r.get(0), 201);
        assertThat(r.get(1).codigo()).isEqualTo("CONFLICTO");
        assertThat(r.get(1).cuerpo().toString()).contains("ya tiene pagos");
    }

    @Test
    void corregirUnReciboMientrasSeCobraSuReparto() throws Exception {
        String luz = gastoOk("nombre", "Luz", "categoria", "SERVICIOS", "frecuencia", "MENSUAL", "dia", 15,
                "mesInicio", mes(-2), "forma", "RECIBO", "estimado", 180).path("id").asText();
        String c = contrato();
        exigir(put_(ALQUILERES + "/" + c + "/servicios", e.token(), Map.of("servicios", List.of(
                mapa("gastoId", luz, "tipo", "PORCENTAJE", "valor", 50)))), 200);
        String o = obligacionId(luz, mes(-2));
        exigir(recibo(o, "monto", 100), 200);
        String cargo = sql("SELECT id FROM alquiler_cargo");
        BigDecimal deuda = d(cuota(c, mes(-3)).path("saldo")).add(d(cuota(c, mes(-2)).path("saldo")));
        List<Respuesta> r = aLaVez(fila("alquiler_cargo", cargo), List.of(),
                () -> recibo(o, "monto", 200), () -> cobrar(c, "monto", deuda, "origen", "EXTERNO"));
        exigir(r.get(0), 200);
        exigir(r.get(1), 201);
        assertThat(new BigDecimal(sql("SELECT monto FROM alquiler_cargo"))).isEqualByComparingTo("100");
    }

    @Test
    void repetirUnCobroMientrasEntraOtro() throws Exception {
        String c = contrato();
        Map<String, Object> primero = mapa("monto", 10, "origen", "EXTERNO");
        exigir(postClave(ALQUILERES + "/" + c + "/pagos", "clave-1", primero), 201);
        JsonNode q = cuota(c, mes(-3));
        String id = q.path("id").asText();
        ejecutarSql("UPDATE alquiler_cuota SET mora = mora - 5 WHERE id = '" + id + "'");
        List<Respuesta> r = aLaVez(fila("alquiler_cuota", id), List.of(),
                () -> cobrar(c, "monto", d(q.path("saldo")), "origen", "EXTERNO"),
                () -> postClave(ALQUILERES + "/" + c + "/pagos", "clave-1", primero));
        exigir(r.get(0), 201);
        exigir(r.get(1), 200);
        assertThat(new BigDecimal(sql("SELECT pagado_renta FROM alquiler_cuota WHERE id = '" + id + "'")))
                .isEqualByComparingTo("300");
        assertThat(sql("SELECT count(*) FROM alquiler_pago")).isEqualTo("2");
    }

    @Test
    void ventaMientrasSeDesactivaSuCuenta() throws Exception {
        String uni = producto("UNI", 1, 1000);
        String yape = banco("Yape", 0, hoy().toString());
        asociar("YAPE", null, yape);
        List<Respuesta> r = aLaVez(fila("cuenta_dinero", yape), List.of(), () -> desactivar(yape),
                () -> vender(e.token(), uni, 40, List.of(pago("YAPE", 40)), null));
        exigir(r.get(0), 200);
        exigir(r.get(1), 201);
        assertThat(saldo(yape)).isEqualByComparingTo("0");
    }

    @Test
    void reporteDelDiaMientrasSeDesactivaSuCuenta() throws Exception {
        modoVentas("REPORTE_DIARIO");
        String yape = banco("Yape", 0, hoy().toString());
        asociar("YAPE", null, yape);
        List<Respuesta> r = aLaVez(fila("cuenta_dinero", yape), List.of(), () -> desactivar(yape),
                () -> post_("/api/v1/ventas/reportes-diarios", e.token(), Map.of("fecha", hoy().toString(),
                        "total", 40, "pagos", List.of(pago("YAPE", 40)))));
        exigir(r.get(0), 200);
        exigir(r.get(1), 201);
        assertThat(saldo(yape)).isEqualByComparingTo("0");
    }

    /** Un método nuevo que no pida el turno, o que lea algo antes, volvería a perder pagos. */
    @Test
    void todasLasOperacionesPidenElTurnoAntesDeLeer() {
        JavaClasses clases = new ClassFileImporter().importPackages("pe.gestion.finanzas");
        for (String servicio : List.of("GastosFijosServicio", "AlquileresServicio")) {
            List<JavaMethod> metodos = clases.get("pe.gestion.finanzas.servicio." + servicio).getMethods().stream()
                    .filter(m -> m.getModifiers().contains(JavaModifier.PUBLIC)).toList();
            assertThat(metodos).hasSizeGreaterThan(10);
            for (JavaMethod m : metodos) {
                assertThat(m.isAnnotatedWith(Transactional.class)).as(m.getFullName()).isTrue();
                assertThat(m.getMethodCallsFromSelf().stream()
                        .min(Comparator.comparingInt(JavaMethodCall::getLineNumber))
                        .map(c -> c.getTarget().getName())).as(m.getFullName()).contains("tomarTurno");
            }
        }
        // Nadie más usa los repositorios de gastos y alquileres
        assertThat(clases.stream().filter(c -> !c.getName().contains("RepositoriosGastosAlquileres"))
                .filter(c -> c.getDirectDependenciesFromSelf().stream()
                        .anyMatch(x -> x.getTargetClass().getName().contains("RepositoriosGastosAlquileres$")))
                .map(JavaClass::getSimpleName).filter(n -> !n.endsWith("Test")))
                .containsExactlyInAnyOrder("GastosFijosServicio", "AlquileresServicio", "RepartoServicios",
                        "CuotasAlquiler");
    }

    private Respuesta desactivar(String cuenta) {
        return patch_(CUENTAS + "/" + cuenta + "/estado", e.token(), Map.of("activo", false));
    }
}
