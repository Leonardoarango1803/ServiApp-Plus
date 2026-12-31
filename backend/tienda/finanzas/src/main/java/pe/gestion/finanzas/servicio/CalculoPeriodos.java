package pe.gestion.finanzas.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Cálculos sin estado de los gastos fijos y los alquileres: períodos y vencimientos acotados al fin de mes, meses de
 * un contrato y mora por atraso. Reciben la fecha de hoy para poder probarse con cualquier fecha.
 */
public final class CalculoPeriodos {

    /** Frecuencias de los gastos fijos y sus meses por período. */
    public static final Map<String, Integer> FRECUENCIAS = Map.of("MENSUAL", 1, "BIMESTRAL", 2, "TRIMESTRAL", 3,
            "SEMESTRAL", 6, "ANUAL", 12);

    /** Período de un gasto: primer día del primer mes, último día del último mes y vencimiento. */
    public record Periodo(LocalDate inicio, LocalDate fin, LocalDate vencimiento) {}

    private CalculoPeriodos() {}

    public static LocalDate mes(LocalDate fecha) {
        return fecha.withDayOfMonth(1);
    }

    /** El día indicado del mes, o el último día si el mes es más corto. */
    public static LocalDate dia(LocalDate mes, int dia) {
        return mes.withDayOfMonth(Math.min(dia, mes.lengthOfMonth()));
    }

    /** Período número {@code n} (desde 0) de un gasto que empieza en {@code mesInicio}. */
    public static Periodo periodo(LocalDate mesInicio, int meses, int dia, int n) {
        LocalDate inicio = mes(mesInicio).plusMonths((long) n * meses);
        LocalDate ultimoMes = inicio.plusMonths(meses - 1L);
        return new Periodo(inicio, ultimoMes.withDayOfMonth(ultimoMes.lengthOfMonth()), dia(ultimoMes, dia));
    }

    /**
     * Períodos de un gasto desde su inicio hasta el primero que vence después de {@code hoy}, sin pasar del mes de fin
     * (nulo si no tiene).
     */
    public static List<Periodo> periodos(LocalDate mesInicio, LocalDate mesFin, int meses, int dia, LocalDate hoy) {
        List<Periodo> r = new ArrayList<>();
        for (int n = 0; ; n++) {
            Periodo p = periodo(mesInicio, meses, dia, n);
            if (mesFin != null && p.inicio().isAfter(mes(mesFin))) {
                break;
            }
            r.add(p);
            if (p.vencimiento().isAfter(hoy)) {
                break;
            }
        }
        return r;
    }

    /** Vencimiento de la cuota de un mes: el día de pago, y en el primer mes no antes del inicio del contrato. */
    public static LocalDate vencimientoCuota(LocalDate inicioContrato, LocalDate mes, int diaPago) {
        LocalDate v = dia(mes(mes), diaPago);
        return mes(mes).equals(mes(inicioContrato)) && v.isBefore(inicioContrato) ? inicioContrato : v;
    }

    /**
     * Meses de un contrato desde su inicio hasta el primero cuya cuota vence después de {@code hoy}, sin pasar del mes
     * de fin (nulo si no tiene).
     */
    public static List<LocalDate> mesesContrato(LocalDate inicio, LocalDate fin, int diaPago, LocalDate hoy) {
        List<LocalDate> r = new ArrayList<>();
        for (LocalDate m = mes(inicio); fin == null || !m.isAfter(mes(fin)); m = m.plusMonths(1)) {
            r.add(m);
            if (vencimientoCuota(inicio, m, diaPago).isAfter(hoy)) {
                break;
            }
        }
        return r;
    }

    /**
     * Mora de una cuota a una fecha: FIJA es el monto si la fecha pasa el vencimiento más los días de gracia;
     * POR_DIA es el monto por cada día después de ese plazo. Sin tipo no hay mora.
     */
    public static BigDecimal mora(String tipo, BigDecimal monto, int gracia, LocalDate vencimiento, LocalDate fecha) {
        if (tipo == null || monto == null || monto.signum() <= 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        long dias = ChronoUnit.DAYS.between(vencimiento.plusDays(gracia), fecha);
        if (dias <= 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        BigDecimal r = "POR_DIA".equals(tipo) ? monto.multiply(BigDecimal.valueOf(dias)) : monto;
        return r.setScale(2, RoundingMode.HALF_UP);
    }

    /** Renta del último mes por días: días usados, días del mes y monto. */
    public record RentaPorDias(int usados, int delMes, BigDecimal monto) {}

    /**
     * Renta del mes de {@code fin} por los días usados: desde el primero del mes, o desde el inicio del contrato si cae
     * en ese mes, hasta el fin, los dos incluidos, sobre los días del calendario de ese mes. A dos decimales, con la
     * mitad hacia arriba (cambio cobrar-ultimo-mes-alquiler).
     */
    public static RentaPorDias rentaPorDias(BigDecimal renta, LocalDate inicio, LocalDate fin) {
        LocalDate desde = mes(fin).equals(mes(inicio)) && inicio.isAfter(mes(fin)) ? inicio : mes(fin);
        int usados = (int) ChronoUnit.DAYS.between(desde, fin) + 1;
        int delMes = fin.lengthOfMonth();
        BigDecimal monto = renta.multiply(BigDecimal.valueOf(usados)).divide(BigDecimal.valueOf(delMes), 2,
                RoundingMode.HALF_UP);
        return new RentaPorDias(usados, delMes, monto);
    }

    /** Parte de un monto real: un monto fijo o un porcentaje redondeado a céntimos. */
    public static BigDecimal parte(String tipo, BigDecimal valor, BigDecimal montoReal) {
        if ("PORCENTAJE".equals(tipo)) {
            return montoReal.multiply(valor).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        }
        return valor.setScale(2, RoundingMode.HALF_UP);
    }
}
