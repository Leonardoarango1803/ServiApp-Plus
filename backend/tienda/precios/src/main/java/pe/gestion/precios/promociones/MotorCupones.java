package pe.gestion.precios.promociones;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Valida un cupón y calcula su descuento sobre la venta ya resuelta por líneas. Sin base de datos ni Spring. */
public final class MotorCupones {

    public static final String PORCENTAJE = "PORCENTAJE";
    public static final String MONTO = "MONTO";

    public static final String NO_EXISTE = "NO_EXISTE";
    public static final String INACTIVO = "INACTIVO";
    public static final String CANAL = "CANAL";
    public static final String NO_VIGENTE = "NO_VIGENTE";
    public static final String VENCIDO = "VENCIDO";
    public static final String MONTO_MINIMO = "MONTO_MINIMO";
    public static final String AGOTADO = "AGOTADO";
    public static final String SIN_LINEAS_APLICABLES = "SIN_LINEAS_APLICABLES";

    /** {@code canales} vacío = todos los canales. */
    public record Regla(UUID id, String codigo, String tipo, BigDecimal valor, BigDecimal tope, BigDecimal minimo,
                        Integer limiteUsos, boolean acumulable, LocalDate desde, LocalDate hasta, boolean activo,
                        Set<String> canales) {

        public Regla {
            canales = canales == null ? Set.of() : canales;
        }

        public Regla(UUID id, String codigo, String tipo, BigDecimal valor, BigDecimal tope, BigDecimal minimo,
                     Integer limiteUsos, boolean acumulable, LocalDate desde, LocalDate hasta, boolean activo) {
            this(id, codigo, tipo, valor, tope, minimo, limiteUsos, acumulable, desde, hasta, activo, Set.of());
        }
    }

    /** Importe de la línea después de su descuento, y si tiene promoción. */
    public record Linea(BigDecimal neto, boolean conPromocion) {}

    public record Resultado(boolean valido, String motivo, BigDecimal falta, BigDecimal descuento) {
        static Resultado rechazo(String motivo) {
            return new Resultado(false, motivo, null, BigDecimal.ZERO.setScale(2));
        }
    }

    private MotorCupones() {}

    public static Resultado aplicar(Regla c, long usosVigentes, LocalDate fecha, List<Linea> lineas) {
        return aplicar(c, usosVigentes, fecha, null, lineas);
    }

    /** Con el canal de la venta o el pedido; nulo no lo revisa. */
    public static Resultado aplicar(Regla c, long usosVigentes, LocalDate fecha, String canal, List<Linea> lineas) {
        if (!c.activo()) return Resultado.rechazo(INACTIVO);
        if (canal != null && !c.canales().isEmpty() && !c.canales().contains(canal)) return Resultado.rechazo(CANAL);
        if (fecha.isBefore(c.desde())) return Resultado.rechazo(NO_VIGENTE);
        if (fecha.isAfter(c.hasta())) return Resultado.rechazo(VENCIDO);
        if (c.limiteUsos() != null && usosVigentes >= c.limiteUsos()) return Resultado.rechazo(AGOTADO);
        BigDecimal total = lineas.stream().map(Linea::neto).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (c.minimo() != null && total.compareTo(c.minimo()) < 0) {
            return new Resultado(false, MONTO_MINIMO, c.minimo().subtract(total).setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2));
        }
        BigDecimal base = c.acumulable() ? total : lineas.stream().filter(l -> !l.conPromocion())
                .map(Linea::neto).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (base.signum() <= 0) return Resultado.rechazo(SIN_LINEAS_APLICABLES);
        BigDecimal d = PORCENTAJE.equals(c.tipo())
                ? base.multiply(c.valor()).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
                : c.valor().setScale(2, RoundingMode.HALF_UP);
        if (c.tope() != null && d.compareTo(c.tope()) > 0) d = c.tope().setScale(2, RoundingMode.HALF_UP);
        if (d.compareTo(base) > 0) d = base.setScale(2, RoundingMode.HALF_UP);
        return new Resultado(true, null, null, d);
    }
}
