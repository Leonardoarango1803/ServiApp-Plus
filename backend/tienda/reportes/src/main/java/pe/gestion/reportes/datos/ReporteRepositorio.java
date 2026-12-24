package pe.gestion.reportes.datos;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ReporteRepositorio extends JpaRepository<Reporte, UUID> {

    List<Reporte> findAllByOrderByNombreAsc();

    @Query("select r from Reporte r where lower(r.nombre) = lower(?1)")
    Optional<Reporte> conNombre(String nombre);
}
