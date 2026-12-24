package pe.gestion.reportes.consulta;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;

/** Períodos relativos de los filtros de fecha, resueltos con la fecha de hoy. Los períodos actuales terminan hoy. */
public final class FechasRelativas {

    public static final String HOY = "HOY";
    public static final String AYER = "AYER";
    public static final String ULTIMOS_N_DIAS = "ULTIMOS_N_DIAS";
    public static final String SEMANA_ACTUAL = "SEMANA_ACTUAL";
    public static final String SEMANA_ANTERIOR = "SEMANA_ANTERIOR";
    public static final String MES_ACTUAL = "MES_ACTUAL";
    public static final String MES_ANTERIOR = "MES_ANTERIOR";
    public static final String ANIO_ACTUAL = "ANIO_ACTUAL";
    public static final List<String> PERIODOS = List.of(HOY, AYER, ULTIMOS_N_DIAS, SEMANA_ACTUAL, SEMANA_ANTERIOR,
            MES_ACTUAL, MES_ANTERIOR, ANIO_ACTUAL);
    public static final int MAX_DIAS = 3660;

    public record Rango(LocalDate desde, LocalDate hasta) {}

    private FechasRelativas() {}

    public static Rango resolver(String relativo, Integer dias, LocalDate hoy) {
        LocalDate lunes = hoy.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        return switch (relativo) {
            case HOY -> new Rango(hoy, hoy);
            case AYER -> new Rango(hoy.minusDays(1), hoy.minusDays(1));
            case ULTIMOS_N_DIAS -> new Rango(hoy.minusDays(dias - 1L), hoy);
            case SEMANA_ACTUAL -> new Rango(lunes, hoy);
            case SEMANA_ANTERIOR -> new Rango(lunes.minusWeeks(1), lunes.minusDays(1));
            case MES_ACTUAL -> new Rango(hoy.withDayOfMonth(1), hoy);
            case MES_ANTERIOR -> {
                LocalDate inicio = hoy.withDayOfMonth(1).minusMonths(1);
                yield new Rango(inicio, inicio.with(TemporalAdjusters.lastDayOfMonth()));
            }
            case ANIO_ACTUAL -> new Rango(hoy.withDayOfYear(1), hoy);
            default -> throw new IllegalArgumentException("Período relativo desconocido: " + relativo);
        };
    }
}
