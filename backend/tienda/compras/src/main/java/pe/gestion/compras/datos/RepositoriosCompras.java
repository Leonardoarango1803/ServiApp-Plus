package pe.gestion.compras.datos;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repositorios del módulo de compras. */
public final class RepositoriosCompras {

    private RepositoriosCompras() {}

    public interface ProveedorRepositorio extends JpaRepository<Proveedor, UUID> {
        @Query("""
                select p from Proveedor p
                 where (:activo is null or p.activo = :activo)
                   and (:texto is null or lower(p.nombre) like :texto or p.numeroDocumento like :texto
                        or p.telefono like :texto or p.whatsapp like :texto)
                 order by lower(p.nombre)""")
        Page<Proveedor> buscar(@Param("texto") String texto, @Param("activo") Boolean activo, Pageable pagina);

        @Query("select count(p) > 0 from Proveedor p where p.activo = true and lower(p.nombre) = lower(:nombre) and p.id <> :id")
        boolean nombreEnUso(@Param("nombre") String nombre, @Param("id") UUID id);

        @Query("select count(p) > 0 from Proveedor p where p.activo = true and p.numeroDocumento = :numero and p.id <> :id")
        boolean documentoEnUso(@Param("numero") String numero, @Param("id") UUID id);
    }

    public interface PedidoRepositorio extends JpaRepository<PedidoCompra, UUID> {
        Optional<PedidoCompra> findBySedeIdAndEstado(UUID sedeId, String estado);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select p from PedidoCompra p where p.id = :id")
        Optional<PedidoCompra> bloquear(@Param("id") UUID id);

        @Query("""
                select p from PedidoCompra p
                 where p.sedeId = :sede and p.estado <> 'ABIERTA'
                   and (:estado is null or p.estado = :estado)
                   and (cast(:desde as date) is null or p.fecha >= :desde)
                   and (cast(:hasta as date) is null or p.fecha <= :hasta)
                 order by p.fecha desc, p.numero desc""")
        Page<PedidoCompra> consultar(@Param("sede") UUID sede, @Param("estado") String estado,
                                     @Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta, Pageable pagina);
    }

    public interface PedidoLineaRepositorio extends JpaRepository<PedidoLinea, UUID> {
        List<PedidoLinea> findByPedidoIdOrderByOrdenAsc(UUID pedidoId);

        List<PedidoLinea> findByPedidoIdInOrderByOrdenAsc(Collection<UUID> pedidos);

        List<PedidoLinea> findByRaizLineaIdOrderByAnotadoEnAsc(UUID raiz);

        @Query("select coalesce(max(l.orden), 0) from PedidoLinea l where l.pedidoId = :pedido")
        int ultimoOrden(@Param("pedido") UUID pedido);

        @Query("select count(l) from PedidoLinea l where l.raizLineaId = :raiz and l.pedidoId in "
                + "(select p.id from PedidoCompra p where p.estado not in ('ABIERTA', 'ANULADO'))")
        long vecesEnPedidos(@Param("raiz") UUID raiz);

        boolean existsByMotivoNoCompra(String motivo);

        @Query("""
                select l from PedidoLinea l, PedidoCompra p
                 where p.id = l.pedidoId and p.sedeId = :sede and l.decision = 'DESISTIR'
                   and l.decididoEn >= :desde and l.decididoEn < :hasta
                 order by l.decididoEn""")
        List<PedidoLinea> desistidos(@Param("sede") UUID sede, @Param("desde") java.time.OffsetDateTime desde,
                                     @Param("hasta") java.time.OffsetDateTime hasta);

        @Query(value = "select exists (select 1 from pedido_linea where tallas @> cast(:valor as jsonb))", nativeQuery = true)
        boolean tallaEnUso(@Param("valor") String valorJson);

        @Query(value = "select exists (select 1 from pedido_linea where colores @> cast(:valor as jsonb))", nativeQuery = true)
        boolean colorEnUso(@Param("valor") String valorJson);
    }

    public interface CompraRepositorio extends JpaRepository<Compra, UUID> {
        Optional<Compra> findByIdempotencia(String clave);

        List<Compra> findByRecepcionId(UUID recepcionId);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select c from Compra c where c.id = :id")
        Optional<Compra> bloquear(@Param("id") UUID id);

        @Query("""
                select c from Compra c
                 where (:todas = true or c.sedeId in :sedes)
                   and (:proveedor is null or c.proveedorId = :proveedor)
                   and (:estado is null or c.estado = :estado)
                   and (cast(:desde as date) is null or c.fecha >= :desde)
                   and (cast(:hasta as date) is null or c.fecha <= :hasta)
                 order by c.fecha desc, c.creadoEn desc""")
        List<Compra> consultar(@Param("todas") boolean todas, @Param("sedes") java.util.Collection<UUID> sedes,
                               @Param("proveedor") UUID proveedor,
                               @Param("estado") String estado, @Param("desde") LocalDate desde,
                               @Param("hasta") LocalDate hasta);

        boolean existsByTipoComprobante(String tipo);

        @Query("""
                select count(c) > 0 from Compra c
                 where c.estado <> 'ANULADA' and c.proveedorId = :proveedor and c.tipoComprobante = :tipo
                   and coalesce(c.serie, '') = :serie and c.numero = :numero and c.id <> :id""")
        boolean comprobanteEnUso(@Param("proveedor") UUID proveedor, @Param("tipo") String tipo,
                                 @Param("serie") String serie, @Param("numero") String numero, @Param("id") UUID id);
    }

    public interface CompraLineaRepositorio extends JpaRepository<CompraLinea, UUID> {
        List<CompraLinea> findByCompraIdOrderByOrdenAsc(UUID compraId);

