package pe.gestion.compartido.tiempo;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Fechas de negocio en la zona horaria de operación (America/Lima). */
public final class Fechas {

    public static final ZoneId ZONA = ZoneId.of("America/Lima");

    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", Locale.of("es", "PE"));
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("h:mm");

    private Fechas() {}

    public static LocalDate hoy() {
        return LocalDate.now(ZONA);
    }

    /** Momento cercano para leer en un correo: «sábado 26 de diciembre a las 6:20 p. m.», sin el año. */
    public static String escrita(OffsetDateTime momento) {
        ZonedDateTime t = momento.atZoneSameInstant(ZONA);
        return DIA.format(t) + (t.getHour() % 12 == 1 ? " a la " : " a las ") + HORA.format(t)
                + (t.getHour() < 12 ? " a. m." : " p. m.");
    }
}
