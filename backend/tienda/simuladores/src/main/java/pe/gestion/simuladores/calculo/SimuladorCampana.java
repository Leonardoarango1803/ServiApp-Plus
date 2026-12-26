package pe.gestion.simuladores.calculo;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Predicate;

import pe.gestion.simuladores.calculo.SimuladorPromocion.Escenario;

/**
 * Estima una campaña completa: todas sus promociones a la vez sobre sus productos y canales. Cada día y producto
 * lleva el mayor descuento entre las promociones que rigen ese día y lo alcanzan; el aumento se aplica a los días con
 * promoción. Las unidades de cada canal salen de la proporción del canal en el período base. Si una promoción tiene
 * cupo, solo esa cantidad de sus unidades lleva el descuento. Sin base de datos ni Spring.
 */
public final class SimuladorCampana {

    private static final BigDecimal CIEN = BigDecimal.valueOf(100);

    /**
     * Un producto: unidades del período base por canal y cantidades de cada línea vendida (para el NxM y las
     * escalas). {@code costo} nulo = sin costo.
     */
    public record Producto(UUID id, String codigo, String nombre, BigDecimal precio, BigDecimal costo,
                           Map<String, BigDecimal> unidadesBasePorCanal, List<BigDecimal> cantidadesLineas) {}

    /**
     * Una promoción de la campaña: los días en que rige, los productos que alcanza, sus canales (vacío = todos) y su
     * descuento por línea.
     */
    public record Promocion(UUID id, String nombre, Predicate<LocalDate> rige, Set<UUID> productos,
                            Set<String> canales, BiFunction<BigDecimal, BigDecimal, BigDecimal> descuento,
                            BigDecimal cupo) {}

    public record PorPromocion(UUID promocionId, String nombre, Escenario conPromocion, BigDecimal cupo,
                               boolean cupoAgotado) {}

    /** Un producto {@code sinCosto} sale sin margen y no suma en el margen de los totales. */
    public record ProductoSimulado(UUID id, String codigo, String nombre, boolean sinCosto, Escenario sinPromociones,
                                   Escenario conPromociones) {}

    public record Resultado(Escenario sinPromociones, Escenario conPromociones, BigDecimal diferenciaMargen,
                            List<PorPromocion> promociones, Map<String, Escenario> porCanal,
                            List<ProductoSimulado> productos) {}

    /** Una porción estimada: producto, canal, promoción que la cubre (o nula) y sus cifras. */
    private static final class Porcion {
        final Producto producto;
        final String canal;
        final UUID promocionId;
        final BigDecimal unidades;
        BigDecimal descuento;

        Porcion(Producto producto, String canal, UUID promocionId, BigDecimal unidades, BigDecimal descuento) {
            this.producto = producto;
            this.canal = canal;
            this.promocionId = promocionId;
            this.unidades = unidades;
            this.descuento = descuento;
        }
    }

    private SimuladorCampana() {}

