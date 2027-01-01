package pe.gestion.inventario.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public final class RepositoriosInventario {

    private RepositoriosInventario() {}

    public interface StockRepositorio extends JpaRepository<Stock, UUID> {
        @Query("select count(s) > 0 from Stock s where s.almacenId in ?1 and s.cantidad <> 0")
        boolean conStock(java.util.Collection<UUID> almacenIds);

        @Query("select s from Stock s where s.productoId = ?1 and s.almacenId = ?2 and s.ubicacionId is null")
        Optional<Stock> sinUbicacion(UUID productoId, UUID almacenId);

        @Query("select s from Stock s where s.productoId = ?1 and s.almacenId = ?2 and s.ubicacionId = ?3")
        Optional<Stock> conUbicacion(UUID productoId, UUID almacenId, UUID ubicacionId);

        @Query("select coalesce(sum(s.cantidad), 0) from Stock s where s.productoId = ?1 and s.almacenId = ?2")
        BigDecimal totalEnAlmacen(UUID productoId, UUID almacenId);

        @Query("select coalesce(sum(s.cantidad), 0) from Stock s where s.productoId = ?1")
        BigDecimal total(UUID productoId);

        List<Stock> findByProductoId(UUID productoId);

        /** Filas con stock de un almacén: (ubicacionId o nulo, productoId, cantidad). */
        @Query("select s.ubicacionId, s.productoId, s.cantidad from Stock s where s.almacenId = ?1 and s.cantidad <> 0")
        List<Object[]> filasDeAlmacen(UUID almacenId);

        @Query("select s.productoId, sum(s.cantidad) from Stock s where s.productoId in ?1 group by s.productoId")
        List<Object[]> totales(Collection<UUID> productos);

        List<Stock> findByProductoIdIn(Collection<UUID> productos);

        /** Stock sin ubicación en un almacén: (productoId, cantidad). */
        @Query("select s.productoId, s.cantidad from Stock s where s.productoId in ?1 and s.almacenId = ?2 "
                + "and s.ubicacionId is null")
        List<Object[]> sinUbicacionDe(Collection<UUID> productos, UUID almacenId);

        @Query("select s.productoId, sum(s.cantidad) from Stock s where s.productoId in ?1 and s.almacenId in ?2 group by s.productoId")
        List<Object[]> totalesEnAlmacenes(Collection<UUID> productos, Collection<UUID> almacenes);

        /** Lo que se puede vender de cada producto en los almacenes: el stock sin ubicación. */
        @Query("select s.productoId, sum(s.cantidad) from Stock s where s.productoId in ?1 and s.almacenId in ?2 "
                + "and s.ubicacionId is null group by s.productoId")
        List<Object[]> sinUbicacionEnAlmacenes(Collection<UUID> productos, Collection<UUID> almacenes);
    }

    public interface MovimientoRepositorio extends JpaRepository<Movimiento, UUID> {
        Optional<Movimiento> findByIdempotencia(String idempotencia);

        /**
         * Bloquea la fila del movimiento y devuelve si ya está revertido, leído de la base y no de la entidad en memoria
         * (cambio cuadrar-stock-al-revertir-y-mudar). Vacío si no existe.
         */
        @Query(value = "select revertido from movimiento where id = ?1 for update", nativeQuery = true)
        Optional<Boolean> revertidoBloqueado(UUID id);

        @Query("select m from Movimiento m where m.fecha between ?1 and ?2 order by m.fecha desc, m.creadoEn desc")
        List<Movimiento> entre(LocalDate desde, LocalDate hasta);
    }

    public interface KardexRepositorio extends JpaRepository<Kardex, Long> {
        List<Kardex> findByMovimientoIdOrderByIdAsc(UUID movimientoId);

        @Query("select distinct k.almacenId from Kardex k where k.movimientoId = ?1")
        List<UUID> almacenesDe(UUID movimientoId);

        @Query("select k from Kardex k where k.productoId = ?1 and k.fecha between ?2 and ?3 order by k.id asc")
        List<Kardex> deProducto(UUID productoId, LocalDate desde, LocalDate hasta);

        @Query("""
                select k from Kardex k where k.productoId = ?1 and k.almacenId = ?2
                and k.fecha between ?3 and ?4 order by k.id asc""")
        List<Kardex> deProductoEnAlmacen(UUID productoId, UUID almacenId, LocalDate desde, LocalDate hasta);

        /** Último costo unitario de compra (ingreso por COMPRA o INVENTARIO_INICIAL no revertido) por producto. */
        @Query(value = """
                select distinct on (k.producto_id) k.producto_id, k.costo_unitario
                  from kardex k join movimiento m on m.id = k.movimiento_id
                 where k.producto_id in (?1) and k.cantidad > 0 and k.costo_unitario is not null
                   and m.tipo = 'INGRESO' and m.motivo in ('COMPRA', 'INVENTARIO_INICIAL') and not m.revertido
                 order by k.producto_id, k.id desc""", nativeQuery = true)
        List<Object[]> ultimosCostos(Collection<UUID> productoIds);

        /** Costo total de las salidas (cantidad negativa) por movimiento y producto. */
        @Query(value = """
                select k.movimiento_id, k.producto_id, sum(-k.cantidad * coalesce(k.costo_unitario, 0))
                  from kardex k
                 where k.movimiento_id in (?1) and k.cantidad < 0
                 group by k.movimiento_id, k.producto_id""", nativeQuery = true)
        List<Object[]> costosDeSalida(Collection<UUID> movimientoIds);
    }

    public interface ReservaStockRepositorio extends JpaRepository<ReservaStock, UUID> {
        List<ReservaStock> findByReferencia(String referencia);

        @org.springframework.data.jpa.repository.Modifying
        @Query("delete from ReservaStock r where r.referencia = ?1")
        int borrarPorReferencia(String referencia);

        @org.springframework.data.jpa.repository.Modifying
        @Query("delete from ReservaStock r where r.venceEn <= ?1")
        int borrarVencidas(java.time.OffsetDateTime ahora);

        @Query("""
                select r.productoId, sum(r.cantidad) from ReservaStock r
                where r.almacenId = ?1 and r.productoId in ?2 and r.venceEn > ?3
                group by r.productoId""")
        List<Object[]> vigentes(UUID almacenId, Collection<UUID> productoIds, java.time.OffsetDateTime ahora);
    }

    public interface TrasladoRepositorio extends JpaRepository<Traslados.Traslado, UUID> {
        @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
        @Query("select t from Traslado t where t.id = ?1")
        Optional<Traslados.Traslado> bloquear(UUID id);

        @Query("""
                select t from Traslado t
                 where (?1 = true or t.sedeOrigenId in ?2 or t.sedeDestinoId in ?2)
                   and (?3 is null or t.estado = ?3)
                   and (cast(?4 as date) is null or t.fechaDespacho >= ?4)
                   and (cast(?5 as date) is null or t.fechaDespacho <= ?5)
                 order by t.despachadoEn desc""")
        List<Traslados.Traslado> buscar(boolean todas, Collection<UUID> sedes, String estado, LocalDate desde,
                                         LocalDate hasta);

        @Query("select count(t) from Traslado t where t.estado = 'EN_TRANSITO' and (t.sedeOrigenId = ?1 or t.sedeDestinoId = ?1)")
        long pendientesDeSede(UUID sedeId);

        @Query("select count(t) from Traslado t where t.estado = 'EN_TRANSITO' and t.almacenOrigenId = ?1")
        long enCaminoDesde(UUID almacenId);
    }

    public interface TrasladoLineaRepositorio extends JpaRepository<Traslados.Linea, UUID> {
        List<Traslados.Linea> findByTrasladoIdOrderByOrdenAsc(UUID trasladoId);

        List<Traslados.Linea> findByTrasladoIdIn(Collection<UUID> trasladoIds);

        /** Líneas en tránsito de los productos: [traslado, línea]. */
        @Query("""
                select t, l from Traslado t, TrasladoLinea l
                 where l.trasladoId = t.id and t.estado = 'EN_TRANSITO' and l.productoId in ?1""")
        List<Object[]> enTransito(Collection<UUID> productoIds);

        /** Líneas recibidas con diferencia: [traslado, línea]. */
        @Query("""
                select t, l from Traslado t, TrasladoLinea l
                 where l.trasladoId = t.id and t.estado = 'RECIBIDO_CON_DIFERENCIAS'
                   and l.cantidadRecibida < l.cantidadEnviada
                   and t.fechaRecepcion between ?1 and ?2
                 order by t.fechaRecepcion, t.numero, l.orden""")
        List<Object[]> diferencias(LocalDate desde, LocalDate hasta);
    }

    public interface SolicitudTrasladoRepositorio extends JpaRepository<Traslados.Solicitud, UUID> {
        @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
        @Query("select s from SolicitudTraslado s where s.id = ?1")
        Optional<Traslados.Solicitud> bloquear(UUID id);

        @Query("""
                select s from SolicitudTraslado s
                 where (?1 = true or s.sedeOrigenId in ?2 or s.sedeSolicitanteId in ?2)
                   and (?3 is null or s.estado = ?3)
                 order by s.creadoEn desc""")
        List<Traslados.Solicitud> buscar(boolean todas, Collection<UUID> sedes, String estado);
    }

    public interface SolicitudTrasladoLineaRepositorio extends JpaRepository<Traslados.SolicitudLinea, UUID> {
        List<Traslados.SolicitudLinea> findBySolicitudIdOrderByOrdenAsc(UUID solicitudId);
    }
}
