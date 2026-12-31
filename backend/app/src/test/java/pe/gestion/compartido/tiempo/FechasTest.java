package pe.gestion.compartido.tiempo;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;

import org.junit.jupiter.api.Test;

class FechasTest {

    private static String escrita(String utc) {
        return Fechas.escrita(OffsetDateTime.parse(utc));
    }

    @Test
    void escribeElMomentoEnLaHoraDeLima() {
        assertThat(escrita("2026-12-26T23:20:00Z")).isEqualTo("sábado 26 de diciembre a las 6:20 p. m.");
        // En UTC ya es otro día.
        assertThat(escrita("2026-12-27T03:05:00Z")).isEqualTo("sábado 26 de diciembre a las 10:05 p. m.");
        assertThat(escrita("2026-12-26T18:00:00Z")).isEqualTo("sábado 26 de diciembre a la 1:00 p. m.");
        assertThat(escrita("2026-12-26T05:00:00Z")).isEqualTo("sábado 26 de diciembre a las 12:00 a. m.");
        assertThat(escrita("2026-12-26T17:00:00Z")).isEqualTo("sábado 26 de diciembre a las 12:00 p. m.");
    }
}
