package pe.gestion.simuladores.datos;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface EscenarioRepositorio extends JpaRepository<EscenarioSimulacion, UUID> {
    List<EscenarioSimulacion> findAllByOrderByCreadoEnDesc();
}
