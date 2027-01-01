package pe.gestion.simuladores.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.catalogo.CatalogoApi.ProductoInfo;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.inventario.InventarioApi;
import pe.gestion.precios.PreciosApi;
import pe.gestion.precios.PreciosApi.PromocionDatos;
import pe.gestion.precios.PreciosApi.PromocionInfo;
import pe.gestion.precios.PreciosApi.PromocionSimulada;
import pe.gestion.simuladores.calculo.AprendizajeAumento;
import pe.gestion.simuladores.calculo.AprendizajeAumento.PromocionPasada;
import pe.gestion.simuladores.calculo.SimuladorCampana;
import pe.gestion.simuladores.calculo.SimuladorPrecio;
import pe.gestion.simuladores.calculo.SimuladorPromocion;
import pe.gestion.simuladores.servicio.ConfiguracionSimuladores.Periodo;
import pe.gestion.ventas.VentasApi;
import pe.gestion.ventas.VentasApi.LineaVendida;

/** Simulaciones de una promoción y de un cambio de precio con las ventas de un período base. */
@Service
public class SimulacionServicio {

    public static final String ORIGEN_MANUAL = "MANUAL";
    public static final String ORIGEN_HISTORIAL = "HISTORIAL";
    private static final BigDecimal CIEN = BigDecimal.valueOf(100);
    private static final BigDecimal MIL = BigDecimal.valueOf(1000);
    /** Días máximos de una promoción o campaña simulada, como el período base. */
    static final int MAX_DIAS_SIMULADOS = 366;

    public record PromocionSolicitud(PromocionDatos promocion, LocalDate baseDesde, LocalDate baseHasta,
                                     BigDecimal aumento) {}

    public record PrecioSolicitud(List<UUID> productoIds, UUID categoriaId, BigDecimal precio, BigDecimal porcentaje,
                                  BigDecimal variacionUnidades, LocalDate desde, LocalDate baseDesde,
                                  LocalDate baseHasta) {}

    public record PromocionResumen(String nombre, String tipo, LocalDate desde, LocalDate hasta) {}

    /**
     * {@code canales}: los de la promoción (vacío = todos); {@code porCanal}: el total de cada canal con ventas en el
     * período base (o de cada canal de la promoción); {@code cupo}: si la promoción tiene cupo, cuántas unidades
     * llevan la oferta y si se agota, en qué día.
     */
    public record SimulacionPromocion(PromocionResumen promocion, LocalDate baseDesde, LocalDate baseHasta,
                                      int diasBase, int diasPromocion, BigDecimal aumento, String origenAumento,
                                      String nivelAprendizaje, List<AprendizajeAumento.Usada> promocionesUsadas,
                                      boolean sinHistorial, List<SimuladorPromocion.ProductoSimulado> productos,
                                      SimuladorPromocion.Total total, List<String> canales,
                                      Map<String, SimuladorPromocion.Total> porCanal,
                                      SimuladorPromocion.Cupo cupo) {}

    public record CampanaSolicitud(UUID campanaId, LocalDate baseDesde, LocalDate baseHasta, BigDecimal aumento) {}

    public record CampanaResumen(UUID id, String codigo, String nombre, LocalDate desde, LocalDate hasta,
                                 List<String> canales) {}

    public record SimulacionCampana(CampanaResumen campana, LocalDate baseDesde, LocalDate baseHasta, int diasBase,
                                    int diasCampana, BigDecimal aumento, String origenAumento,
                                    String nivelAprendizaje, List<AprendizajeAumento.Usada> promocionesUsadas,
                                    boolean sinHistorial, SimuladorCampana.Resultado resultado) {}

    public record SimulacionPrecio(LocalDate desde, LocalDate baseDesde, LocalDate baseHasta, int diasBase,
                                   BigDecimal variacionUnidades, List<SimuladorPrecio.ProductoSimulado> productos,
                                   SimuladorPrecio.Total total) {}

    private final ConfiguracionSimuladores configuracion;
    private final PreciosApi precios;
    private final VentasApi ventas;
    private final CatalogoApi catalogo;
    private final InventarioApi inventario;

    SimulacionServicio(ConfiguracionSimuladores configuracion, PreciosApi precios, VentasApi ventas,
                       CatalogoApi catalogo, InventarioApi inventario) {
        this.configuracion = configuracion;
        this.precios = precios;
        this.ventas = ventas;
        this.catalogo = catalogo;
        this.inventario = inventario;
    }

