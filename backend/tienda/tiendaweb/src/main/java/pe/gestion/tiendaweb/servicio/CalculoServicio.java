package pe.gestion.tiendaweb.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.almacenes.AlmacenesApi;
import pe.gestion.almacenes.AlmacenesApi.AlmacenInfo;
import pe.gestion.catalogo.CatalogoApi.ProductoInfo;
import pe.gestion.compartido.api.PromocionesVenta;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.inventario.InventarioApi;
import pe.gestion.tiendaweb.datos.Pedidos;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.RecojoRepositorio;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.TiendaRepositorio;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.ZonaRepositorio;
import pe.gestion.tiendaweb.datos.Tienda;
import pe.gestion.tiendaweb.datos.Tienda.Recojo;
import pe.gestion.tiendaweb.datos.Tienda.TiendaWeb;
import pe.gestion.tiendaweb.datos.Tienda.Zona;

/**
 * Precios, disponibilidad y cálculo del carrito con las mismas reglas de la venta detallada: precio base del
 * catálogo, promoción del día y cupón, con la sede de la forma de entrega. No guarda nada.
 */
@Service
public class CalculoServicio {

    /** Unidades que se venden en fracciones: se muestran disponibles con cualquier cantidad positiva. */
    static final Set<String> UNIDADES_FRACCIONARIAS = Set.of("KG", "GR", "LT", "ML", "MT", "CM");

    public static final String DISPONIBLE = "DISPONIBLE";
    public static final String ULTIMAS_UNIDADES = "ULTIMAS_UNIDADES";
    public static final String AGOTADO = "AGOTADO";

    /** Forma de entrega pedida: RECOJO con su sede o DELIVERY con su zona. */
    public record Entrega(String tipo, UUID sedeId, UUID zonaId) {}

    /** Forma de entrega activa de la tienda con la sede y el almacén que la atienden. */
    public record FormaEntrega(String tipo, UUID sedeId, String sede, UUID zonaId, String zona, UUID almacenId,
                               BigDecimal costoEnvio, BigDecimal minimo) {}

    /** Lo que ve el visitante: estado y, en modo CANTIDAD por debajo del umbral, la cantidad. */
    public record Disponibilidad(String estado, BigDecimal cantidad) {}

    /**
     * Precio en un canal. En una oferta relámpago: el fin de su vigencia y de su horario, y las unidades restantes
     * del cupo si la tienda las muestra.
     */
    public record PrecioCanal(String canal, BigDecimal vigente, UUID promocionId, String promocion,
                              LocalDate ofertaHasta, LocalTime ofertaHoraFin, BigDecimal cupoRestante) {}

    /**
     * Precio base y vigente en el canal principal de la tienda. {@code canales} lista el precio de cada canal
     * habilitado solo cuando difieren entre ellos.
     */
    public record Precio(BigDecimal base, BigDecimal vigente, UUID promocionId, String promocion,
                         LocalDate ofertaHasta, LocalTime ofertaHoraFin, BigDecimal cupoRestante,
                         List<PrecioCanal> canales) {

        public Precio(BigDecimal base, BigDecimal vigente, UUID promocionId, String promocion) {
            this(base, vigente, promocionId, promocion, null, null, null, null);
        }
    }

    public record LineaEntrada(UUID productoId, BigDecimal cantidad) {}

    public record LineaCalculada(UUID productoId, String codigo, String nombre, String unidad, BigDecimal cantidad,
                                 BigDecimal precioBase, BigDecimal precioUnitario, BigDecimal descuento,
                                 BigDecimal subtotal, String origen, UUID promocionId, String promocion,
                                 Disponibilidad disponibilidad,
                                 @com.fasterxml.jackson.annotation.JsonIgnore BigDecimal disponible,
                                 boolean valida, String motivo,
                                 String advertencia, Integer maximo) {}

    public record CuponCalculado(UUID cuponId, String codigo, boolean aplicado, String motivo, BigDecimal falta,
                                 BigDecimal descuento) {}

    public record Calculo(FormaEntrega entrega, List<LineaCalculada> lineas, BigDecimal subtotal,
                          BigDecimal descuento, CuponCalculado cupon, BigDecimal descuentoCupon, BigDecimal costoEnvio,
                          BigDecimal total, boolean minimoAlcanzado, BigDecimal faltaMinimo) {

        public List<LineaCalculada> validas() {
            return lineas.stream().filter(LineaCalculada::valida).toList();
        }
    }

    private static final BigDecimal CERO = BigDecimal.ZERO.setScale(2);

