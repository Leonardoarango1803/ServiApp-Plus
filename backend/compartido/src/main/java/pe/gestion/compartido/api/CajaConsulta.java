package pe.gestion.compartido.api;

import java.util.UUID;

/** Consultas de caja que necesitan otros módulos. */
public interface CajaConsulta {

    /** Sesiones de caja abiertas en la sede. */
    long sesionesAbiertas(UUID sedeId);
}