    private static void rango(String campo, BigDecimal valor, BigDecimal min, BigDecimal max) {
        if (valor != null && (valor.compareTo(min) < 0 || valor.compareTo(max) > 0)) {
            throw ErrorNegocio.validacion(campo, "Debe estar entre " + min.toPlainString() + " % y "
                    + max.toPlainString() + " %");
        }
    }

    // ---------- Promoción ----------

    @Transactional(readOnly = true)
    public SimulacionPromocion promocion(PromocionSolicitud s) {
        if (s == null || s.promocion() == null) {
            throw ErrorNegocio.validacion("promocion", "Indique la promoción a simular");
        }
        rango("aumento", s.aumento(), CIEN.negate(), MIL);
        PromocionSimulada promo = precios.validarPromocion(s.promocion());
        exigirDias(promo.desde(), promo.hasta(), "promocion.hasta");
        Periodo base = configuracion.periodo(s.baseDesde(), s.baseHasta());
        Set<UUID> alcanzados = precios.productosAlcanzados(promo, null);
        if (alcanzados.isEmpty()) {
            throw ErrorNegocio.validacion("promocion", "La promoción no alcanza ningún producto activo");
        }
        int diasPromocion = SimuladorPromocion.diasQueRige(promo.desde(), promo.hasta(), promo::rigeEl);
        // Solo las ventas de los canales de la promoción (vacío = todos).
        Collection<String> canales = promo.canales().isEmpty() ? null : promo.canales();
        Aumento a = aumento(s.aumento(), alcanzados, canales);

        // Ventas del período base de los productos alcanzados (en las sedes de la promoción, si tiene), por canal.
        Map<UUID, BigDecimal> unidades = new HashMap<>();
        Map<UUID, List<BigDecimal>> cantidades = new HashMap<>();
        Map<String, Map<UUID, BigDecimal>> unidadesCanal = new java.util.TreeMap<>();
        Map<String, Map<UUID, List<BigDecimal>>> cantidadesCanal = new HashMap<>();
        if (canales != null) canales.forEach(c -> unidadesCanal.put(c, new HashMap<>()));
        for (LineaVendida l : ventas.lineasVendidas(base.desde(), base.hasta(), null, alcanzados, canales)) {
            if (!promo.sedes().isEmpty() && !promo.sedes().contains(l.sedeId())) continue;
            unidades.merge(l.productoId(), l.cantidad(), BigDecimal::add);
            cantidades.computeIfAbsent(l.productoId(), k -> new ArrayList<>()).add(l.cantidad());
            unidadesCanal.computeIfAbsent(l.canal(), k -> new HashMap<>())
                    .merge(l.productoId(), l.cantidad(), BigDecimal::add);
            cantidadesCanal.computeIfAbsent(l.canal(), k -> new HashMap<>())
                    .computeIfAbsent(l.productoId(), k -> new ArrayList<>()).add(l.cantidad());
        }
        Map<UUID, ProductoInfo> productos = catalogo.productos(alcanzados);
        Map<UUID, BigDecimal> costos = precios.costosBase(alcanzados);
        java.util.function.BiFunction<Map<UUID, BigDecimal>, Map<UUID, List<BigDecimal>>,
                List<SimuladorPromocion.Producto>> entradas = (u, c) -> productos.values().stream()
                .sorted(Comparator.comparing(ProductoInfo::codigo))
                .map(p -> new SimuladorPromocion.Producto(p.id(), p.codigo(), p.nombre(), p.precio(), costos.get(p.id()),
                        u.getOrDefault(p.id(), BigDecimal.ZERO), c.getOrDefault(p.id(), List.of())))
                .toList();
        java.util.function.BiFunction<BigDecimal, BigDecimal, BigDecimal> descuento = descuento(promo);
        SimuladorPromocion.Resultado r = SimuladorPromocion.simular(entradas.apply(unidades, cantidades), base.dias(),
                diasPromocion, a.aumento(), descuento);
        Map<String, SimuladorPromocion.Resultado> canalesSimulados = new LinkedHashMap<>();
        unidadesCanal.forEach((canal, u) -> canalesSimulados.put(canal, SimuladorPromocion.simular(entradas.apply(u,
                cantidadesCanal.getOrDefault(canal, Map.of())), base.dias(), diasPromocion, a.aumento(), descuento)));

        // Cupo: solo esa cantidad de las unidades estimadas lleva la oferta. En cada canal se reduce producto por
        // producto en la proporción de toda la promoción, como en el total (cambio margen-ventas-sin-costo, D6).
        SimuladorPromocion.ConCupo conCupo = SimuladorPromocion.limitarCupo(r, promo.cupo(),
                diasQueRige(promo.desde(), promo.hasta(), promo::rigeEl));
        if (conCupo.cupo() != null && conCupo.cupo().agotado()) {
            BigDecimal k = SimuladorPromocion.proporcionCupo(promo.cupo(), conCupo.cupo().unidadesEstimadas());
            canalesSimulados.replaceAll((canal, x) -> SimuladorPromocion.conDescuento(x, k));
        }
        Map<String, SimuladorPromocion.Total> porCanal = new LinkedHashMap<>();
        canalesSimulados.forEach((canal, x) -> porCanal.put(canal, x.total()));
        r = conCupo.resultado();
        return new SimulacionPromocion(new PromocionResumen(promo.nombre(), promo.tipo(), promo.desde(), promo.hasta()),
                base.desde(), base.hasta(), base.dias(), diasPromocion, r.aumento(), a.origen(), a.nivel(),
                a.usadas(), a.sinHistorial(), r.productos(), r.total(),
                canales == null ? List.of() : List.copyOf(new java.util.TreeSet<>(canales)), porCanal, conCupo.cupo());
    }

