package pe.gestion.simuladores.calculo;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Efecto de un precio nuevo en el margen y el stock. Sin base de datos ni Spring. */
public final class SimuladorPrecio {

    private static final BigDecimal CIEN = BigDecimal.valueOf(100);

    /** {@code costo} nulo = sin costo. */
    public record Producto(UUID id, String codigo, String nombre, BigDecimal precioActual, BigDecimal precioNuevo,
                           BigDecimal costo, BigDecimal unidadesBase, BigDecimal stock) {}

    public record ProductoSimulado(UUID id, String codigo, String nombre, BigDecimal precioActual,
                                   BigDecimal precioNuevo, BigDecimal costo, boolean sinCosto, boolean bajoCosto,
                                   BigDecimal margenUnitarioActual, BigDecimal margenUnitarioNuevo,
                                   BigDecimal unidadesBase, BigDecimal unidadesNuevas, BigDecimal margenPeriodoActual,
                                   BigDecimal margenPeriodoNuevo, BigDecimal unidadesEquilibrio,
                                   BigDecimal variacionEquilibrio, BigDecimal stock, BigDecimal valorStockActual,
                                   BigDecimal valorStockNuevo) {}

    public record Total(BigDecimal unidadesBase, BigDecimal unidadesNuevas, BigDecimal margenPeriodoActual,
                        BigDecimal margenPeriodoNuevo, BigDecimal valorStockActual, BigDecimal valorStockNuevo) {}

    public record Resultado(BigDecimal variacionUnidades, List<ProductoSimulado> productos, Total total) {}

    private SimuladorPrecio() {}

    private static BigDecimal dinero(BigDecimal v) {
        return v == null ? null : v.setScale(2, RoundingMode.HALF_UP);
    }

    /** @param variacion variación de unidades esperada en % */
    public static Resultado simular(List<Producto> productos, BigDecimal variacion) {
        BigDecimal factor = BigDecimal.ONE.add(variacion.divide(CIEN, 8, RoundingMode.HALF_UP));
        List<ProductoSimulado> lista = new ArrayList<>();
        BigDecimal uBase = BigDecimal.ZERO, uNuevas = BigDecimal.ZERO, mActual = BigDecimal.ZERO,
                mNuevo = BigDecimal.ZERO, sActual = BigDecimal.ZERO, sNuevo = BigDecimal.ZERO;
        for (Producto p : productos) {
            BigDecimal unidadesNuevas = p.unidadesBase().multiply(factor).setScale(2, RoundingMode.HALF_UP);
            BigDecimal stock = p.stock() == null ? BigDecimal.ZERO : p.stock();
            BigDecimal valorActual = dinero(stock.multiply(p.precioActual()));
            BigDecimal valorNuevo = dinero(stock.multiply(p.precioNuevo()));
            BigDecimal muActual = null, muNuevo = null, margenActual = null, margenNuevo = null, eq = null,
                    variacionEq = null;
            boolean bajoCosto = false;
            if (p.costo() != null) {
                muActual = dinero(p.precioActual().subtract(p.costo()));
                muNuevo = dinero(p.precioNuevo().subtract(p.costo()));
                bajoCosto = p.precioNuevo().compareTo(p.costo()) <= 0;
                margenActual = dinero(p.unidadesBase().multiply(muActual));
                margenNuevo = dinero(unidadesNuevas.multiply(muNuevo));
                if (muNuevo.signum() > 0 && muActual.signum() > 0 && p.unidadesBase().signum() > 0) {
                    BigDecimal exacto = p.unidadesBase().multiply(muActual).divide(muNuevo, 8, RoundingMode.HALF_UP);
                    eq = exacto.setScale(2, RoundingMode.HALF_UP);
                    variacionEq = exacto.divide(p.unidadesBase(), 8, RoundingMode.HALF_UP).subtract(BigDecimal.ONE)
                            .multiply(CIEN).setScale(2, RoundingMode.HALF_UP);
                }
                mActual = mActual.add(margenActual);
                mNuevo = mNuevo.add(margenNuevo);
            }
            lista.add(new ProductoSimulado(p.id(), p.codigo(), p.nombre(), p.precioActual(), p.precioNuevo(),
                    p.costo(), p.costo() == null, bajoCosto, muActual, muNuevo, p.unidadesBase(), unidadesNuevas,
                    margenActual, margenNuevo, eq, variacionEq, stock, valorActual, valorNuevo));
            uBase = uBase.add(p.unidadesBase());
            uNuevas = uNuevas.add(unidadesNuevas);
            sActual = sActual.add(valorActual);
            sNuevo = sNuevo.add(valorNuevo);
        }
        return new Resultado(variacion.setScale(2, RoundingMode.HALF_UP), lista,
                new Total(uBase, uNuevas, mActual, mNuevo, sActual, sNuevo));
    }
}
