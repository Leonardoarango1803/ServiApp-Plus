package pe.gestion.plataforma.datos;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Registro de auditoría de la empresa en curso. Solo se inserta y se consulta. */
public interface RegistroAuditoriaRepositorio extends JpaRepository<RegistroAuditoriaFila, UUID>,
        JpaSpecificationExecutor<RegistroAuditoriaFila> {
}