    /** Aumento de la simulación: el manual o, con estimación por historial, el aprendido. */
    private record Aumento(BigDecimal aumento, String origen, String nivel, List<AprendizajeAumento.Usada> usadas,
                           boolean sinHistorial) {}

    private Aumento aumento(BigDecimal manual, Set<UUID> productos, Collection<String> canales) {
        if (ConfiguracionSimuladores.HISTORIAL.equals(configuracion.consultar().estimacion())) {
            Optional<AprendizajeAumento.Aprendido> aprendido = aprender(productos, canales);
            if (aprendido.isPresent()) {
                return new Aumento(aprendido.get().aumento(), ORIGEN_HISTORIAL, aprendido.get().nivel(),
                        aprendido.get().promociones(), false);
            }
            return new Aumento(manual == null ? BigDecimal.ZERO : manual, ORIGEN_MANUAL, null, List.of(), true);
        }
        return new Aumento(manual == null ? BigDecimal.ZERO : manual, ORIGEN_MANUAL, null, List.of(), false);
    }

    /** Descuento de la promoción en una línea, con el máximo por pedido como tope de unidades. */
    private java.util.function.BiFunction<BigDecimal, BigDecimal, BigDecimal> descuento(PromocionSimulada promo) {
        return (cantidad, precio) -> precios.descuento(promo,
                promo.maxPorPedido() == null ? cantidad : cantidad.min(promo.maxPorPedido()), precio);
    }

    /**
     * Lo simulado se arma por día (y por producto y canal): más de {@link #MAX_DIAS_SIMULADOS} días se rechaza antes
     * de armar nada (cambio limitar-rangos-y-ejecuciones).
     */
    private static void exigirDias(LocalDate desde, LocalDate hasta, String campo) {
        if (desde != null && hasta != null
                && java.time.temporal.ChronoUnit.DAYS.between(desde, hasta) + 1 > MAX_DIAS_SIMULADOS) {
            throw ErrorNegocio.validacion(campo, "Se simulan hasta " + MAX_DIAS_SIMULADOS + " días");
        }
    }

    private static List<LocalDate> diasQueRige(LocalDate desde, LocalDate hasta,
                                               java.util.function.Predicate<LocalDate> rige) {
        List<LocalDate> r = new ArrayList<>();
        for (LocalDate f = desde; !f.isAfter(hasta); f = f.plusDays(1)) {
            if (rige.test(f)) r.add(f);
        }
        return r;
    }

    // ---------- Campaña ----------

