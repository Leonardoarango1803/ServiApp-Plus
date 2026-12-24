package pe.gestion.precios;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import pe.gestion.precios.campanas.CalendarioFechas;

/** Cambio promociones-por-canal, tarea 2.3: fechas fijas y móviles de varios años. */
class CalendarioFechasTest {

    private static LocalDate regla(String regla, int anio) {
        return CalendarioFechas.ocurrencia(null, null, regla, null, anio).orElseThrow();
    }

    @Test
    void fechasMoviles() {
        assertThat(regla("SEMANA:2:7:5", 2027)).isEqualTo(LocalDate.of(2027, 5, 9));
        assertThat(regla("SEMANA:2:7:5", 2026)).isEqualTo(LocalDate.of(2026, 5, 10));
        assertThat(regla("SEMANA:3:7:6", 2027)).isEqualTo(LocalDate.of(2027, 6, 20));
        assertThat(regla("SEMANA:4:4:11:1", 2026)).isEqualTo(LocalDate.of(2026, 11, 27));
        assertThat(regla("SEMANA:2:1:3", 2027)).isEqualTo(LocalDate.of(2027, 3, 8));
        assertThat(regla("SEMANA:2:7:4", 2027)).isEqualTo(LocalDate.of(2027, 4, 11));
        assertThat(regla("SEMANA:5:5:5", 2027)).isEqualTo(LocalDate.of(2027, 5, 28));
    }

    @Test
    void pascuaYSemanaSanta() {
        assertThat(CalendarioFechas.pascua(2025)).isEqualTo(LocalDate.of(2025, 4, 20));
        assertThat(CalendarioFechas.pascua(2026)).isEqualTo(LocalDate.of(2026, 4, 5));
        assertThat(CalendarioFechas.pascua(2027)).isEqualTo(LocalDate.of(2027, 3, 28));
        assertThat(CalendarioFechas.pascua(2038)).isEqualTo(LocalDate.of(2038, 4, 25));
        assertThat(regla("PASCUA:-3", 2027)).isEqualTo(LocalDate.of(2027, 3, 25));
    }

    @Test
    void fechasFijasUnicasYBisiestos() {
        assertThat(CalendarioFechas.ocurrencia((short) 2, (short) 29, null, null, 2027))
                .contains(LocalDate.of(2027, 2, 28));
        assertThat(CalendarioFechas.ocurrencia((short) 2, (short) 29, null, null, 2028))
                .contains(LocalDate.of(2028, 2, 29));
        assertThat(CalendarioFechas.ocurrencia((short) 9, (short) 15, null, 2027, 2028)).isEmpty();
        assertThat(CalendarioFechas.entre((short) 12, (short) 25, null, null, LocalDate.of(2026, 12, 1),
                LocalDate.of(2028, 1, 1))).containsExactly(LocalDate.of(2026, 12, 25), LocalDate.of(2027, 12, 25));
    }
}
