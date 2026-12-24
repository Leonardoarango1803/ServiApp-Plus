package pe.gestion.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import pe.gestion.notificaciones.tributos.CalendarioTributario;
import pe.gestion.notificaciones.tributos.CalendarioTributario.Entrada;
import pe.gestion.notificaciones.tributos.CalendarioTributario.Marca;
import pe.gestion.notificaciones.tributos.CalendarioTributario.Obligacion;
import pe.gestion.notificaciones.tributos.TributosServicio;

/** Cambio notificaciones-y-tributos, tarea 3.2: cálculo del calendario con las fechas 2027 de los escenarios. */
class CalendarioTributarioTest {

    private static final String RUC = "20123456789";

    /** Cronograma de un grupo: el período YYYY-MM vence el día indicado del mes siguiente. */
    private static Map<String, LocalDate> mensual(int dia, String... periodos) {
        Map<String, LocalDate> m = new TreeMap<>();
        for (String p : periodos) {
            m.put(p, YearMonth.parse(p).plusMonths(1).atDay(dia));
        }
        return m;
    }

    private static TreeMap<YearMonth, String> regimenes(Object... desdeRegimen) {
        TreeMap<YearMonth, String> r = new TreeMap<>();
        for (int i = 0; i < desdeRegimen.length; i += 2) {
            r.put(YearMonth.parse((String) desdeRegimen[i]), (String) desdeRegimen[i + 1]);
        }
        return r;
    }

    private static List<Obligacion> de(List<Obligacion> os, String periodo) {
        return os.stream().filter(o -> o.periodo().equals(periodo)).toList();
    }

    @Test
    void tiendaEnElRmtConTrabajadoresUsaElDigitoNueve() {
        assertThat(TributosServicio.grupo(RUC, false)).isEqualTo("9");
        Entrada en = new Entrada(regimenes("2027-01", "RMT"), true, mensual(25, "2027-01"), Map.of(), Map.of());
        List<Obligacion> os = de(CalendarioTributario.calcular(en, LocalDate.parse("2027-02-10")), "2027-01");
        assertThat(os).extracting(Obligacion::obligacion).containsExactlyInAnyOrder("IGV_RENTA", "PLAME");
        assertThat(os).allSatisfy(o -> {
            assertThat(o.vencimiento()).isEqualTo(LocalDate.parse("2027-02-25"));
            assertThat(o.estado()).isEqualTo("PENDIENTE");
        });
    }

    @Test
    void buenContribuyenteUsaSuPropioGrupo() {
        assertThat(TributosServicio.grupo(RUC, true)).isEqualTo("BC");
        assertThat(TributosServicio.grupo("10456789013", false)).isEqualTo("3");
    }

    @Test
    void rentaAnualSegunElRegimenDeDiciembre() {
        Map<String, LocalDate> anual = Map.of("2026", LocalDate.parse("2027-03-26"));
        Entrada rmt = new Entrada(regimenes("2026-06", "RMT"), false, mensual(25, "2027-01"), anual, Map.of());
        List<Obligacion> os = CalendarioTributario.calcular(rmt, LocalDate.parse("2027-02-10"));
        assertThat(de(os, "2026")).singleElement().satisfies(o -> {
            assertThat(o.obligacion()).isEqualTo("RENTA_ANUAL");
            assertThat(o.vencimiento()).isEqualTo(LocalDate.parse("2027-03-26"));
            assertThat(o.regimen()).isEqualTo("RMT");
        });
        // En el NRUS en diciembre no hay renta anual, aunque pase al RMT después.
        Entrada nrus = new Entrada(regimenes("2026-06", "NRUS", "2027-01", "RMT"), false, mensual(25, "2027-01"),
                anual, Map.of());
        assertThat(de(CalendarioTributario.calcular(nrus, LocalDate.parse("2027-02-10")), "2026")).isEmpty();
    }

