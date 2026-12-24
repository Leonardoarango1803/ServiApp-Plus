package pe.gestion.precios.promociones;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import pe.gestion.compartido.api.PromocionesVenta;

/** Decide qué promoción recibe cada línea de una venta. Sin base de datos ni Spring. */
public final class MotorPromociones {

    public static final String DESCUENTO = "DESCUENTO";
    public static final String NXM = "NXM";
    public static final String PRECIO_CANTIDAD = "PRECIO_CANTIDAD";
    public static final String PRECIO_OFERTA = "PRECIO_OFERTA";
    public static final String ACTIVA = "ACTIVA";
    private static final BigDecimal CIEN = BigDecimal.valueOf(100);

    public record Escala(BigDecimal desde, BigDecimal precio) {}

    /**
     * Una promoción ya cargada; {@code escalas} en orden creciente de cantidad. {@code canales} vacío = todos;
     * horario nulo = todo el día; {@code cupo} y {@code maxPorPedido} nulos = sin tope.
     */
    public record Regla(UUID id, String nombre, String tipo, BigDecimal porcentaje, BigDecimal monto, Integer lleva,
                        Integer paga, LocalDate desde, LocalDate hasta, Short diasSemana, String estado,
                        Set<UUID> productos, Set<UUID> categorias, Set<UUID> sedes, List<Escala> escalas,
                        OffsetDateTime creadoEn, Set<UUID> modelos, Set<String> canales, LocalTime horaDesde,
                        LocalTime horaHasta, BigDecimal cupo, BigDecimal maxPorPedido, BigDecimal precioOferta) {

        public Regla {
            modelos = modelos == null ? Set.of() : modelos;
            canales = canales == null ? Set.of() : canales;
        }

        public Regla(UUID id, String nombre, String tipo, BigDecimal porcentaje, BigDecimal monto, Integer lleva,
                     Integer paga, LocalDate desde, LocalDate hasta, Short diasSemana, String estado,
                     Set<UUID> productos, Set<UUID> categorias, Set<UUID> sedes, List<Escala> escalas,
                     OffsetDateTime creadoEn, Set<UUID> modelos) {
            this(id, nombre, tipo, porcentaje, monto, lleva, paga, desde, hasta, diasSemana, estado, productos,
                    categorias, sedes, escalas, creadoEn, modelos, Set.of(), null, null, null, null, null);
        }

        public Regla(UUID id, String nombre, String tipo, BigDecimal porcentaje, BigDecimal monto, Integer lleva,
                     Integer paga, LocalDate desde, LocalDate hasta, Short diasSemana, String estado,
                     Set<UUID> productos, Set<UUID> categorias, Set<UUID> sedes, List<Escala> escalas,
                     OffsetDateTime creadoEn) {
            this(id, nombre, tipo, porcentaje, monto, lleva, paga, desde, hasta, diasSemana, estado, productos,
                    categorias, sedes, escalas, creadoEn, Set.of());
        }

        /** Tiene horario o cupo: una oferta relámpago. */
        public boolean relampago() {
            return horaHasta != null || cupo != null;
        }
    }

    /**
     * Dónde y cuándo se calcula: {@code hora} nula ignora el horario, {@code canal} nulo ignora los canales y
     * {@code cupoRestante} nulo ignora el cupo (si no es nulo y falta una promoción con cupo, se toma el cupo entero).
     */
    public record Contexto(UUID sedeId, LocalDate fecha, LocalTime hora, String canal,
                           Map<UUID, BigDecimal> cupoRestante) {}

    /** Línea de entrada; {@code categoriaId} y {@code modeloId} son los del producto. */
    public record Entrada(UUID productoId, UUID categoriaId, BigDecimal cantidad, BigDecimal precioBase,
                          BigDecimal precioUnitario, BigDecimal descuentoManual, BigDecimal descuentoPersonal,
                          UUID modeloId) {

        public Entrada(UUID productoId, UUID categoriaId, BigDecimal cantidad, BigDecimal precioBase,
                       BigDecimal precioUnitario, BigDecimal descuentoManual, BigDecimal descuentoPersonal) {
            this(productoId, categoriaId, cantidad, precioBase, precioUnitario, descuentoManual, descuentoPersonal,
                    null);
        }
    }

