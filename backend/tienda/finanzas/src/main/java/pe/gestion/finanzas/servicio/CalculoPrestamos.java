package pe.gestion.finanzas.servicio;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import pe.gestion.compartido.error.ErrorNegocio;

/** Cálculos de préstamos sin estado: períodos, cuotas de monto fijo, cuota fija (francesa) y cronogramas. */
public final class CalculoPrestamos {

    public static final String DIARIA = "DIARIA";
    public static final String SEMANAL = "SEMANAL";
    public static final String QUINCENAL = "QUINCENAL";
    public static final String MENSUAL = "MENSUAL";
    public static final String TEA = "TEA";
    public static final String TEM = "TEM";

    private static final MathContext MC = MathContext.DECIMAL64;
    private static final BigDecimal CIEN = BigDecimal.valueOf(100);

    /** Cuota programada: vencimiento, capital, interés y otros cargos. */
    public record Cuota(int numero, LocalDate vencimiento, BigDecimal capital, BigDecimal interes, BigDecimal cargos,
                        BigDecimal total, BigDecimal saldo) {}

    public record Periodo(int indice, LocalDate inicio, LocalDate fin) {}

    private CalculoPrestamos() {}

    private static BigDecimal dos(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    // ---------- Interés mensual ----------

    /** Período i (desde 0): del desembolso más i meses al desembolso más i+1 meses (fin de mes si es más corto). */
    public static Periodo periodo(LocalDate desembolso, int i) {
        return new Periodo(i, desembolso.plusMonths(i), desembolso.plusMonths(i + 1));
    }

    /** Períodos que empezaron hasta la fecha: los terminados y el que está en curso. */
    public static List<Periodo> periodosHasta(LocalDate desembolso, LocalDate fecha) {
        List<Periodo> r = new ArrayList<>();
        for (int i = 0; ; i++) {
            Periodo p = periodo(desembolso, i);
            if (p.inicio().isAfter(fecha)) {
                return r;
            }
            r.add(p);
        }
    }

    /** Interés proporcional del período: interés por días transcurridos entre los días del período. */
    public static BigDecimal proporcional(BigDecimal interes, LocalDate inicio, LocalDate fin, LocalDate fecha) {
        long dias = ChronoUnit.DAYS.between(inicio, fin);
        long transcurridos = Math.max(0, Math.min(dias, ChronoUnit.DAYS.between(inicio, fecha)));
        return interes.multiply(BigDecimal.valueOf(transcurridos)).divide(BigDecimal.valueOf(dias), 2,
                RoundingMode.HALF_UP);
    }

    public static BigDecimal porcentaje(BigDecimal base, BigDecimal porcentaje) {
        return dos(base.multiply(porcentaje).divide(CIEN, MC));
    }

    // ---------- Fechas de cuotas ----------

    public static LocalDate vencimiento(LocalDate primera, String frecuencia, int indice, boolean saltaDomingos) {
        return switch (frecuencia) {
            case DIARIA -> {
                LocalDate f = primera;
                for (int k = 0; k < indice; k++) {
                    f = f.plusDays(1);
                    if (saltaDomingos && f.getDayOfWeek() == DayOfWeek.SUNDAY) {
                        f = f.plusDays(1);
                    }
                }
                yield f;
            }
            case SEMANAL -> primera.plusWeeks(indice);
            case QUINCENAL -> primera.plusDays(15L * indice);
            case MENSUAL -> primera.plusMonths(indice);
            default -> throw ErrorNegocio.validacion("frecuencia",
                    "La frecuencia debe ser DIARIA, SEMANAL, QUINCENAL o MENSUAL");
        };
    }

    // ---------- Monto fijo ----------

    /** Cuotas iguales del total; el interés (total − capital) se reparte igual y la última ajusta el redondeo. */
    public static List<Cuota> montoFijo(BigDecimal capital, BigDecimal total, int n, String frecuencia,
                                        LocalDate primera, boolean saltaDomingos) {
        BigDecimal cuota = total.divide(BigDecimal.valueOf(n), 2, RoundingMode.HALF_UP);
        BigDecimal interesTotal = total.subtract(capital);
        BigDecimal interes = interesTotal.divide(BigDecimal.valueOf(n), 2, RoundingMode.HALF_UP);
        List<Cuota> r = new ArrayList<>();
        BigDecimal capitalAcum = BigDecimal.ZERO;
        BigDecimal interesAcum = BigDecimal.ZERO;
        for (int i = 0; i < n; i++) {
            BigDecimal ci;
            BigDecimal ii;
            if (i == n - 1) {
                ci = capital.subtract(capitalAcum);
                ii = interesTotal.subtract(interesAcum);
            } else {
                ii = interes;
                ci = cuota.subtract(interes);
            }
            capitalAcum = capitalAcum.add(ci);
            interesAcum = interesAcum.add(ii);
            r.add(new Cuota(i + 1, vencimiento(primera, frecuencia, i, saltaDomingos), ci, ii,
                    BigDecimal.ZERO.setScale(2), ci.add(ii), capital.subtract(capitalAcum)));
        }
        return r;
    }

    // ---------- Cuota fija ----------

    /** TEM en fracción a partir de la tasa en porcentaje: (1 + TEA)^(1/12) − 1, o la TEM tal cual. */
    public static BigDecimal tem(String tipo, BigDecimal tasaPorcentaje) {
        BigDecimal t = tasaPorcentaje.divide(CIEN, MC);
        if (TEM.equals(tipo)) {
            return t;
        }
        if (!TEA.equals(tipo)) {
            throw ErrorNegocio.validacion("tasaTipo", "El tipo de tasa debe ser TEA o TEM");
        }
        double mensual = Math.pow(1 + t.doubleValue(), 1.0 / 12) - 1;
        return new BigDecimal(mensual, MC);
    }

    /** Cuota francesa C·i / (1 − (1 + i)^−n) a dos decimales. */
    public static BigDecimal cuotaFija(BigDecimal capital, BigDecimal i, int n) {
        if (i.signum() == 0) {
            return capital.divide(BigDecimal.valueOf(n), 2, RoundingMode.HALF_UP);
        }
        BigDecimal factor = BigDecimal.ONE.add(i).pow(n, MC);
        BigDecimal descuento = BigDecimal.ONE.subtract(BigDecimal.ONE.divide(factor, MC));
        return dos(capital.multiply(i, MC).divide(descuento, MC));
    }

    /** Cronograma de cuota fija: interés = saldo × TEM, capital = cuota − interés; la última lleva el saldo. */
    public static List<Cuota> cuotaFija(BigDecimal capital, BigDecimal i, int n, LocalDate primera, BigDecimal cargos) {
        BigDecimal cuota = cuotaFija(capital, i, n);
        BigDecimal saldo = capital;
        BigDecimal cargo = cargos == null ? BigDecimal.ZERO.setScale(2) : dos(cargos);
        List<Cuota> r = new ArrayList<>();
        for (int k = 0; k < n; k++) {
            BigDecimal interes = dos(saldo.multiply(i, MC));
            BigDecimal cap = k == n - 1 ? saldo : cuota.subtract(interes).min(saldo);
            saldo = saldo.subtract(cap);
            r.add(new Cuota(k + 1, primera.plusMonths(k), cap, interes, cargo, cap.add(interes).add(cargo), saldo));
        }
        return r;
    }

    // ---------- Cronograma ----------

    /** Valida cuotas ingresadas: montos no negativos, vencimientos crecientes y capital que suma el esperado. */
    public static List<Cuota> cronograma(BigDecimal capital, List<Cuota> filas) {
        if (filas == null || filas.isEmpty()) {
            throw ErrorNegocio.validacion("cuotas", "Ingrese las cuotas del cronograma");
        }
        List<Cuota> r = new ArrayList<>();
        LocalDate anterior = null;
        BigDecimal suma = BigDecimal.ZERO;
        BigDecimal saldo = capital;
        int n = 0;
        for (Cuota f : filas) {
            n++;
            if (f.vencimiento() == null) {
                throw ErrorNegocio.validacion("cuotas", "La cuota " + n + " no tiene vencimiento");
            }
            if (anterior != null && !f.vencimiento().isAfter(anterior)) {
                throw ErrorNegocio.validacion("cuotas", "Los vencimientos deben ser crecientes (cuota " + n + ")");
            }
            BigDecimal cap = SoporteFinanzas.noNegativo(f.capital(), "cuotas");
            BigDecimal interes = SoporteFinanzas.noNegativo(f.interes(), "cuotas");
            BigDecimal cargos = SoporteFinanzas.noNegativo(f.cargos(), "cuotas");
            anterior = f.vencimiento();
            suma = suma.add(cap);
            saldo = saldo.subtract(cap);
            r.add(new Cuota(n, f.vencimiento(), cap, interes, cargos, cap.add(interes).add(cargos), saldo));
        }
        if (suma.compareTo(capital) != 0) {
            BigDecimal diferencia = capital.subtract(suma);
            throw ErrorNegocio.regla("CRONOGRAMA_NO_CUADRA", "El capital de las cuotas suma " + suma
                    + " y debe sumar " + capital).con("diferencia", diferencia).con("suma", suma);
        }
        return r;
    }
}
