package pe.gestion.plataforma.control;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Repositorios del backoffice: suscripciones, pagos, historial, notas, implementación y soporte. */
public final class RepositoriosBackoffice {

    private RepositoriosBackoffice() {}

    public interface PeriodoRepositorio extends JpaRepository<PeriodoSuscripcion, UUID> {
        @Query("select p from PeriodoSuscripcion p where p.empresaId = ?1 and p.anulado = false "
                + "order by p.desde, p.creadoEn")
        List<PeriodoSuscripcion> vigentesDe(UUID empresaId);

        Optional<PeriodoSuscripcion> findByPagoId(UUID pagoId);

        @Query("select distinct p.empresaId from PeriodoSuscripcion p where p.anulado = false and p.desde = ?1")
        List<UUID> empresasQueEmpiezan(LocalDate dia);

        @Query("select coalesce(sum(p.dias), 0) from PeriodoSuscripcion p where p.empresaId = ?1 "
                + "and p.anulado = false and p.origen = 'EXTENSION'")
        long diasExtendidos(UUID empresaId);
    }

    public interface SuscripcionRepositorio extends JpaRepository<Suscripcion, UUID> {
    }

    public interface PagoRepositorio extends JpaRepository<PagoSuscripcion, UUID> {
        List<PagoSuscripcion> findByEmpresaIdOrderByCreadoEnDesc(UUID empresaId);

        @Query("select p from PagoSuscripcion p where p.fecha between ?1 and ?2 "
                + "and (?3 is null or p.medio = ?3) and (?4 is null or p.planId = ?4) order by p.fecha, p.creadoEn")
        List<PagoSuscripcion> enRango(LocalDate desde, LocalDate hasta, String medio, UUID planId);
    }

    public interface EventoRepositorio extends JpaRepository<EmpresaEvento, UUID> {
        @Query("select e from EmpresaEvento e where e.empresaId = ?1 order by e.fecha desc, e.id")
        Page<EmpresaEvento> de(UUID empresaId, Pageable pagina);

        @Query("select e from EmpresaEvento e where e.empresaId = ?1 and e.tipo in ?2 order by e.fecha desc, e.id")
        Page<EmpresaEvento> deTipos(UUID empresaId, java.util.Collection<String> tipos, Pageable pagina);
    }

    public interface NotaRepositorio extends JpaRepository<EmpresaNota, UUID> {
        List<EmpresaNota> findByEmpresaIdOrderByCreadoEnDesc(UUID empresaId);
    }

    public interface ImplementacionRepositorio extends JpaRepository<Implementacion, UUID> {
        @Query("select i.empresaId from Implementacion i, Empresa e where e.id = i.empresaId "
                + "and i.estado = 'EN_CURSO' and e.estado = pe.gestion.plataforma.control.Empresa.Estado.ACTIVA")
        List<UUID> enCursoActivas();
    }

    public interface PasoRepositorio extends JpaRepository<ImplementacionPaso, ImplementacionPaso.Clave> {
        List<ImplementacionPaso> findByEmpresaId(UUID empresaId);
    }

    public interface AccesoRepositorio extends JpaRepository<AccesoSoporte, UUID> {
        List<AccesoSoporte> findByEmpresaIdOrderByInicioDesc(UUID empresaId);

        List<AccesoSoporte> findByEmpresaIdAndOperadorIdAndCerradoEnIsNull(UUID empresaId, UUID operadorId);

        List<AccesoSoporte> findByOperadorIdAndCerradoEnIsNull(UUID operadorId);
    }

    public interface RegistroSoporteRepositorio extends JpaRepository<AccesoSoporteRegistro, UUID> {
        List<AccesoSoporteRegistro> findByAccesoIdOrderByFecha(UUID accesoId);

        long countByAccesoId(UUID accesoId);
    }
}
