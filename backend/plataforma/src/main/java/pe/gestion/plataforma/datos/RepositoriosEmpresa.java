package pe.gestion.plataforma.datos;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Repositorios de plataforma en la base de cada empresa. */
public final class RepositoriosEmpresa {

    private RepositoriosEmpresa() {}

    public interface ModuloEmpresaRepositorio extends JpaRepository<ModuloEmpresa, String> {
    }

    public interface MarcaEmpresaRepositorio extends JpaRepository<MarcaEmpresa, Short> {
        /** La única fila, bloqueada hasta el fin de la transacción: dos cambios a la vez van uno tras otro. */
        @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
        @Query("select m from MarcaEmpresa m")
        MarcaEmpresa paraCambiar();
    }

    public interface SedeRepositorio extends JpaRepository<Sede, UUID> {
        Optional<Sede> findByPrincipalTrue();

        boolean existsByCodigo(String codigo);

        long countByActivoTrue();

        List<Sede> findByActivoTrueOrderByCodigo();

        @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
        @Query("select s from Sede s where s.id = ?1")
        Optional<Sede> bloquear(UUID id);

        /** Bloqueo compartido de la sede; devuelve si está activa, leído de la base. Vacío si no existe. */
        @Query(value = "select activo from sede where id = ?1 for share", nativeQuery = true)
        Optional<Boolean> activaFijada(UUID id);
    }

    public interface UsuarioSedeRepositorio extends JpaRepository<UsuarioSede, UsuarioSede.Clave> {
        List<UsuarioSede> findByUsuarioId(UUID usuarioId);

        List<UsuarioSede> findBySedeId(UUID sedeId);

        boolean existsByUsuarioId(UUID usuarioId);

        /** Vacía la sesión al terminar: las asignaciones leídas antes no deben chocar con las que se guardan después. */
        @org.springframework.data.jpa.repository.Modifying(flushAutomatically = true, clearAutomatically = true)
        @Query("delete from UsuarioSede u where u.usuarioId = ?1")
        void borrarDeUsuario(UUID usuarioId);
    }

    public interface ParametroRepositorio extends JpaRepository<Parametro, UUID> {
        @Query("select p from Parametro p where p.codigo = ?1 and p.sedeId is null")
        Optional<Parametro> deEmpresa(String codigo);

        @Query("select p from Parametro p where p.codigo = ?1 and p.sedeId = ?2")
        Optional<Parametro> deSede(String codigo, UUID sedeId);

        List<Parametro> findByCodigo(String codigo);
    }

    public interface ParametroHistorialRepositorio extends JpaRepository<ParametroHistorial, UUID> {
        List<ParametroHistorial> findByCodigoOrderByFechaAsc(String codigo);
    }

    public interface ListaValorItemRepositorio extends JpaRepository<ListaValorItem, UUID> {
        Optional<ListaValorItem> findByListaAndCodigo(String lista, String codigo);

        List<ListaValorItem> findByListaOrderByOrdenAscNombreAsc(String lista);
    }
}