    /**
     * @param dias     los días de la campaña
     * @param diasBase días del período base
     * @param aumento  aumento de ventas esperado en % los días con promoción
     */
    public static Resultado simular(List<Producto> productos, List<Promocion> promociones, List<LocalDate> dias,
                                    int diasBase, BigDecimal aumento) {
        BigDecimal factor = BigDecimal.ONE.add(aumento.divide(CIEN, 8, RoundingMode.HALF_UP));
        List<Porcion> porciones = new ArrayList<>();
        List<Porcion> sinPromo = new ArrayList<>();
        for (Producto p : productos) {
            // Descuento por unidad de cada promoción que alcanza al producto, con las líneas del período base.
            BigDecimal unidadesLineas = p.cantidadesLineas().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
            Map<UUID, BigDecimal> porUnidad = new HashMap<>();
            for (Promocion pr : promociones) {
                if (!pr.productos().contains(p.id())) continue;
                BigDecimal d = p.cantidadesLineas().stream().map(c -> pr.descuento().apply(c, p.precio()))
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                porUnidad.put(pr.id(), unidadesLineas.signum() == 0 ? BigDecimal.ZERO
                        : d.divide(unidadesLineas, 4, RoundingMode.HALF_UP));
            }
            for (Map.Entry<String, BigDecimal> c : p.unidadesBasePorCanal().entrySet()) {
                BigDecimal diario = diasBase == 0 ? BigDecimal.ZERO
                        : c.getValue().divide(BigDecimal.valueOf(diasBase), 8, RoundingMode.HALF_UP);
                for (LocalDate dia : dias) {
                    sinPromo.add(new Porcion(p, c.getKey(), null, diario, BigDecimal.ZERO));
                    Promocion mejor = null;
                    for (Promocion pr : promociones) {
                        if (!porUnidad.containsKey(pr.id()) || !pr.rige().test(dia)) continue;
                        if (!pr.canales().isEmpty() && !pr.canales().contains(c.getKey())) continue;
                        if (mejor == null || porUnidad.get(pr.id()).compareTo(porUnidad.get(mejor.id())) > 0) {
                            mejor = pr;
                        }
                    }
                    if (mejor == null) {
                        porciones.add(new Porcion(p, c.getKey(), null, diario, BigDecimal.ZERO));
                    } else {
                        BigDecimal unidades = diario.multiply(factor);
                        porciones.add(new Porcion(p, c.getKey(), mejor.id(), unidades,
                                unidades.multiply(porUnidad.get(mejor.id()))));
                    }
                }
            }
        }

        // Cupo: solo la parte del cupo de las unidades de la promoción lleva el descuento.
        List<PorPromocion> porPromocion = new ArrayList<>();
        Map<UUID, Boolean> agotada = new HashMap<>();
        for (Promocion pr : promociones) {
            BigDecimal unidades = porciones.stream().filter(x -> pr.id().equals(x.promocionId))
                    .map(x -> x.unidades).reduce(BigDecimal.ZERO, BigDecimal::add);
            boolean pasa = pr.cupo() != null && unidades.compareTo(pr.cupo()) > 0;
            agotada.put(pr.id(), pasa);
            if (pasa) {
                BigDecimal k = pr.cupo().divide(unidades, 8, RoundingMode.HALF_UP);
                porciones.stream().filter(x -> pr.id().equals(x.promocionId))
                        .forEach(x -> x.descuento = x.descuento.multiply(k));
            }
        }
        for (Promocion pr : promociones) {
            porPromocion.add(new PorPromocion(pr.id(), pr.nombre(),
                    escenario(porciones.stream().filter(x -> pr.id().equals(x.promocionId)).toList(),
                            productos.stream().anyMatch(p -> p.costo() != null && pr.productos().contains(p.id()))),
                    pr.cupo(),
                    agotada.get(pr.id())));
        }

        Map<String, Escenario> porCanal = new LinkedHashMap<>();
        porciones.stream().map(x -> x.canal).distinct().sorted()
                .forEach(c -> porCanal.put(c, escenario(porciones.stream().filter(x -> x.canal.equals(c)).toList())));
        List<ProductoSimulado> porProducto = new ArrayList<>();
        for (Producto p : productos) {
            porProducto.add(new ProductoSimulado(p.id(), p.codigo(), p.nombre(), p.costo() == null,
                    escenario(sinPromo.stream().filter(x -> x.producto == p).toList(), p.costo() != null),
                    escenario(porciones.stream().filter(x -> x.producto == p).toList(), p.costo() != null)));
        }
        boolean conCosto = productos.stream().anyMatch(p -> p.costo() != null);
        Escenario sin = escenario(sinPromo, conCosto);
        Escenario con = escenario(porciones, conCosto);
        return new Resultado(sin, con, sin.margen() == null ? null : con.margen().subtract(sin.margen()),
                porPromocion, porCanal, porProducto);
    }

    /**
     * El escenario de unas porciones que podían tener costo ({@code conCosto}). Si los productos con costo no vendieron
     * en el período base, su margen es cero: no es que falte su costo.
     */
    private static Escenario escenario(List<Porcion> porciones, boolean conCosto) {
        Escenario e = escenario(porciones);
        if (!conCosto || e.margen() != null) return e;
        BigDecimal cero = SimuladorPromocion.dinero(BigDecimal.ZERO);
        return new Escenario(e.unidades(), e.ventaBruta(), e.descuento(), e.ventaNeta(), cero, cero);
    }

    /**
     * Suma de porciones, a céntimos. El costo y el margen salen solo de las que tienen costo: si falta alguno, el
     * margen no es la venta neta menos el costo. Nulos si ninguna lo tiene.
     */
    private static Escenario escenario(List<Porcion> porciones) {
        BigDecimal unidades = BigDecimal.ZERO, bruta = BigDecimal.ZERO, descuento = BigDecimal.ZERO,
                costo = BigDecimal.ZERO, brutaConCosto = BigDecimal.ZERO, descuentoConCosto = BigDecimal.ZERO;
        boolean conCosto = false;
        for (Porcion x : porciones) {
            unidades = unidades.add(x.unidades);
            BigDecimal venta = x.unidades.multiply(x.producto.precio());
            bruta = bruta.add(venta);
            descuento = descuento.add(x.descuento);
            if (x.producto.costo() != null) {
                conCosto = true;
                brutaConCosto = brutaConCosto.add(venta);
                descuentoConCosto = descuentoConCosto.add(x.descuento);
                costo = costo.add(x.unidades.multiply(x.producto.costo()));
            }
        }
        BigDecimal b = SimuladorPromocion.dinero(bruta);
        BigDecimal d = SimuladorPromocion.dinero(descuento);
        BigDecimal n = b.subtract(d);
        BigDecimal c = conCosto ? SimuladorPromocion.dinero(costo) : null;
        BigDecimal margen = c == null ? null : SimuladorPromocion.dinero(brutaConCosto)
                .subtract(SimuladorPromocion.dinero(descuentoConCosto)).subtract(c);
        return new Escenario(unidades.setScale(2, RoundingMode.HALF_UP), b, d, n, c, margen);
    }
}
