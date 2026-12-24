package pe.gestion.finanzas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.finanzas.servicio.CalculoPrestamos;
import pe.gestion.finanzas.servicio.CalculoPrestamos.Cuota;
import pe.gestion.finanzas.servicio.CalculoPrestamos.Periodo;

/** Cálculos de préstamos con las fechas de los escenarios (sin depender de la fecha real). */
class CalculoPrestamosTest {

    private static LocalDate f(String fecha) {
        return LocalDate.parse(fecha);
    }

    private static BigDecimal b(String v) {
        return new BigDecimal(v);
    }

    @Test
    void periodosDeLaSraLucy() {
        // Al 2027-02-10: dos períodos terminados y el que está en curso hasta el 2027-03-01
        List<Periodo> p = CalculoPrestamos.periodosHasta(f("2026-12-01"), f("2027-02-10"));
        assertThat(p).hasSize(3);
        assertThat(p.get(0).fin()).isEqualTo(f("2027-01-01"));
        assertThat(p.get(1).fin()).isEqualTo(f("2027-02-01"));
        assertThat(p.get(2).inicio()).isEqualTo(f("2027-02-01"));
        assertThat(p.get(2).fin()).isEqualTo(f("2027-03-01"));
    }

    @Test
    void mesMasCorto() {
        assertThat(CalculoPrestamos.periodo(f("2027-01-31"), 0).fin()).isEqualTo(f("2027-02-28"));
        assertThat(CalculoPrestamos.periodo(f("2027-01-31"), 1).inicio()).isEqualTo(f("2027-02-28"));
        assertThat(CalculoPrestamos.periodo(f("2027-01-31"), 1).fin()).isEqualTo(f("2027-03-31"));
    }

    @Test
    void interesProporcionalYPorcentaje() {
        // Lucy devuelve el 2027-01-16 en el período del 2027-01-01 al 2027-02-01 (31 días, 15 transcurridos)
        assertThat(CalculoPrestamos.proporcional(b("100.00"), f("2027-01-01"), f("2027-02-01"), f("2027-01-16")))
                .isEqualByComparingTo("48.39");
        assertThat(CalculoPrestamos.porcentaje(b("5000.00"), b("5"))).isEqualByComparingTo("250.00");
        assertThat(CalculoPrestamos.porcentaje(b("3000.00"), b("5"))).isEqualByComparingTo("150.00");
    }

    @Test
    void cuotasDeMontoFijoYDiariasSinDomingo() {
        List<Cuota> semanal = CalculoPrestamos.montoFijo(b("1000.00"), b("1200.00"), 10, CalculoPrestamos.SEMANAL,
                f("2026-12-07"), false);
        assertThat(semanal).hasSize(10);
        assertThat(semanal).allSatisfy(c -> {
            assertThat(c.total()).isEqualByComparingTo("120.00");
            assertThat(c.interes()).isEqualByComparingTo("20.00");
            assertThat(c.capital()).isEqualByComparingTo("100.00");
        });
        assertThat(semanal.get(9).vencimiento()).isEqualTo(f("2027-02-08"));
        assertThat(semanal.get(9).saldo()).isEqualByComparingTo("0");

        // Redondeo: la última cuota ajusta
        List<Cuota> tres = CalculoPrestamos.montoFijo(b("1000.00"), b("1100.00"), 3, CalculoPrestamos.MENSUAL,
                f("2027-01-15"), false);
        BigDecimal total = tres.stream().map(Cuota::total).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(total).isEqualByComparingTo("1100.00");
        assertThat(tres.get(2).capital().add(tres.get(0).capital()).add(tres.get(1).capital()))
                .isEqualByComparingTo("1000.00");

        // Sábado 2026-12-12: la segunda cuota diaria sin domingo es el lunes 2026-12-14
        assertThat(CalculoPrestamos.vencimiento(f("2026-12-12"), CalculoPrestamos.DIARIA, 1, true))
                .isEqualTo(f("2026-12-14"));
        assertThat(CalculoPrestamos.vencimiento(f("2026-12-12"), CalculoPrestamos.DIARIA, 1, false))
                .isEqualTo(f("2026-12-13"));
        assertThat(CalculoPrestamos.vencimiento(f("2026-12-01"), CalculoPrestamos.QUINCENAL, 2, false))
                .isEqualTo(f("2026-12-31"));
    }

    @Test
    void cuotaFijaYTasaAnual() {
        BigDecimal tem = CalculoPrestamos.tem(CalculoPrestamos.TEM, b("2"));
        List<Cuota> c = CalculoPrestamos.cuotaFija(b("10000.00"), tem, 12, f("2027-01-15"), null);
        assertThat(c.get(0).total()).isEqualByComparingTo("945.60");
        assertThat(c.get(0).interes()).isEqualByComparingTo("200.00");
        assertThat(c.get(0).capital()).isEqualByComparingTo("745.60");
        assertThat(c.get(11).saldo()).isEqualByComparingTo("0");
        assertThat(c.stream().map(Cuota::capital).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo("10000.00");

        BigDecimal anual = CalculoPrestamos.tem(CalculoPrestamos.TEA, b("30"));
        assertThat(anual.multiply(b("100")).setScale(4, java.math.RoundingMode.HALF_UP))
                .isEqualByComparingTo("2.2104");
    }

    @Test
    void cronogramaQueNoCuadra() {
        List<Cuota> filas = List.of(
                new Cuota(1, f("2027-01-10"), b("980.00"), b("90.00"), b("5.00"), null, null),
                new Cuota(2, f("2027-02-10"), b("1000.00"), b("60.00"), b("5.00"), null, null),
                new Cuota(3, f("2027-03-10"), b("1010.00"), b("30.60"), b("5.00"), null, null));
        assertThatThrownBy(() -> CalculoPrestamos.cronograma(b("3000.00"), filas))
                .isInstanceOfSatisfying(ErrorNegocio.class,
                        e -> assertThat(e.codigo()).isEqualTo("CRONOGRAMA_NO_CUADRA"));
    }
}
