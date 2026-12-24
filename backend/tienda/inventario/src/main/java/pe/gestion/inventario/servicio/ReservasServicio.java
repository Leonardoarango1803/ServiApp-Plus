package pe.gestion.inventario.servicio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.inventario.InventarioApi.FaltanteReserva;
import pe.gestion.inventario.InventarioApi.LineaSalida;
import pe.gestion.inventario.datos.RepositoriosInventario.ReservaStockRepositorio;
import pe.gestion.inventario.datos.RepositoriosInventario.StockRepositorio;
import pe.gestion.inventario.datos.ReservaStock;

/**
 * Reservas de stock con vencimiento. El disponible es el stock del almacén menos las reservas vigentes. Reservar toma
 * el mismo bloqueo por producto que los movimientos, así dos reservas sobre el último stock no pasan las dos.
 */
@Service
class ReservasServicio {

    private final ReservaStockRepositorio reservas;
    private final StockRepositorio stock;
    private final MotorInventario motor;

    ReservasServicio(ReservaStockRepositorio reservas, StockRepositorio stock, MotorInventario motor) {
        this.reservas = reservas;
        this.stock = stock;
        this.motor = motor;
    }

    @Transactional(readOnly = true)
    Map<UUID, BigDecimal> disponibles(UUID almacenId, Collection<UUID> productoIds) {
        Map<UUID, BigDecimal> r = new HashMap<>();
        if (productoIds == null || productoIds.isEmpty()) return r;
        for (UUID p : productoIds) r.put(p, BigDecimal.ZERO);
        for (Object[] f : stock.totalesEnAlmacenes(productoIds, List.of(almacenId))) {
            r.put((UUID) f[0], (BigDecimal) f[1]);
        }
        for (Object[] f : reservas.vigentes(almacenId, productoIds, OffsetDateTime.now())) {
            r.merge((UUID) f[0], ((BigDecimal) f[1]).negate(), BigDecimal::add);
        }
        return r;
    }

    /** Líneas que no alcanzan con el disponible actual; vacía si todas alcanzan. */
    @Transactional(readOnly = true)
    List<FaltanteReserva> faltantes(UUID almacenId, List<LineaSalida> lineas) {
        Map<UUID, BigDecimal> pedido = agrupar(lineas);
        Map<UUID, BigDecimal> disp = disponibles(almacenId, pedido.keySet());
        List<FaltanteReserva> r = new ArrayList<>();
        pedido.forEach((p, c) -> {
            BigDecimal d = disp.getOrDefault(p, BigDecimal.ZERO).max(BigDecimal.ZERO);
            if (d.compareTo(c) < 0) r.add(new FaltanteReserva(p, c, d));
        });
        return r;
    }

    @Transactional
    void reservar(String referencia, UUID almacenId, List<LineaSalida> lineas, OffsetDateTime venceEn) {
        Map<UUID, BigDecimal> pedido = agrupar(lineas);
        motor.bloquear(pedido.keySet());
        reservas.borrarPorReferencia(referencia);
        reservas.flush();
        List<FaltanteReserva> faltan = faltantes(almacenId, lineas);
        if (!faltan.isEmpty()) {
            throw ErrorNegocio.regla("SIN_STOCK", "No hay stock suficiente para reservar el pedido")
                    .con("faltantes", faltan);
        }
        pedido.forEach((p, c) -> reservas.save(new ReservaStock(referencia, p, almacenId, c, venceEn)));
    }

    @Transactional
    void extender(String referencia, OffsetDateTime venceEn) {
        reservas.findByReferencia(referencia).forEach(r -> r.setVenceEn(venceEn));
    }

    @Transactional
    void liberar(String referencia) {
        reservas.borrarPorReferencia(referencia);
    }

    @Transactional
    int borrarVencidas() {
        return reservas.borrarVencidas(OffsetDateTime.now());
    }

    private static Map<UUID, BigDecimal> agrupar(List<LineaSalida> lineas) {
        Map<UUID, BigDecimal> r = new LinkedHashMap<>();
        for (LineaSalida l : lineas) {
            if (l.cantidad() == null || l.cantidad().signum() <= 0) {
                throw ErrorNegocio.validacion("cantidad", "La cantidad debe ser mayor que cero");
            }
            r.merge(l.productoId(), l.cantidad(), BigDecimal::add);
        }
        return r;
    }
}
