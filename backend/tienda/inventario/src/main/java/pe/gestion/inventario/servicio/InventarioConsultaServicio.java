package pe.gestion.inventario.servicio;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.almacenes.AlmacenesApi;
import pe.gestion.compartido.api.InventarioConsulta;
import pe.gestion.inventario.datos.RepositoriosInventario.StockRepositorio;

@Service
class InventarioConsultaServicio implements InventarioConsulta, pe.gestion.compartido.api.InventarioResumen {

    private final AlmacenesApi almacenes;
    private final StockRepositorio stock;
    private final pe.gestion.inventario.datos.RepositoriosInventario.TrasladoRepositorio traslados;

    InventarioConsultaServicio(AlmacenesApi almacenes, StockRepositorio stock,
                               pe.gestion.inventario.datos.RepositoriosInventario.TrasladoRepositorio traslados) {
        this.almacenes = almacenes;
        this.stock = stock;
        this.traslados = traslados;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean stockEnSede(UUID sedeId) {
        List<UUID> ids = almacenes.todosDeSede(sedeId);
        return !ids.isEmpty() && stock.conStock(ids);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean stockEnAlmacen(UUID almacenId) {
        return stock.conStock(List.of(almacenId));
    }

    @Override
    @Transactional(readOnly = true)
    public long trasladosPendientes(UUID sedeId) {
        return traslados.pendientesDeSede(sedeId);
    }

    @Override
    @Transactional(readOnly = true)
    public long trasladosEnCaminoDesde(UUID almacenId) {
        return traslados.enCaminoDesde(almacenId);
    }

    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager em;

    @Override
    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public java.util.Map<UUID, java.math.BigDecimal> valorStock() {
        java.util.Map<UUID, java.math.BigDecimal> r = new java.util.HashMap<>();
        List<Object[]> filas = em.createNativeQuery("""
                select a.sede_id, sum(s.cantidad * coalesce(p.costo, 0))
                  from stock s join almacen a on a.id = s.almacen_id join producto p on p.id = s.producto_id
                 group by a.sede_id""").getResultList();
        for (Object[] f : filas) {
            r.put((UUID) f[0], ((java.math.BigDecimal) f[1]).setScale(2, java.math.RoundingMode.HALF_UP));
        }
        return r;
    }

    @Override
    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public java.util.Map<UUID, TrasladosSede> traslados(java.time.LocalDate desde, java.time.LocalDate hasta) {
        java.util.Map<UUID, TrasladosSede> r = new java.util.HashMap<>();
        java.math.BigDecimal cero = java.math.BigDecimal.ZERO;
        List<Object[]> enviados = em.createNativeQuery("""
                select t.sede_origen_id, sum(l.cantidad_enviada), sum(l.cantidad_enviada * l.costo_unitario)
                  from traslado t join traslado_linea l on l.traslado_id = t.id
                 where t.estado <> 'ANULADO' and t.fecha_despacho between :desde and :hasta
                 group by t.sede_origen_id""").setParameter("desde", desde).setParameter("hasta", hasta)
                .getResultList();
        for (Object[] f : enviados) {
            r.merge((UUID) f[0], new TrasladosSede((java.math.BigDecimal) f[1], dinero(f[2]), cero, cero, cero, cero),
                    TrasladosSede::mas);
        }
        List<Object[]> recibidos = em.createNativeQuery("""
                select t.sede_destino_id, sum(l.cantidad_recibida), sum(l.cantidad_recibida * l.costo_unitario),
                       sum(l.cantidad_enviada - l.cantidad_recibida),
                       sum((l.cantidad_enviada - l.cantidad_recibida) * l.costo_unitario)
                  from traslado t join traslado_linea l on l.traslado_id = t.id
                 where t.estado in ('RECIBIDO', 'RECIBIDO_CON_DIFERENCIAS')
                   and t.fecha_recepcion between :desde and :hasta
                 group by t.sede_destino_id""").setParameter("desde", desde).setParameter("hasta", hasta)
                .getResultList();
        for (Object[] f : recibidos) {
            r.merge((UUID) f[0], new TrasladosSede(cero, cero, (java.math.BigDecimal) f[1], dinero(f[2]),
                    (java.math.BigDecimal) f[3], dinero(f[4])), TrasladosSede::mas);
        }
        return r;
    }

    @Override
    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public java.util.Map<UUID, java.math.BigDecimal> costoMovimientos(java.util.Collection<UUID> movimientoIds) {
        java.util.Map<UUID, java.math.BigDecimal> r = new java.util.HashMap<>();
        if (movimientoIds == null || movimientoIds.isEmpty()) {
            return r;
        }
        List<Object[]> filas = em.createNativeQuery("""
                select movimiento_id, sum(-cantidad * coalesce(costo_unitario, 0)) from kardex
                 where movimiento_id in (:ids) group by movimiento_id""").setParameter("ids", movimientoIds)
                .getResultList();
        for (Object[] f : filas) {
            r.put((UUID) f[0], (java.math.BigDecimal) f[1]);
        }
        return r;
    }

    private static java.math.BigDecimal dinero(Object valor) {
        return valor == null ? java.math.BigDecimal.ZERO
                : ((java.math.BigDecimal) valor).setScale(2, java.math.RoundingMode.HALF_UP);
    }
}