        List<CompraLinea> findByPedidoLineaId(UUID pedidoLineaId);

        @Query(value = """
                select l.producto_id, c.proveedor_id, c.fecha, l.costo_unitario, c.id
                  from compra_linea l join compra c on c.id = l.compra_id
                 where l.producto_id = :producto and c.estado <> 'ANULADA'
                   and (:todas = true or c.sede_id in (:sedes))
                 order by c.fecha desc, c.creado_en desc""", nativeQuery = true)
        List<Object[]> historialCostos(@Param("producto") UUID producto, @Param("todas") boolean todas,
                                       @Param("sedes") Collection<UUID> sedes);

        @Query(value = "select exists (select 1 from compra_linea where tallas @> cast(:valor as jsonb))", nativeQuery = true)
        boolean tallaEnUso(@Param("valor") String valorJson);

        @Query(value = "select exists (select 1 from compra_linea where colores @> cast(:valor as jsonb))", nativeQuery = true)
        boolean colorEnUso(@Param("valor") String valorJson);
    }

    public interface CompraPagoRepositorio extends JpaRepository<CompraPago, UUID> {
        List<CompraPago> findByCompraId(UUID compraId);
    }

    public interface RecepcionRepositorio extends JpaRepository<Recepcion, UUID> {
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select r from Recepcion r where r.id = :id")
        Optional<Recepcion> bloquear(@Param("id") UUID id);

        @Query("""
                select r from Recepcion r
                 where (:todas = true or r.sedeId in :sedes)
                   and (:porLlegar = false or r.estado in ('EN_CAMINO', 'EN_TERMINAL'))
                   and (:estado is null or r.estado = :estado)
                   and (cast(:desde as date) is null or r.fecha >= :desde)
                   and (cast(:hasta as date) is null or r.fecha <= :hasta)
                 order by r.fecha desc, r.numero desc""")
        Page<Recepcion> consultar(@Param("todas") boolean todas, @Param("sedes") java.util.Collection<UUID> sedes,
                                  @Param("estado") String estado,
                                  @Param("porLlegar") boolean porLlegar, @Param("desde") LocalDate desde,
                                  @Param("hasta") LocalDate hasta, Pageable pagina);

        boolean existsByAgencia(String agencia);
    }

    public interface RecepcionLineaRepositorio extends JpaRepository<RecepcionLinea, UUID> {
        List<RecepcionLinea> findByRecepcionIdOrderByOrdenAsc(UUID recepcionId);

        @Query("select coalesce(max(l.orden), 0) from RecepcionLinea l where l.recepcionId = :recepcion")
        int ultimoOrden(@Param("recepcion") UUID recepcion);

        @Modifying
        @Query("delete from RecepcionLinea l where l.recepcionId = :recepcion and l.compraLineaId in "
                + "(select cl.id from CompraLinea cl where cl.compraId = :compra)")
        int quitarCompra(@Param("recepcion") UUID recepcion, @Param("compra") UUID compra);
    }

    public interface RecepcionGastoRepositorio extends JpaRepository<RecepcionGasto, UUID> {
        List<RecepcionGasto> findByRecepcionIdOrderByCreadoEnAsc(UUID recepcionId);
    }

    public interface RecepcionEventoRepositorio extends JpaRepository<RecepcionEvento, UUID> {
        List<RecepcionEvento> findByRecepcionIdOrderByRegistradoEnAsc(UUID recepcionId);
    }

    public interface DocumentoPagarRepositorio extends JpaRepository<DocumentoPagar, UUID> {
        Optional<DocumentoPagar> findByCompraId(UUID compraId);

        List<DocumentoPagar> findByProveedorIdAndSedeIdAndEstadoOrderByVencimientoAscEmisionAscCreadoEnAsc(
                UUID proveedorId, UUID sedeId, String estado);

        List<DocumentoPagar> findByProveedorIdOrderByEmisionAscCreadoEnAsc(UUID proveedorId);

        List<DocumentoPagar> findBySedeIdAndEstado(UUID sedeId, String estado);

        List<DocumentoPagar> findByEstadoAndVencimientoLessThanEqualOrderByVencimientoAsc(String estado, LocalDate hasta);

        @Query("select coalesce(sum(d.saldo), 0) from DocumentoPagar d where d.proveedorId = :proveedor "
                + "and d.estado = 'PENDIENTE' and (:todas = true or d.sedeId in :sedes)")
        java.math.BigDecimal deuda(@Param("proveedor") UUID proveedor, @Param("todas") boolean todas,
                                   @Param("sedes") Collection<UUID> sedes);
    }

    public interface AbonoRepositorio extends JpaRepository<AbonoProveedor, UUID> {
        Optional<AbonoProveedor> findByIdempotencia(String clave);

        List<AbonoProveedor> findByProveedorIdOrderByFechaAscCreadoEnAsc(UUID proveedorId);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select a from AbonoProveedor a where a.id = :id")
        Optional<AbonoProveedor> bloquear(@Param("id") UUID id);
    }

    public interface AbonoAplicacionRepositorio extends JpaRepository<AbonoAplicacion, UUID> {
        List<AbonoAplicacion> findByAbonoId(UUID abonoId);

        List<AbonoAplicacion> findByDocumentoId(UUID documentoId);
    }

    public interface AdjuntoRepositorio extends JpaRepository<Adjunto, UUID> {
        List<Adjunto> findByEntidadAndEntidadIdOrderByCreadoEnAsc(String entidad, UUID entidadId);

        long countByEntidadAndEntidadId(String entidad, UUID entidadId);
    }

    public interface AdjuntoContenidoRepositorio extends JpaRepository<AdjuntoContenido, UUID> {
    }
}
