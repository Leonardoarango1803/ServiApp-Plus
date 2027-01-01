package pe.gestion.simuladores.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Component;

import pe.gestion.inventario.InventarioApi;
import pe.gestion.ventas.VentasApi;
import pe.gestion.ventas.VentasApi.LineaVendida;

/** Líneas vendidas con el costo de su salida del kárdex. */
@Component
public class HistorialVentas {

    /** {@code costo} nulo = la línea no tiene costo (cambio margen-ventas-sin-costo, D1). */
    public record LineaCosteada(LineaVendida linea, BigDecimal costo) {}

    private final VentasApi ventas;
    private final InventarioApi inventario;

    HistorialVentas(VentasApi ventas, InventarioApi inventario) {
        this.ventas = ventas;
        this.inventario = inventario;
    }

    /**
     * Líneas de las ventas no anuladas del rango. El costo del producto en el movimiento de la venta se reparte entre
     * sus líneas de esa venta según la cantidad. Una línea sin movimiento, o cuyo producto salió con costo 0, queda
     * con el costo vacío.
     */
    public List<LineaCosteada> lineas(LocalDate desde, LocalDate hasta, UUID sedeId, Collection<UUID> productoIds) {
        List<LineaVendida> lineas = ventas.lineasVendidas(desde, hasta, sedeId, productoIds);
        Map<UUID, Map<UUID, BigDecimal>> costos = inventario.costosDeSalida(lineas.stream()
                .map(LineaVendida::movimientoId).filter(Objects::nonNull).toList());
        Map<String, BigDecimal> cantidades = new HashMap<>();
        lineas.forEach(l -> cantidades.merge(l.ventaId() + "/" + l.productoId(), l.cantidad(), BigDecimal::add));
        List<LineaCosteada> resultado = new ArrayList<>();
        for (LineaVendida l : lineas) {
            BigDecimal costoMovimiento = l.movimientoId() == null ? null
                    : costos.getOrDefault(l.movimientoId(), Map.of()).get(l.productoId());
            BigDecimal costo = null;
            if (costoMovimiento != null && costoMovimiento.signum() != 0) {
                BigDecimal total = cantidades.get(l.ventaId() + "/" + l.productoId());
                costo = costoMovimiento.multiply(l.cantidad()).divide(total, 4, RoundingMode.HALF_UP);
                if (costo.signum() == 0) costo = null;
            }
            resultado.add(new LineaCosteada(l, costo));
        }
        return resultado;
    }
}
