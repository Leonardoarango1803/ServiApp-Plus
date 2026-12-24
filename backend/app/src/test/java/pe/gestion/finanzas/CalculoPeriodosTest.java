package pe.gestion.finanzas;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import pe.gestion.finanzas.servicio.CalculoPeriodos;
import pe.gestion.finanzas.servicio.CalculoPeriodos.Periodo;

/** Cambio gastos-fijos-y-alquileres, tareas 2.1, 3.2 y 3.5: períodos, cuotas y mora con las fechas de los specs. */
class CalculoPeriodosTest {

    private static LocalDate f(String s) {
        return LocalDate.parse(s);
    }

    @Test
    void mesesDeLaLuz() {
        List<Periodo> p = CalculoPeriodos.periodos(f("2027-01-01"), null, 1, 15, f("2027-02-20"));
        assertThat(p).extracting(Periodo::vencimiento)
                .containsExactly(f("2027-01-15"), f("2027-02-15"), f("2027-03-15"));
        assertThat(p.get(0).fin()).isEqualTo(f("2027-01-31"));
    }

    @Test
    void dia31EnFebreroYMesDeFin() {
        List<Periodo> p = CalculoPeriodos.periodos(f("2027-01-01"), f("2027-02-01"), 1, 31, f("2027-12-31"));
        assertThat(p).extracting(Periodo::vencimiento).containsExactly(f("2027-01-31"), f("2027-02-28"));
    }

    @Test
    void gastoBimestral() {
        Periodo p = CalculoPeriodos.periodos(f("2027-01-01"), null, 2, 10, f("2027-01-05")).get(0);
        assertThat(p.inicio()).isEqualTo(f("2027-01-01"));
        assertThat(p.fin()).isEqualTo(f("2027-02-28"));
        assertThat(p.vencimiento()).isEqualTo(f("2027-02-10"));
    }

    @Test
    void cuotasDelStandEInicioDespuesDelDiaDePago() {
        List<LocalDate> meses = CalculoPeriodos.mesesContrato(f("2027-01-01"), null, 5, f("2027-02-20"));
        assertThat(meses).extracting(m -> CalculoPeriodos.vencimientoCuota(f("2027-01-01"), m, 5))
                .containsExactly(f("2027-01-05"), f("2027-02-05"), f("2027-03-05"));
        assertThat(CalculoPeriodos.vencimientoCuota(f("2027-01-10"), f("2027-01-01"), 5)).isEqualTo(f("2027-01-10"));
        assertThat(CalculoPeriodos.vencimientoCuota(f("2027-01-10"), f("2027-02-01"), 5)).isEqualTo(f("2027-02-05"));
        // Un contrato con fin no genera meses después de él
        assertThat(CalculoPeriodos.mesesContrato(f("2027-01-01"), f("2027-02-15"), 5, f("2028-01-01"))).hasSize(2);
    }

    @Test
    void moraDiariaFijaYDentroDeLaGracia() {
        assertThat(CalculoPeriodos.mora("POR_DIA", new BigDecimal("5"), 3, f("2027-01-05"), f("2027-01-12")))
                .isEqualByComparingTo("20");
        assertThat(CalculoPeriodos.mora("POR_DIA", new BigDecimal("5"), 3, f("2027-01-05"), f("2027-01-08")))
                .isEqualByComparingTo("0");
        assertThat(CalculoPeriodos.mora("FIJA", new BigDecimal("30"), 0, f("2027-01-05"), f("2027-01-06")))
                .isEqualByComparingTo("30");
        assertThat(CalculoPeriodos.mora(null, null, 0, f("2027-01-05"), f("2027-03-06"))).isEqualByComparingTo("0");
    }

    @Test
    void parteDeServicios() {
        assertThat(CalculoPeriodos.parte("PORCENTAJE", new BigDecimal("30"), new BigDecimal("196.40")))
                .isEqualByComparingTo("58.92");
        assertThat(CalculoPeriodos.parte("MONTO", new BigDecimal("15"), new BigDecimal("88.00")))
                .isEqualByComparingTo("15.00");
    }
}