    @Test
    void pasoAlRmtDesdeJulio() {
        Entrada en = new Entrada(regimenes("2027-01", "NRUS", "2027-07", "RMT"), false,
                mensual(20, "2027-01", "2027-02", "2027-03", "2027-04", "2027-05", "2027-06", "2027-07", "2027-08"),
                Map.of(), Map.of());
        List<Obligacion> os = CalendarioTributario.calcular(en, LocalDate.parse("2027-09-01"));
        assertThat(os.stream().filter(o -> o.periodo().compareTo("2027-07") < 0))
                .hasSize(6).allMatch(o -> o.obligacion().equals("CUOTA_NRUS") && o.regimen().equals("NRUS"));
        assertThat(os.stream().filter(o -> o.periodo().compareTo("2027-07") >= 0))
                .hasSize(2).allMatch(o -> o.obligacion().equals("IGV_RENTA") && o.regimen().equals("RMT"));
    }

    @Test
    void declaracionOlvidadaQuedaVencida() {
        Entrada en = new Entrada(regimenes("2027-01", "RMT"), false, mensual(25, "2027-01"), Map.of(), Map.of());
        assertThat(de(CalendarioTributario.calcular(en, LocalDate.parse("2027-02-25")), "2027-01"))
                .singleElement().extracting(Obligacion::estado).isEqualTo("PENDIENTE");
        assertThat(de(CalendarioTributario.calcular(en, LocalDate.parse("2027-02-26")), "2027-01"))
                .singleElement().extracting(Obligacion::estado).isEqualTo("VENCIDA");
    }

    @Test
    void periodoCerradoSinCronogramaYMesEnCursoOmitido() {
        Map<String, LocalDate> cargado = mensual(20, "2027-01", "2027-02", "2027-03", "2027-04", "2027-05",
                "2027-06", "2027-07", "2027-08", "2027-09", "2027-10");
        Entrada en = new Entrada(regimenes("2027-01", "RMT"), false, cargado, Map.of(), Map.of());
        List<Obligacion> os = CalendarioTributario.calcular(en, LocalDate.parse("2027-12-02"));
        assertThat(de(os, "2027-11")).singleElement().satisfies(o -> {
            assertThat(o.estado()).isEqualTo("SIN_CRONOGRAMA");
            assertThat(o.vencimiento()).isNull();
        });
        assertThat(de(os, "2027-12")).isEmpty();
    }

    @Test
    void marcasATiempoYFueraDePlazo() {
        Map<String, Marca> marcas = new HashMap<>();
        marcas.put(CalendarioTributario.clave("IGV_RENTA", "2027-01"),
                new Marca(UUID.randomUUID(), LocalDate.parse("2027-02-20"), "750012345", null));
        marcas.put(CalendarioTributario.clave("PLAME", "2027-01"),
                new Marca(UUID.randomUUID(), LocalDate.parse("2027-03-02"), null, null));
        Entrada en = new Entrada(regimenes("2027-01", "RMT"), true, mensual(25, "2027-01"), Map.of(), marcas);
        List<Obligacion> os = de(CalendarioTributario.calcular(en, LocalDate.parse("2027-03-05")), "2027-01");
        assertThat(os).allMatch(o -> o.estado().equals("PRESENTADA"));
        assertThat(os).filteredOn(o -> o.obligacion().equals("IGV_RENTA")).singleElement()
                .satisfies(o -> {
                    assertThat(o.fueraDePlazo()).isFalse();
                    assertThat(o.marca().numeroOrden()).isEqualTo("750012345");
                });
        assertThat(os).filteredOn(o -> o.obligacion().equals("PLAME")).singleElement()
                .extracting(Obligacion::fueraDePlazo).isEqualTo(true);
    }

    @Test
    void elRangoNoPasaDeDiciembreDelAnioSiguiente() {
        Entrada en = new Entrada(regimenes("2027-01", "RMT"), false, mensual(20, "2027-01", "2028-12", "2029-01"),
                Map.of("2027", LocalDate.parse("2028-03-20"), "2028", LocalDate.parse("2029-03-20")), Map.of());
        List<Obligacion> os = CalendarioTributario.calcular(en, LocalDate.parse("2027-02-10"));
        assertThat(os).extracting(Obligacion::periodo).contains("2027-01", "2028-12")
                .doesNotContain("2029-01", "2028");
        assertThat(os).extracting(Obligacion::periodo).contains("2027");
    }
}
