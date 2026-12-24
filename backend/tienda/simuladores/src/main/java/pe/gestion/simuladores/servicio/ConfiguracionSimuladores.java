package pe.gestion.simuladores.servicio;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.Parametros;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.tiempo.Fechas;

/** Configuración de la estimación y del período base de las simulaciones. */
@Service
public class ConfiguracionSimuladores {

    public static final String MANUAL = "MANUAL";
    public static final String HISTORIAL = "HISTORIAL";
    private static final Set<String> ESTIMACIONES = Set.of(MANUAL, HISTORIAL);
    static final int DIAS_POR_DEFECTO = 28;
    static final int MAX_DIAS_BASE = 366;

    public record Configuracion(String estimacion, Integer periodoBaseDias) {}

    /** Período base resuelto, con sus días. */
    public record Periodo(LocalDate desde, LocalDate hasta, int dias) {}

    private final Parametros parametros;

    ConfiguracionSimuladores(Parametros parametros) {
        this.parametros = parametros;
    }

    @Transactional(readOnly = true)
    public Configuracion consultar() {
        String estimacion = parametros.valor(Parametros.ESTIMACION_PROMOCIONES, null).orElse(MANUAL);
        return new Configuracion(ESTIMACIONES.contains(estimacion) ? estimacion : MANUAL, diasBase());
    }

    @Transactional
    public Configuracion actualizar(Configuracion c) {
        if (c == null) throw ErrorNegocio.validacion("estimacion", "Indique la configuración");
        if (c.estimacion() != null) {
            String e = c.estimacion().trim().toUpperCase(Locale.ROOT);
            if (!ESTIMACIONES.contains(e)) {
                throw ErrorNegocio.validacion("estimacion", "La estimación debe ser MANUAL o HISTORIAL");
            }
            parametros.establecer(Parametros.ESTIMACION_PROMOCIONES, e, null);
        }
        if (c.periodoBaseDias() != null) {
            if (c.periodoBaseDias() < 7 || c.periodoBaseDias() > 365) {
                throw ErrorNegocio.validacion("periodoBaseDias", "El período base debe tener de 7 a 365 días");
            }
            parametros.establecer(Parametros.PERIODO_BASE_DIAS, c.periodoBaseDias().toString(), null);
        }
        return consultar();
    }

    int diasBase() {
        int dias = parametros.entero(Parametros.PERIODO_BASE_DIAS, null, DIAS_POR_DEFECTO);
        return dias < 7 || dias > 365 ? DIAS_POR_DEFECTO : dias;
    }

    /** Período base: el indicado o los días configurados que terminan ayer. */
    public Periodo periodo(LocalDate desde, LocalDate hasta) {
        LocalDate h = hasta != null ? hasta : Fechas.hoy().minusDays(1);
        LocalDate d = desde != null ? desde : h.minusDays(diasBase() - 1L);
        if (d.isAfter(h)) {
            throw ErrorNegocio.validacion("baseDesde", "El período base no puede empezar después de terminar");
        }
        if (h.isAfter(Fechas.hoy())) {
            throw ErrorNegocio.validacion("baseHasta", "El período base no puede terminar en el futuro");
        }
        long dias = ChronoUnit.DAYS.between(d, h) + 1;
        if (dias > MAX_DIAS_BASE) {
            throw ErrorNegocio.validacion("baseDesde", "El período base no puede pasar de 366 días");
        }
        return new Periodo(d, h, (int) dias);
    }
}
