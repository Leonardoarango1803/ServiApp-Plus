package pe.gestion.precios.campanas;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Ocurrencias de una fecha especial en un año. Una fecha fija tiene mes y día (el 29 de febrero cae el 28 en los años
 * no bisiestos); una móvil, una regla:
 * <ul>
 *   <li>{@code SEMANA:<n>:<día ISO 1-7>:<mes>[:<desplazamiento>]}: el n-ésimo día de la semana del mes (n = 5, el
 *       último), más el desplazamiento en días;</li>
 *   <li>{@code PASCUA:<desplazamiento>}: relativa al domingo de Pascua.</li>
 * </ul>
 * Con año, la fecha ocurre solo ese año.
 */
public final class CalendarioFechas {

    private CalendarioFechas() {}

    public static Optional<LocalDate> ocurrencia(Short mes, Short dia, String regla, Integer anioUnico, int anio) {
        if (anioUnico != null && anioUnico != anio) return Optional.empty();
        if (regla == null) {
            if (mes == null || dia == null) return Optional.empty();
            LocalDate primero = LocalDate.of(anio, mes, 1);
            return Optional.of(primero.withDayOfMonth(Math.min(dia, primero.lengthOfMonth())));
        }
        String[] p = regla.split(":");
        return switch (p[0]) {
            case "SEMANA" -> {
                int n = Integer.parseInt(p[1]);
                DayOfWeek d = DayOfWeek.of(Integer.parseInt(p[2]));
                LocalDate primero = LocalDate.of(anio, Integer.parseInt(p[3]), 1);
                LocalDate base = n >= 5 ? primero.with(TemporalAdjusters.lastInMonth(d))
                        : primero.with(TemporalAdjusters.dayOfWeekInMonth(n, d));
                yield Optional.of(base.plusDays(p.length > 4 ? Integer.parseInt(p[4]) : 0));
            }
            case "PASCUA" -> Optional.of(pascua(anio).plusDays(Integer.parseInt(p[1])));
            default -> Optional.empty();
        };
    }

    /** Ocurrencias entre dos fechas, incluidas. */
    public static List<LocalDate> entre(Short mes, Short dia, String regla, Integer anioUnico, LocalDate desde,
                                        LocalDate hasta) {
        List<LocalDate> r = new ArrayList<>();
        for (int anio = desde.getYear(); anio <= hasta.getYear(); anio++) {
            ocurrencia(mes, dia, regla, anioUnico, anio)
                    .filter(f -> !f.isBefore(desde) && !f.isAfter(hasta)).ifPresent(r::add);
        }
        return r;
    }

    /** Domingo de Pascua del calendario gregoriano (algoritmo de Meeus/Jones/Butcher). */
    public static LocalDate pascua(int anio) {
        int a = anio % 19, b = anio / 100, c = anio % 100, d = b / 4, e = b % 4;
        int f = (b + 8) / 25, g = (b - f + 1) / 3, h = (19 * a + b - d - g + 15) % 30;
        int i = c / 4, k = c % 4, l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int mes = (h + l - 7 * m + 114) / 31, dia = (h + l - 7 * m + 114) % 31 + 1;
        return LocalDate.of(anio, mes, dia);
    }
}
