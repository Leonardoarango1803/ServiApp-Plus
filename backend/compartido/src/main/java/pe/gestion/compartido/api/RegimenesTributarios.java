package pe.gestion.compartido.api;

import java.time.LocalDate;
import java.util.Optional;

/** Régimen tributario de la empresa actual por período. Lo implementa notificaciones (tributos). */
public interface RegimenesTributarios {
    String NRUS = "NRUS";

    /** Régimen vigente en la fecha (NRUS, RER, RMT o GENERAL), o vacío si la empresa no lo configuró. */
    Optional<String> vigente(LocalDate fecha);
}
