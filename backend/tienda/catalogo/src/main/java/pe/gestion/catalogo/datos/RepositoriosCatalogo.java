package pe.gestion.catalogo.datos;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public final class RepositoriosCatalogo {

    private RepositoriosCatalogo() {}

    public interface ProductoRepositorio extends JpaRepository<Producto, UUID>, JpaSpecificationExecutor<Producto> {
        Optional<Producto> findByCodigo(String codigo);

        boolean existsByCodigo(String codigo);

        boolean existsByUnidad(String unidad);

        @Query("select p from Producto p join p.codigosBarras c where c = ?1")
        Optional<Producto> porCodigoBarras(String codigoBarras);

        @Query("select p from Producto p where p.activo = true and p.stockMinimo > 0")
        List<Producto> conStockMinimo();

        /** Bloquea el producto hasta el fin de la transacción: ordena las subidas de fotos del mismo producto. */
        @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
        @Query("select p.id from Producto p where p.id = ?1")
        Optional<UUID> bloquear(UUID id);

        List<Producto> findByActivoTrueOrderByNombreAsc();

        List<Producto> findByModeloIdOrderByCodigoAsc(UUID modeloId);

        List<Producto> findByModeloIdInAndActivoTrueOrderByCodigoAsc(Collection<UUID> modelos);

        List<Producto> findByModeloIdInOrderByCodigoAsc(Collection<UUID> modelos);

        @Query("select p.id from Producto p where p.sinPrecio = true")
        List<UUID> marcadosSinPrecio();

        long countByModeloId(UUID modeloId);

        @Query(value = "select count(*) > 0 from producto_atributo where valor_id = ?1", nativeQuery = true)
        boolean valorEnUso(UUID valorId);

        @Query(value = "select producto_id from producto_atributo where valor_id = ?1", nativeQuery = true)
        List<UUID> conValor(UUID valorId);
    }

    public interface AtributoRepositorio extends JpaRepository<Atributo, UUID> {
        Optional<Atributo> findByCodigo(String codigo);

        boolean existsByCodigo(String codigo);

        List<Atributo> findAllByOrderByOrdenAscNombreAsc();
    }

    public interface AtributoValorRepositorio extends JpaRepository<AtributoValor, UUID> {
        List<AtributoValor> findByAtributoIdOrderByOrdenAscNombreAsc(UUID atributoId);

        Optional<AtributoValor> findByAtributoIdAndCodigo(UUID atributoId, String codigo);

        boolean existsByAtributoIdAndCodigo(UUID atributoId, String codigo);

        long countByAtributoId(UUID atributoId);

        @Query("select coalesce(max(v.orden), 0) from AtributoValor v where v.atributoId = ?1")
        int ultimoOrden(UUID atributoId);
    }

    public interface ModeloRepositorio extends JpaRepository<Modelo, UUID> {
        boolean existsByCodigo(String codigo);

        Optional<Modelo> findByCodigo(String codigo);

        List<Modelo> findAllByOrderByNombreAsc();

        List<Modelo> findByIdIn(Collection<UUID> ids);
    }

    public interface PrecioHistorialRepositorio extends JpaRepository<PrecioHistorial, UUID> {
        List<PrecioHistorial> findByProductoIdOrderByRegistradoEnDesc(UUID productoId);

        List<PrecioHistorial> findByProductoIdAndSedeIdOrderByRegistradoEnDesc(UUID productoId, UUID sedeId);
    }

    public interface CategoriaRepositorio extends JpaRepository<Categoria, UUID> {
        boolean existsByPadreId(UUID padreId);
    }

    public interface PresentacionRepositorio extends JpaRepository<Presentacion, UUID> {
        List<Presentacion> findByProductoIdOrderByFactorAsc(UUID productoId);

        boolean existsByProductoIdAndNombreIgnoreCase(UUID productoId, String nombre);
    }

    public interface ProductoFotoRepositorio extends JpaRepository<ProductoFoto, UUID> {
        List<ProductoFoto> findByProductoIdOrderByOrdenAsc(UUID productoId);

        List<ProductoFoto> findByProductoIdInOrderByOrdenAsc(java.util.Collection<UUID> productoIds);

        long countByProductoId(UUID productoId);
    }
}