    /**
     * Simula una campaña: sus promociones activas a la vez, sobre sus productos (los que alcanzan sus promociones y
     * los destacados) y en sus canales, con el mayor descuento por línea.
     */
    @Transactional(readOnly = true)
    public SimulacionCampana campana(CampanaSolicitud s) {
        if (s == null || s.campanaId() == null) {
            throw ErrorNegocio.validacion("campanaId", "Indique la campaña a simular");
        }
        rango("aumento", s.aumento(), CIEN.negate(), MIL);
        PreciosApi.CampanaInfo c = precios.campana(s.campanaId())
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Campaña no encontrada"));
        exigirDias(c.desde(), c.hasta(), "campanaId");
        List<PromocionInfo> promos = c.promociones().stream().filter(p -> "ACTIVA".equals(p.estado())).toList();
        if (promos.isEmpty()) {
            throw ErrorNegocio.validacion("campanaId", "La campaña no tiene promociones activas para simular");
        }
        Periodo base = configuracion.periodo(s.baseDesde(), s.baseHasta());
        Collection<String> canales = c.canales().isEmpty() ? null : c.canales();
        Map<UUID, Set<UUID>> alcanzados = new HashMap<>();
        Set<UUID> ids = new LinkedHashSet<>(c.productos());
        for (PromocionInfo p : promos) {
            Set<UUID> a = precios.productosAlcanzados(p.regla(), null);
            alcanzados.put(p.id(), a);
            ids.addAll(a);
        }
        Map<UUID, ProductoInfo> productos = catalogo.productos(ids);
        if (productos.isEmpty()) {
            throw ErrorNegocio.validacion("campanaId", "La campaña no alcanza ningún producto activo");
        }
        Aumento a = aumento(s.aumento(), ids, canales);

        Map<UUID, Map<String, BigDecimal>> unidades = new HashMap<>();
        Map<UUID, List<BigDecimal>> cantidades = new HashMap<>();
        for (LineaVendida l : ventas.lineasVendidas(base.desde(), base.hasta(), null, ids, canales)) {
            if (!ids.contains(l.productoId())) continue;
            unidades.computeIfAbsent(l.productoId(), k -> new java.util.TreeMap<>())
                    .merge(l.canal(), l.cantidad(), BigDecimal::add);
            cantidades.computeIfAbsent(l.productoId(), k -> new ArrayList<>()).add(l.cantidad());
        }
        Map<UUID, BigDecimal> costos = precios.costosBase(ids);
        List<SimuladorCampana.Producto> entradas = productos.values().stream()
                .sorted(Comparator.comparing(ProductoInfo::codigo))
                .map(p -> new SimuladorCampana.Producto(p.id(), p.codigo(), p.nombre(), p.precio(), costos.get(p.id()),
                        unidades.getOrDefault(p.id(), Map.of()), cantidades.getOrDefault(p.id(), List.of())))
                .toList();
        List<SimuladorCampana.Promocion> reglas = promos.stream().map(p -> new SimuladorCampana.Promocion(p.id(),
                p.regla().nombre(), p.regla()::rigeEl, alcanzados.get(p.id()), p.regla().canales(),
                descuento(p.regla()), p.regla().cupo())).toList();
        List<LocalDate> dias = diasQueRige(c.desde(), c.hasta(), f -> true);
        SimuladorCampana.Resultado r = SimuladorCampana.simular(entradas, reglas, dias, base.dias(), a.aumento());
        return new SimulacionCampana(new CampanaResumen(c.id(), c.codigo(), c.nombre(), c.desde(), c.hasta(),
                canales == null ? List.of() : List.copyOf(new java.util.TreeSet<>(canales))), base.desde(),
                base.hasta(), base.dias(), dias.size(), a.aumento().setScale(2, RoundingMode.HALF_UP), a.origen(),
                a.nivel(), a.usadas(), a.sinHistorial(), r);
    }

    /**
     * Días hacia atrás en que debe haber empezado una promoción pasada para aprender de ella. Acota el recorrido día por
     * día y las ventas que se cargan (cambio limitar-rangos-y-ejecuciones, revisión de seguridad).
     */
    static final int VENTANA_APRENDIZAJE_DIAS = 366;

    /** Aumento aprendido de las promociones pasadas para los productos simulados. */
    private Optional<AprendizajeAumento.Aprendido> aprender(Set<UUID> simulados, Collection<String> canales) {
        LocalDate hoy = Fechas.hoy();
        int diasBase = configuracion.diasBase();
        LocalDate primerInicio = hoy.minusDays(VENTANA_APRENDIZAJE_DIAS);
        List<PromocionInfo> todas = precios.promociones().stream()
                .filter(p -> p.regla().desde().isBefore(hoy) && !p.regla().desde().isBefore(primerInicio)).toList();
        if (todas.isEmpty()) return Optional.empty();
        List<PromocionPasada> pasadas = todas.stream().map(p -> new PromocionPasada(p.id(), p.regla().nombre(),
                p.regla().desde(), p.regla().hasta(), p.regla()::rigeEl,
                precios.productosAlcanzados(p.regla(), null))).toList();
        LocalDate desde = pasadas.stream().map(PromocionPasada::desde).min(LocalDate::compareTo).orElseThrow()
                .minusDays(diasBase);
        Map<UUID, Map<LocalDate, BigDecimal>> porDia = new HashMap<>();
        for (LineaVendida l : ventas.lineasVendidas(desde, hoy.minusDays(1), null, null, canales)) {
            porDia.computeIfAbsent(l.productoId(), k -> new HashMap<>()).merge(l.fecha(), l.cantidad(), BigDecimal::add);
        }
        Map<UUID, UUID> categoriaDe = new HashMap<>();
        catalogo.activos().forEach(p -> {
            if (p.categoriaId() != null) categoriaDe.put(p.id(), p.categoriaId());
        });
        return AprendizajeAumento.aprender(pasadas, porDia, simulados, categoriaDe, hoy, diasBase);
    }

