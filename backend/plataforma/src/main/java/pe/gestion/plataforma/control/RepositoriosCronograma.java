package pe.gestion.plataforma.control;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Repositorios del cronograma tributario (base de control). */
public final class RepositoriosCronograma {

    private RepositoriosCronograma() {}

    public interface VencimientoTributarioRepositorio extends JpaRepository<VencimientoTributario, UUID> {

        List<VencimientoTributario> findByTipoAndPeriodo(String tipo, String periodo);

        List<VencimientoTributario> findByTipoAndPeriodoIn(String tipo, Collection<String> periodos);

        @Query("select v from VencimientoTributario v where v.tipo = ?1 and v.grupo = ?2 "
                + "and v.periodo >= ?3 and v.periodo <= ?4")
        List<VencimientoTributario> deGrupo(String tipo, String grupo, String desde, String hasta);

        @Query("select v from VencimientoTributario v where v.periodo like ?1 order by v.tipo, v.periodo, v.grupo")
        List<VencimientoTributario> porPeriodo(String patron);
    }

    public interface CambioCronogramaRepositorio extends JpaRepository<CambioCronograma, UUID> {

        List<CambioCronograma> findByTipoAndPeriodoOrderByRegistradoEnAsc(String tipo, String periodo);
    }
}
