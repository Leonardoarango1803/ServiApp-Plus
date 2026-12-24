package pe.gestion.tiendaweb.datos;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;
import pe.gestion.tiendaweb.datos.Pedidos.Evento;
import pe.gestion.tiendaweb.datos.Pedidos.Linea;
import pe.gestion.tiendaweb.datos.Pedidos.PedidoWeb;
import pe.gestion.tiendaweb.datos.Pedidos.Rechazo;
import pe.gestion.tiendaweb.datos.Pedidos.TelefonoBloqueado;
import pe.gestion.tiendaweb.datos.Tienda.Banner;
import pe.gestion.tiendaweb.datos.Tienda.ModeloPublicado;
import pe.gestion.tiendaweb.datos.Tienda.ProductoPublicado;
import pe.gestion.tiendaweb.datos.Tienda.Recojo;
import pe.gestion.tiendaweb.datos.Tienda.TiendaWeb;
import pe.gestion.tiendaweb.datos.Tienda.Zona;

public final class RepositoriosTienda {

    private RepositoriosTienda() {}

    public interface TiendaRepositorio extends JpaRepository<TiendaWeb, Short> {}

    public interface BannerRepositorio extends JpaRepository<Banner, UUID> {
        List<Banner> findAllByOrderByOrdenAsc();
    }

    public interface RecojoRepositorio extends JpaRepository<Recojo, UUID> {}

    public interface ZonaRepositorio extends JpaRepository<Zona, UUID> {
        List<Zona> findAllByOrderByNombreAsc();

        @Query("select z from TWZona z where lower(z.nombre) = lower(?1)")
        Optional<Zona> porNombre(String nombre);
    }

    public interface ProductoPublicadoRepositorio extends JpaRepository<ProductoPublicado, UUID> {
        List<ProductoPublicado> findByExcluidoFalse();

        List<ProductoPublicado> findByExcluidoTrue();
    }

    public interface ModeloPublicadoRepositorio extends JpaRepository<ModeloPublicado, UUID> {}

    public interface PedidoRepositorio extends JpaRepository<PedidoWeb, UUID>,
            org.springframework.data.jpa.repository.JpaSpecificationExecutor<PedidoWeb> {
        Optional<PedidoWeb> findByNumero(long numero);

        Optional<PedidoWeb> findByIdempotencia(String idempotencia);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select p from TWPedidoWeb p where p.id = ?1")
        Optional<PedidoWeb> bloquear(UUID id);

        long countByEstado(String estado);

        long countByEstadoAndSedeIdIn(String estado, Collection<UUID> sedes);

        long countByClienteTelefonoAndEstado(String telefono, String estado);

        long countByClienteTelefonoAndRegistradoEnAfter(String telefono, OffsetDateTime desde);

        @Query("select p.id from TWPedidoWeb p where p.estado = 'PENDIENTE' and p.registradoEn < ?1 order by p.registradoEn")
        List<UUID> pendientesAntesDe(OffsetDateTime limite);

        @Query("""
                select p.id from TWPedidoWeb p where p.estado in ('CONFIRMADO', 'LISTO', 'PAGADO') and p.conReserva = true
                and p.reservaVencida = false and p.reservaVenceEn < ?1 order by p.registradoEn""")
        List<UUID> conReservaVencida(OffsetDateTime ahora);

        @Query("""
                select p from TWPedidoWeb p where p.estado in ('PENDIENTE', 'PAGADO_SIN_STOCK')
                or (p.estado in ('CONFIRMADO', 'LISTO', 'PAGADO') and (p.reservaVencida = true
                    or coalesce(p.confirmadoEn, p.pagadoEn) < ?1))
                order by p.registradoEn""")
        List<PedidoWeb> porAtender(OffsetDateTime confirmadosAntesDe);

        /** Pedidos que siguen esperando el pago después de vencer su cobro: el cobro no los llevó a su estado. */
        @Query("select p.id from TWPedidoWeb p where p.estado = 'ESPERANDO_PAGO' and p.reservaVenceEn < ?1 order by p.registradoEn")
        List<UUID> esperandoPagoAntesDe(OffsetDateTime limite);
    }

    public interface LineaRepositorio extends JpaRepository<Linea, UUID> {
        List<Linea> findByPedidoIdOrderByOrdenAsc(UUID pedidoId);

        List<Linea> findByPedidoIdIn(Collection<UUID> pedidoIds);
    }

    public interface EventoRepositorio extends JpaRepository<Evento, UUID> {
        List<Evento> findByPedidoIdOrderByFechaAsc(UUID pedidoId);
    }

    public interface TelefonoBloqueadoRepositorio extends JpaRepository<TelefonoBloqueado, String> {
        List<TelefonoBloqueado> findAllByOrderByCreadoEnDesc();
    }

    public interface RechazoRepositorio extends JpaRepository<Rechazo, UUID> {
        @Query("select r.motivo, count(r) from TWRechazo r where r.fecha >= ?1 group by r.motivo order by r.motivo")
        List<Object[]> resumen(OffsetDateTime desde);

        @org.springframework.data.jpa.repository.Modifying
        @Query("delete from TWRechazo r where r.fecha < ?1")
        int borrarAntesDe(OffsetDateTime limite);
    }
}