    /** {@code unidades}: las que llevan la promoción (nulo sin promoción). */
    public record Salida(BigDecimal descuento, Regla promocion, String origen, BigDecimal unidades) {

        public Salida(BigDecimal descuento, Regla promocion, String origen) {
            this(descuento, promocion, origen, null);
        }
    }

    private MotorPromociones() {}

    /** Máscara de días: lunes = bit 0 … domingo = bit 6. Nula o 0 = todos los días. */
    public static short mascara(Set<DayOfWeek> dias) {
        int m = 0;
        for (DayOfWeek d : dias) m |= 1 << (d.getValue() - 1);
        return (short) m;
    }

    public static Set<DayOfWeek> dias(Short mascara) {
        Set<DayOfWeek> r = new java.util.TreeSet<>();
        if (mascara == null || mascara == 0) return r;
        for (DayOfWeek d : DayOfWeek.values()) if ((mascara & (1 << (d.getValue() - 1))) != 0) r.add(d);
        return r;
    }

    public static boolean rige(Regla r, UUID sedeId, LocalDate fecha) {
        if (!ACTIVA.equals(r.estado())) return false;
        if (fecha.isBefore(r.desde()) || fecha.isAfter(r.hasta())) return false;
        Short m = r.diasSemana();
        if (m != null && m != 0 && (m & (1 << (fecha.getDayOfWeek().getValue() - 1))) == 0) return false;
        return r.sedes() == null || r.sedes().isEmpty() || r.sedes().contains(sedeId);
    }

    /** Además de la vigencia y la sede: el canal y la hora de Lima dentro del horario [desde, hasta). */
    public static boolean rige(Regla r, Contexto c) {
        if (!rige(r, c.sedeId(), c.fecha())) return false;
        if (c.canal() != null && !r.canales().isEmpty() && !r.canales().contains(c.canal())) return false;
        return c.hora() == null || r.horaDesde() == null
                || !c.hora().isBefore(r.horaDesde()) && c.hora().isBefore(r.horaHasta());
    }

    /** Unidades que todavía pueden llevar la promoción en este cálculo; nulo = sin tope. */
    private static BigDecimal tope(Regla r, Map<UUID, BigDecimal> asignadas, Map<UUID, BigDecimal> restante) {
        BigDecimal usadas = asignadas.getOrDefault(r.id(), BigDecimal.ZERO);
        BigDecimal t = null;
        if (r.maxPorPedido() != null) t = r.maxPorPedido().subtract(usadas);
        if (r.cupo() != null && restante != null) {
            BigDecimal c = restante.getOrDefault(r.id(), r.cupo()).subtract(usadas);
            t = t == null ? c : t.min(c);
        }
        return t;
    }

    public static boolean alcanza(Regla r, UUID productoId, UUID categoriaId, Map<UUID, UUID> padres) {
        return alcanza(r, productoId, categoriaId, null, padres);
    }

    /** Si la regla abarca el producto: por sí mismo, por su modelo o por su categoría o una superior. */
    public static boolean alcanza(Regla r, UUID productoId, UUID categoriaId, UUID modeloId, Map<UUID, UUID> padres) {
        if (r.productos() != null && r.productos().contains(productoId)) return true;
        if (modeloId != null && r.modelos() != null && r.modelos().contains(modeloId)) return true;
        if (r.categorias() == null || r.categorias().isEmpty()) return false;
        Set<UUID> vistos = new HashSet<>();
        UUID c = categoriaId;
        while (c != null && vistos.add(c)) {
            if (r.categorias().contains(c)) return true;
            c = padres.get(c);
        }
        return false;
    }

