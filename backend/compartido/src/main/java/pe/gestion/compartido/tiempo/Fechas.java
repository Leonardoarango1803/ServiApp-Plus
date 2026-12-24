package pe.gestion.compartido.tiempo;

import java.time.LocalDate;
import java.time.ZoneId;

/** Fechas de negocio en la zona horaria de operación (America/Lima). */
public final class Fechas {

    public static final ZoneId ZONA = ZoneId.of("America/Lima");

    private Fechas() {}

    public static LocalDate hoy() {
        return LocalDate.now(ZONA);
    }
}