    private final TiendaRepositorio tiendas;
    private final RecojoRepositorio recojos;
    private final ZonaRepositorio zonas;
    private final SedeConsulta sedes;
    private final AlmacenesApi almacenes;
    private final InventarioApi inventario;
    private final ObjectProvider<PromocionesVenta> promociones;
    private ObjectProvider<pe.gestion.compartido.api.PreciosConsulta> preciosSede;

    @org.springframework.beans.factory.annotation.Autowired
    void setPreciosSede(ObjectProvider<pe.gestion.compartido.api.PreciosConsulta> preciosSede) {
        this.preciosSede = preciosSede;
    }

    /** Precios propios de la sede de entrega; los productos sin precio de sede usan su precio base. */
    private Map<UUID, BigDecimal> preciosDeSede(UUID sede, Collection<UUID> productos) {
        pe.gestion.compartido.api.PreciosConsulta c = preciosSede == null ? null : preciosSede.getIfAvailable();
        return c == null ? Map.of() : c.preciosDeSede(sede, productos);
    }

    CalculoServicio(TiendaRepositorio tiendas, RecojoRepositorio recojos, ZonaRepositorio zonas, SedeConsulta sedes,
                    AlmacenesApi almacenes, InventarioApi inventario, ObjectProvider<PromocionesVenta> promociones) {
        this.tiendas = tiendas;
        this.recojos = recojos;
        this.zonas = zonas;
        this.sedes = sedes;
        this.almacenes = almacenes;
        this.inventario = inventario;
        this.promociones = promociones;
    }