    // ---------- Precio ----------

    @Transactional(readOnly = true)
    public SimulacionPrecio precio(PrecioSolicitud s) {
        if (s == null) throw ErrorNegocio.validacion("productoIds", "Indique los productos o la categoría");
        boolean conProductos = s.productoIds() != null && !s.productoIds().isEmpty();
        if (conProductos == (s.categoriaId() != null)) {
            throw ErrorNegocio.validacion("productoIds", "Indique los productos o una categoría, no ambos");
        }
        if ((s.precio() == null) == (s.porcentaje() == null)) {
            throw ErrorNegocio.validacion("precio", "Indique el precio nuevo o un porcentaje, no ambos");
        }
        if (s.precio() != null && s.precio().signum() <= 0) {
            throw ErrorNegocio.validacion("precio", "El precio debe ser mayor que cero");
        }
        if (s.porcentaje() != null && s.porcentaje().compareTo(CIEN.negate()) <= 0) {
            throw ErrorNegocio.validacion("porcentaje", "El porcentaje debe ser mayor que −100 %");
        }
        rango("variacionUnidades", s.variacionUnidades(), CIEN.negate(), MIL);
        Periodo base = configuracion.periodo(s.baseDesde(), s.baseHasta());

        Collection<ProductoInfo> productos;
        if (conProductos) {
            Map<UUID, ProductoInfo> encontrados = catalogo.productos(new LinkedHashSet<>(s.productoIds()));
            for (UUID id : s.productoIds()) {
                if (!encontrados.containsKey(id)) {
                    throw ErrorNegocio.validacion("productoIds", "Producto no encontrado: " + id);
                }
            }
            productos = encontrados.values();
        } else {
            var categorias = catalogo.categorias();
            if (categorias.stream().noneMatch(c -> c.id().equals(s.categoriaId()))) {
                throw ErrorNegocio.validacion("categoriaId", "Categoría no encontrada");
            }
            Set<UUID> rama = RentabilidadServicio.conSubcategorias(s.categoriaId(), categorias);
            productos = catalogo.activos().stream().filter(p -> p.categoriaId() != null && rama.contains(p.categoriaId()))
                    .toList();
            if (productos.isEmpty()) {
                throw ErrorNegocio.validacion("categoriaId", "La categoría no tiene productos activos");
            }
        }
        Set<UUID> ids = productos.stream().map(ProductoInfo::id).collect(Collectors.toSet());
        Map<UUID, BigDecimal> unidades = new HashMap<>();
        ventas.lineasVendidas(base.desde(), base.hasta(), null, ids)
                .forEach(l -> unidades.merge(l.productoId(), l.cantidad(), BigDecimal::add));
        Map<UUID, BigDecimal> costos = precios.costosBase(ids);
        Map<UUID, BigDecimal> stock = inventario.stockTotal(ids);
        List<SimuladorPrecio.Producto> entradas = productos.stream()
                .sorted(Comparator.comparing(ProductoInfo::codigo))
                .map(p -> new SimuladorPrecio.Producto(p.id(), p.codigo(), p.nombre(), p.precio(),
                        s.precio() != null ? s.precio().setScale(2, RoundingMode.HALF_UP)
                                : p.precio().multiply(BigDecimal.ONE.add(s.porcentaje().divide(CIEN, 8,
                                        RoundingMode.HALF_UP))).setScale(2, RoundingMode.HALF_UP),
                        costos.get(p.id()), unidades.getOrDefault(p.id(), BigDecimal.ZERO), stock.get(p.id())))
                .toList();
        SimuladorPrecio.Resultado r = SimuladorPrecio.simular(entradas,
                s.variacionUnidades() == null ? BigDecimal.ZERO : s.variacionUnidades());
        return new SimulacionPrecio(s.desde(), base.desde(), base.hasta(), base.dias(), r.variacionUnidades(),
                r.productos(), r.total());
    }
}
