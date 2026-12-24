package pe.gestion.simuladores.calculo;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/** Aprende el aumento de ventas de las promociones pasadas. Sin base de datos ni Spring. */
public final class AprendizajeAumento {

    public static final String PRODUCTO = "PRODUCTO";
    public static final String CATEGORIA = "CATEGORIA";
    static final int DIAS_MINIMOS = 7;
    static final BigDecimal UNIDADES_MINIMAS = BigDecimal.valueOf(5);

    /** Una promoción pasada con los productos que alcanzó. */
    public record PromocionPasada(UUID id, String nombre, LocalDate desde, LocalDate hasta, Predicate<LocalDate> rige,
                                  Set<UUID> productos) {}

    public record Usada(UUID id, String nombre) {}

    public record Aprendido(BigDecimal aumento, String nivel, List<Usada> promociones) {}

    private AprendizajeAumento() {}

    private static BigDecimal unidades(Map<LocalDate, BigDecimal> porDia, LocalDate desde, LocalDate hasta,
                                       Predicate<LocalDate> incluir) {
        BigDecimal suma = BigDecimal.ZERO;
        if (porDia == null) return suma;
        for (LocalDate f = desde; !f.isAfter(hasta); f = f.plusDays(1)) {
            if (incluir.test(f)) suma = suma.add(porDia.getOrDefault(f, BigDecimal.ZERO));
        }
        return suma;
    }

    /** Pares (promoción, producto) que cumplen las condiciones, para los productos que acepta {@code considerar}. */
    private static Optional<Aprendido> aprender(List<PromocionPasada> pasadas, Map<UUID, Map<LocalDate, BigDecimal>> ventas,
                                                LocalDate hoy, int diasBase, Predicate<UUID> considerar,
                                                String nivel) {
        BigDecimal sumaPesos = BigDecimal.ZERO;
        BigDecimal sumaPonderada = BigDecimal.ZERO;
        Map<UUID, Usada> usadas = new LinkedHashMap<>();
        LocalDate ayer = hoy.minusDays(1);
        for (PromocionPasada p : pasadas) {
            if (!p.desde().isBefore(hoy)) continue;
            LocalDate fin = p.hasta().isBefore(ayer) ? p.hasta() : ayer;
            boolean termino = p.hasta().isBefore(hoy);
            if (!termino && ChronoUnit.DAYS.between(p.desde(), fin) + 1 < DIAS_MINIMOS) continue;
            int diasDurante = SimuladorPromocion.diasQueRige(p.desde(), fin, p.rige());
            if (diasDurante == 0) continue;
            LocalDate antesDesde = p.desde().minusDays(diasBase);
            LocalDate antesHasta = p.desde().minusDays(1);
            for (UUID producto : p.productos()) {
                if (!considerar.test(producto)) continue;
                Map<LocalDate, BigDecimal> porDia = ventas.get(producto);
                BigDecimal antes = unidades(porDia, antesDesde, antesHasta, f -> true);
                if (antes.compareTo(UNIDADES_MINIMAS) < 0) continue;
                BigDecimal durante = unidades(porDia, p.desde(), fin, p.rige());
                BigDecimal tasaDurante = durante.divide(BigDecimal.valueOf(diasDurante), 8, RoundingMode.HALF_UP);
                BigDecimal tasaAntes = antes.divide(BigDecimal.valueOf(diasBase), 8, RoundingMode.HALF_UP);
                BigDecimal aumento = tasaDurante.divide(tasaAntes, 8, RoundingMode.HALF_UP).subtract(BigDecimal.ONE);
                sumaPonderada = sumaPonderada.add(aumento.multiply(antes));
                sumaPesos = sumaPesos.add(antes);
                usadas.putIfAbsent(p.id(), new Usada(p.id(), p.nombre()));
            }
        }
        if (sumaPesos.signum() == 0) return Optional.empty();
        BigDecimal aumento = sumaPonderada.divide(sumaPesos, 8, RoundingMode.HALF_UP).multiply(BigDecimal.valueOf(100))
                .setScale(2, RoundingMode.HALF_UP);
        return Optional.of(new Aprendido(aumento, nivel, new ArrayList<>(usadas.values())));
    }

    /**
     * Aumento aprendido para {@code simulados}: primero de esos productos y, si no hay datos, de los productos de
     * sus categorías ({@code categoriaDe}). Vacío si no hay historial suficiente.
     *
     * @param ventas unidades vendidas por producto y día
     */
    public static Optional<Aprendido> aprender(List<PromocionPasada> pasadas, Map<UUID, Map<LocalDate, BigDecimal>> ventas,
                                               Set<UUID> simulados, Map<UUID, UUID> categoriaDe, LocalDate hoy,
                                               int diasBase) {
        Optional<Aprendido> deProductos = aprender(pasadas, ventas, hoy, diasBase, simulados::contains, PRODUCTO);
        if (deProductos.isPresent()) return deProductos;
        Set<UUID> categorias = new java.util.HashSet<>();
        simulados.forEach(p -> {
            if (categoriaDe.get(p) != null) categorias.add(categoriaDe.get(p));
        });
        if (categorias.isEmpty()) return Optional.empty();
        return aprender(pasadas, ventas, hoy, diasBase,
                p -> !simulados.contains(p) && categoriaDe.get(p) != null && categorias.contains(categoriaDe.get(p)),
                CATEGORIA);
    }
}