    static BigDecimal dinero(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    /** Configuración de la tienda; vacía (por defecto) si nunca se configuró. */
    @Transactional(readOnly = true)
    public TiendaWeb tienda() {
        return tiendas.findById((short) 1).orElseGet(TiendaWeb::new);
    }

    /** Formas de entrega activas: recojo en sedes activas y zonas activas, con almacén activo. */
    @Transactional(readOnly = true)
    public List<FormaEntrega> formas() {
        List<FormaEntrega> r = new ArrayList<>();
        List<Recojo> rs = recojos.findAll();
        List<Zona> zs = zonas.findAllByOrderByNombreAsc().stream().filter(z -> z.activo).toList();
        Set<UUID> ids = new LinkedHashSet<>();
        rs.forEach(x -> ids.add(x.almacenId));
        zs.forEach(x -> ids.add(x.almacenId));
        Map<UUID, AlmacenInfo> alm = almacenes.almacenes(ids);
        for (Recojo x : rs) {
            AlmacenInfo a = alm.get(x.almacenId);
            if (a == null || !a.activo() || !sedes.activa(x.sedeId)) continue;
            r.add(new FormaEntrega(Pedidos.RECOJO, x.sedeId, sedes.nombre(x.sedeId), null, null, x.almacenId, CERO, null));
        }
        for (Zona z : zs) {
            AlmacenInfo a = alm.get(z.almacenId);
            if (a == null || !a.activo() || !sedes.activa(z.sedeId)) continue;
            r.add(new FormaEntrega(Pedidos.DELIVERY, z.sedeId, sedes.nombre(z.sedeId), z.id, z.nombre, z.almacenId,
                    dinero(z.costoEnvio), z.minimo == null ? null : dinero(z.minimo)));
        }
        return r;
    }

    /** La forma de entrega pedida entre las activas, o 400 en el campo {@code entrega}. */
    public static FormaEntrega forma(Entrega e, List<FormaEntrega> formas) {
        if (e == null || e.tipo() == null) {
            throw ErrorNegocio.validacion("entrega", "Indica la forma de entrega");
        }
        return switch (e.tipo()) {
            case Pedidos.RECOJO -> formas.stream()
                    .filter(f -> Pedidos.RECOJO.equals(f.tipo()) && f.sedeId().equals(e.sedeId())).findFirst()
                    .orElseThrow(() -> ErrorNegocio.validacion("entrega.sedeId", "La sede no tiene recojo habilitado"));
            case Pedidos.DELIVERY -> formas.stream()
                    .filter(f -> Pedidos.DELIVERY.equals(f.tipo()) && f.zonaId().equals(e.zonaId())).findFirst()
                    .orElseThrow(() -> ErrorNegocio.validacion("entrega.zonaId", "La zona de delivery no está activa"));
            default -> throw ErrorNegocio.validacion("entrega.tipo", "La forma de entrega es RECOJO o DELIVERY");
        };
    }

    private UUID sedePrecios(FormaEntrega entrega, List<FormaEntrega> formas) {
        if (entrega != null) return entrega.sedeId();
        return formas.isEmpty() ? sedes.principal() : formas.get(0).sedeId();
    }

    private PromocionesVenta motor() {
        PromocionesVenta m = promociones.getIfAvailable();
        return m != null && m.disponible() ? m : null;
    }

    /** Canal del cálculo: el elegido si la tienda lo tiene habilitado o, si no, el primero habilitado. */
    public static String canal(TiendaWeb t, String elegido) {
        if (elegido != null && t.canales != null && t.canales.contains(elegido)) return elegido;
        return t.canales == null || t.canales.isEmpty() ? Tienda.WHATSAPP : t.canales.get(0);
    }

    /**
     * Precio base y vigente de cada producto con la promoción del día, calculado una unidad por producto en cada canal
     * habilitado de la tienda. El vigente es el del primer canal; si los canales difieren, se listan todos.
     */
    @Transactional(readOnly = true)
    public Map<UUID, Precio> precios(TiendaWeb t, Collection<ProductoInfo> productos, FormaEntrega entrega,
                                     List<FormaEntrega> formas) {
        UUID sede = sedePrecios(entrega, formas);
        Map<UUID, BigDecimal> deSede = preciosDeSede(sede, productos.stream().map(ProductoInfo::id).toList());
        PromocionesVenta m = motor();
        OffsetDateTime ahora = OffsetDateTime.now();
        List<String> canales = t.canales == null || t.canales.isEmpty() ? List.of(Tienda.WHATSAPP) : t.canales;
        Map<UUID, Map<String, PromocionesVenta.LineaResultado>> calculos = new HashMap<>();
        Set<UUID> promocionIds = new LinkedHashSet<>();
        if (m != null) {
            for (ProductoInfo p : productos) {
                Map<String, PromocionesVenta.LineaResultado> porCanal = new LinkedHashMap<>();
                for (String canal : canales) {
                    PromocionesVenta.LineaResultado l = m.calcular(sede, ahora, List.of(new PromocionesVenta.Linea(
                            p.id(), BigDecimal.ONE, dinero(deSede.getOrDefault(p.id(), p.precio())), null, null, null)),
                            null, canal).lineas().get(0);
                    boolean promo = PromocionesVenta.ORIGEN_PROMOCION.equals(l.origen()) && l.descuento().signum() > 0;
                    porCanal.put(canal, promo ? l : null);
                    if (promo) promocionIds.add(l.promocionId());
                }
                calculos.put(p.id(), porCanal);
            }
        }
        Map<UUID, PromocionesVenta.Oferta> ofertas = m == null ? Map.of() : m.ofertas(promocionIds);
        Map<UUID, Precio> r = new HashMap<>();
        for (ProductoInfo p : productos) {
            BigDecimal base = dinero(deSede.getOrDefault(p.id(), p.precio()));
            Map<String, PromocionesVenta.LineaResultado> porCanal = calculos.get(p.id());
            if (porCanal == null) {
                r.put(p.id(), new Precio(base, base, null, null));
                continue;
            }
            List<PrecioCanal> pcs = new ArrayList<>();
            porCanal.forEach((canal, l) -> pcs.add(precioCanal(t, canal, base, l, ofertas)));
            PrecioCanal primero = pcs.get(0);
            boolean difieren = pcs.stream().anyMatch(x -> x.vigente().compareTo(primero.vigente()) != 0);
            r.put(p.id(), new Precio(base, primero.vigente(), primero.promocionId(), primero.promocion(),
                    primero.ofertaHasta(), primero.ofertaHoraFin(), primero.cupoRestante(), difieren ? pcs : null));
        }
        return r;
    }

    private static PrecioCanal precioCanal(TiendaWeb t, String canal, BigDecimal base,
                                           PromocionesVenta.LineaResultado l, Map<UUID, PromocionesVenta.Oferta> ofertas) {
        if (l == null) return new PrecioCanal(canal, base, null, null, null, null, null);
        PromocionesVenta.Oferta o = ofertas.get(l.promocionId());
        return new PrecioCanal(canal, dinero(base.subtract(l.descuento())), l.promocionId(), l.promocion(),
                o == null ? null : o.hasta(), o == null ? null : o.horaHasta(),
                o == null || !t.mostrarCupo ? null : o.restante());
    }

    /**
     * Disponible de cada producto: en el almacén de la entrega o, sin entrega, el mayor entre los almacenes de las
     * formas activas. Stock menos reservas vigentes.
     */
    @Transactional(readOnly = true)
    public Map<UUID, BigDecimal> disponibles(Collection<UUID> productoIds, FormaEntrega entrega,
                                             List<FormaEntrega> formas) {
        Map<UUID, BigDecimal> r = new HashMap<>();
        if (productoIds.isEmpty()) return r;
        Set<UUID> almacenesConsulta = new LinkedHashSet<>();
        if (entrega != null) {
            almacenesConsulta.add(entrega.almacenId());
        } else {
            formas.forEach(f -> almacenesConsulta.add(f.almacenId()));
        }
        for (UUID p : productoIds) r.put(p, BigDecimal.ZERO);
        for (UUID a : almacenesConsulta) {
            inventario.disponibles(a, productoIds).forEach((p, d) -> r.merge(p, d, BigDecimal::max));
        }
        return r;
    }

    public static Disponibilidad mostrar(BigDecimal disponible, String unidad, TiendaWeb t) {
        if (disponible == null || disponible.signum() <= 0) return new Disponibilidad(AGOTADO, null);
        if (unidad != null && UNIDADES_FRACCIONARIAS.contains(unidad)) return new Disponibilidad(DISPONIBLE, null);
        BigDecimal umbral = BigDecimal.valueOf(t.umbral);
        return switch (t.modoDisponibilidad) {
            case Tienda.SOLO_ESTADO -> new Disponibilidad(DISPONIBLE, null);
            case Tienda.CANTIDAD -> new Disponibilidad(DISPONIBLE,
                    disponible.compareTo(umbral) <= 0 ? disponible.stripTrailingZeros() : null);
            default -> new Disponibilidad(disponible.compareTo(umbral) <= 0 ? ULTIMAS_UNIDADES : DISPONIBLE, null);
        };
    }

    private static boolean cantidadValida(BigDecimal cantidad, String unidad) {
        if (cantidad == null || cantidad.signum() <= 0) return false;
        BigDecimal c = cantidad.stripTrailingZeros();
        if (c.scale() > 3) return false;
        return UNIDADES_FRACCIONARIAS.contains(unidad) || c.scale() <= 0;
    }

    /**
     * Calcula el carrito: líneas no publicadas o con cantidad inválida quedan como no válidas; las demás llevan
     * precio, promoción, disponibilidad y la advertencia de cantidad máxima o de stock. Luego el cupón, el envío,
     * el total y el pedido mínimo de la zona.
     */
    @Transactional(readOnly = true)
    public Calculo calcular(TiendaWeb t, Vitrina.Contenido vitrina, List<LineaEntrada> entrada, FormaEntrega entrega,
                            List<FormaEntrega> formas, String cupon, OffsetDateTime momento, String canal) {
        if (entrada == null || entrada.isEmpty() || entrada.size() > 50) {
            throw ErrorNegocio.validacion("lineas", "El carrito tiene de 1 a 50 líneas");
        }
        List<UUID> validos = new ArrayList<>();
        for (LineaEntrada l : entrada) {
            ProductoInfo p = l.productoId() == null ? null : vitrina.productos().get(l.productoId());
            if (p != null && cantidadValida(l.cantidad(), p.unidad())) validos.add(p.id());
        }
        Map<UUID, BigDecimal> disp = disponibles(validos, entrega, formas);
        Map<UUID, BigDecimal> deSede = preciosDeSede(sedePrecios(entrega, formas), validos);
        // Cantidad pedida por producto, por si el mismo producto viene en dos líneas.
        Map<UUID, BigDecimal> pedido = new HashMap<>();

        List<PromocionesVenta.Linea> entradas = new ArrayList<>();
        List<Integer> posiciones = new ArrayList<>();
        List<LineaCalculada> lineas = new ArrayList<>();
        for (LineaEntrada l : entrada) {
            ProductoInfo p = l.productoId() == null ? null : vitrina.productos().get(l.productoId());
            if (p == null) {
                lineas.add(new LineaCalculada(l.productoId(), null, null, null, l.cantidad(), null, null, null, null,
                        null, null, null, null, null, false, "NO_DISPONIBLE", null, null));
                continue;
            }
            if (!cantidadValida(l.cantidad(), p.unidad())) {
                lineas.add(new LineaCalculada(p.id(), p.codigo(), p.nombre(), p.unidad(), l.cantidad(), null, null,
                        null, null, null, null, null, null, null, false, "CANTIDAD_INVALIDA", null, null));
                continue;
            }
            pedido.merge(p.id(), l.cantidad(), BigDecimal::add);
            posiciones.add(lineas.size());
            lineas.add(null);
            entradas.add(new PromocionesVenta.Linea(p.id(), l.cantidad(), dinero(deSede.getOrDefault(p.id(), p.precio())),
                    null, null, null));
        }

        PromocionesVenta m = motor();
        PromocionesVenta.Resultado res = null;
        boolean conCupon = cupon != null && !cupon.isBlank();
        if (m != null && !entradas.isEmpty()) {
            res = m.calcular(sedePrecios(entrega, formas), momento, entradas, conCupon ? cupon.trim() : null,
                    canal(t, canal));
        }
        // Una línea cuya oferta alcanza solo algunas unidades (cupo o máximo por pedido) se parte en dos líneas.
        List<PromocionesVenta.Parte> partes = new ArrayList<>();
        if (res != null) {
            partes.addAll(PromocionesVenta.partir(entradas, res));
        } else {
            for (int i = 0; i < entradas.size(); i++) partes.add(new PromocionesVenta.Parte(i, entradas.get(i), null));
        }
        List<LineaCalculada> extra = new ArrayList<>();
        BigDecimal subtotal = CERO;
        BigDecimal descuento = CERO;
        BigDecimal maximo = BigDecimal.valueOf(t.cantidadMaxima);
        int anterior = -1;
        for (PromocionesVenta.Parte parte : partes) {
            int i = parte.indice();
            PromocionesVenta.Linea e = parte.linea();
            ProductoInfo p = vitrina.productos().get(e.productoId());
            PromocionesVenta.LineaResultado lr = parte.resultado();
            BigDecimal bruto = dinero(e.cantidad().multiply(e.precioBase()));
            BigDecimal desc = lr == null ? CERO : dinero(lr.descuento());
            String origen = lr == null ? PromocionesVenta.ORIGEN_NINGUNO : lr.origen();
            boolean promo = lr != null && PromocionesVenta.ORIGEN_PROMOCION.equals(lr.origen());
            BigDecimal d = disp.getOrDefault(p.id(), BigDecimal.ZERO);
            String advertencia = null;
            Integer max = null;
            if (pedido.get(p.id()).compareTo(maximo) > 0) {
                advertencia = "CANTIDAD_MAXIMA";
                max = t.cantidadMaxima;
            } else if (pedido.get(p.id()).compareTo(d) > 0) {
                advertencia = "SIN_STOCK";
            }
            LineaCalculada calculada = new LineaCalculada(p.id(), p.codigo(), p.nombre(), p.unidad(), e.cantidad(),
                    e.precioBase(), e.precioBase(), desc, bruto.subtract(desc), origen,
                    promo ? lr.promocionId() : null, promo ? lr.promocion() : null, mostrar(d, p.unidad(), t), d,
                    true, null, advertencia, max);
            if (i == anterior) {
                // Segunda parte de una línea partida: va justo después de la primera.
                extra.add(calculada);
                lineas.add(posiciones.get(i) + extra.size(), calculada);
            } else {
                lineas.set(posiciones.get(i) + extra.size(), calculada);
            }
            anterior = i;
            subtotal = subtotal.add(bruto);
            descuento = descuento.add(desc);
        }

        CuponCalculado cuponCalc = null;
        BigDecimal descuentoCupon = CERO;
        if (conCupon) {
            PromocionesVenta.CuponResultado c = res == null ? null : res.cupon();
            if (c == null) {
                cuponCalc = new CuponCalculado(null, cupon.trim(), false, m == null ? "NO_DISPONIBLE" : "SIN_PRODUCTOS",
                        null, CERO);
            } else {
                cuponCalc = new CuponCalculado(c.cuponId(), c.codigo(), c.valido(), c.motivo(), c.falta(),
                        c.valido() ? dinero(c.descuento()) : CERO);
                descuentoCupon = cuponCalc.descuento();
            }
        }
        BigDecimal envio = entrega == null ? CERO : entrega.costoEnvio();
        BigDecimal neto = subtotal.subtract(descuento).subtract(descuentoCupon);
        BigDecimal total = entradas.isEmpty() ? CERO : neto.add(envio);
        boolean alcanza = true;
        BigDecimal falta = null;
        if (entrega != null && entrega.minimo() != null && neto.compareTo(entrega.minimo()) < 0) {
            alcanza = false;
            falta = entrega.minimo().subtract(neto);
        }
        return new Calculo(entrega, lineas, subtotal, descuento, cuponCalc, descuentoCupon,
                entradas.isEmpty() ? CERO : envio, total, alcanza, falta);
    }
}
