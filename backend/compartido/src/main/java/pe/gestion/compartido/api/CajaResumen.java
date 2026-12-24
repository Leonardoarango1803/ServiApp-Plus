package pe.gestion.compartido.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

/** Indicadores de caja por sede para el comparativo. Lo implementa el módulo de caja. */
public interface CajaResumen {

    /** Suma de las diferencias de los cierres de caja con fecha en el rango, por sede. */
    Map<UUID, BigDecimal> diferencias(LocalDate desde, LocalDate hasta);
}
