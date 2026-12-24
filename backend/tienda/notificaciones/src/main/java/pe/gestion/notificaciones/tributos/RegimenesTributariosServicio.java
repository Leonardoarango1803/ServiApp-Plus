package pe.gestion.notificaciones.tributos;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Optional;
import java.util.TreeMap;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.RegimenesTributarios;
import pe.gestion.notificaciones.datos.RepositoriosNotificaciones.RegimenRepositorio;

/** Régimen vigente de la empresa actual en una fecha, desde el historial de regímenes vigentes. */
@Component
class RegimenesTributariosServicio implements RegimenesTributarios {

    private final RegimenRepositorio regimenes;

    RegimenesTributariosServicio(RegimenRepositorio regimenes) {
        this.regimenes = regimenes;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<String> vigente(LocalDate fecha) {
        TreeMap<YearMonth, String> mapa = new TreeMap<>();
        regimenes.findByEstadoOrderByDesdeAsc("VIGENTE")
                .forEach(r -> mapa.put(YearMonth.from(r.getDesde()), r.getRegimen()));
        return Optional.ofNullable(CalendarioTributario.regimenEn(mapa, YearMonth.from(fecha)));
    }
}