    /** Descuento de la promoción sobre la línea, redondeado a céntimos y sin pasar el importe. */
    public static BigDecimal descuento(Regla r, BigDecimal cantidad, BigDecimal precio) {
        BigDecimal importe = cantidad.multiply(precio);
        BigDecimal d = switch (r.tipo()) {
            case DESCUENTO -> r.porcentaje() != null
                    ? importe.multiply(r.porcentaje()).divide(CIEN, 6, RoundingMode.HALF_UP)
                    : r.monto().multiply(cantidad);
            case NXM -> {
                BigDecimal grupos = cantidad.divide(BigDecimal.valueOf(r.lleva()), 0, RoundingMode.FLOOR);
                yield grupos.multiply(BigDecimal.valueOf(r.lleva() - r.paga())).multiply(precio);
            }
            case PRECIO_CANTIDAD -> {
                Escala alcanzada = null;
                for (Escala e : r.escalas()) if (cantidad.compareTo(e.desde()) >= 0) alcanzada = e;
                yield alcanzada == null || alcanzada.precio().compareTo(precio) >= 0 ? BigDecimal.ZERO
                        : precio.subtract(alcanzada.precio()).multiply(cantidad);
            }
            case PRECIO_OFERTA -> r.precioOferta() == null || r.precioOferta().compareTo(precio) >= 0 ? BigDecimal.ZERO
                    : precio.subtract(r.precioOferta()).multiply(cantidad);
            default -> BigDecimal.ZERO;
        };
        d = d.setScale(2, RoundingMode.HALF_UP);
        BigDecimal tope = importe.setScale(2, RoundingMode.HALF_UP);
        return d.compareTo(tope) > 0 ? tope : d.max(BigDecimal.ZERO);
    }

    private static final Comparator<Regla> DESEMPATE = Comparator.comparing(Regla::hasta)
            .thenComparing(Regla::creadoEn, Comparator.nullsLast(Comparator.naturalOrder()));

    /**
     * Resuelve cada línea: con descuento manual, ese; con precio distinto del base, sin promoción; si no, la
     * promoción vigente de mayor descuento comparada con el descuento de personal (gana el mayor; el empate,
     * el de personal).
     */
    public static List<Salida> resolver(List<Entrada> lineas, List<Regla> candidatas, UUID sedeId, LocalDate fecha,
                                        Map<UUID, UUID> padres) {
        return resolver(lineas, candidatas, new Contexto(sedeId, fecha, null, null, null), padres);
    }

    /**
     * Como el anterior, con canal y horario. Las promociones con cupo o máximo por pedido reparten sus unidades
     * entre las líneas en orden: una línea solo recibe la promoción en las unidades que quedan, y compite por el
     * mayor descuento con lo que esas unidades descuentan.
     */
    public static List<Salida> resolver(List<Entrada> lineas, List<Regla> candidatas, Contexto contexto,
                                        Map<UUID, UUID> padres) {
        List<Regla> vigentes = candidatas.stream().filter(r -> rige(r, contexto)).toList();
        Map<UUID, BigDecimal> asignadas = new HashMap<>();
        List<Salida> salidas = new ArrayList<>();
        for (Entrada l : lineas) {
            if (l.descuentoManual() != null) {
                salidas.add(new Salida(l.descuentoManual(), null, PromocionesVenta.ORIGEN_MANUAL));
                continue;
            }
            BigDecimal personal = l.descuentoPersonal();
            Salida sinPromocion = personal != null
                    ? new Salida(personal, null, PromocionesVenta.ORIGEN_PERSONAL)
                    : new Salida(BigDecimal.ZERO.setScale(2), null, PromocionesVenta.ORIGEN_NINGUNO);
            if (l.precioUnitario() != null && l.precioUnitario().compareTo(l.precioBase()) != 0) {
                salidas.add(sinPromocion);
                continue;
            }
            Regla mejor = null;
            BigDecimal mayor = BigDecimal.ZERO;
            BigDecimal unidades = null;
            for (Regla r : vigentes) {
                if (!alcanza(r, l.productoId(), l.categoriaId(), l.modeloId(), padres)) continue;
                BigDecimal u = l.cantidad();
                BigDecimal t = tope(r, asignadas, contexto.cupoRestante());
                if (t != null) u = u.min(t);
                if (u.signum() <= 0) continue;
                BigDecimal d = descuento(r, u, l.precioBase());
                if (d.signum() <= 0) continue;
                int cmp = d.compareTo(mayor);
                if (cmp > 0 || (cmp == 0 && mejor != null && DESEMPATE.compare(r, mejor) < 0)) {
                    mejor = r;
                    mayor = d;
                    unidades = u;
                }
            }
            if (mejor == null || (personal != null && personal.compareTo(mayor) >= 0)) {
                salidas.add(sinPromocion);
            } else {
                asignadas.merge(mejor.id(), unidades, BigDecimal::add);
                salidas.add(new Salida(mayor, mejor, PromocionesVenta.ORIGEN_PROMOCION, unidades));
            }
        }
        return salidas;
    }
}
