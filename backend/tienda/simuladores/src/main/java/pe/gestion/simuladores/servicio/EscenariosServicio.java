package pe.gestion.simuladores.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.precios.PreciosApi;
import pe.gestion.precios.PreciosApi.PromocionDatos;
import pe.gestion.precios.PreciosApi.PromocionSimulada;
import pe.gestion.simuladores.calculo.SimuladorCampana;
import pe.gestion.simuladores.calculo.SimuladorPrecio;
import pe.gestion.simuladores.calculo.SimuladorPromocion;
import pe.gestion.simuladores.datos.EscenarioRepositorio;
import pe.gestion.simuladores.datos.EscenarioSimulacion;
import pe.gestion.compartido.exportacion.Tabla;
import pe.gestion.simuladores.servicio.HistorialVentas.LineaCosteada;
import pe.gestion.simuladores.servicio.SimulacionServicio.CampanaSolicitud;
import pe.gestion.simuladores.servicio.SimulacionServicio.PrecioSolicitud;
import pe.gestion.simuladores.servicio.SimulacionServicio.SimulacionCampana;
import pe.gestion.simuladores.servicio.SimulacionServicio.PromocionSolicitud;
import pe.gestion.simuladores.servicio.SimulacionServicio.SimulacionPrecio;
import pe.gestion.simuladores.servicio.SimulacionServicio.SimulacionPromocion;

/** Escenarios guardados: resultado congelado, promoción creada desde el escenario y comparación con lo real. */
@Service
public class EscenariosServicio {

    public static final String PERMISO_PROMOCIONES = "PRECIOS:PROMOCIONES";
    private static final BigDecimal CIEN = BigDecimal.valueOf(100);

    public record Guardar(String nombre, String tipo, Map<String, Object> simulacion) {}

    public record CrearPromocion(String nombre) {}

    public record EscenarioResumen(UUID id, String nombre, String tipo, UUID promocionId, LocalDate desdePrecio,
                                   UUID creadoPor, OffsetDateTime creadoEn, UUID campanaId) {}

    public record EscenarioVista(UUID id, String nombre, String tipo, Map<String, Object> datos, Object resultado,
                                 UUID promocionId, LocalDate desdePrecio, UUID creadoPor, OffsetDateTime creadoEn,
                                 UUID campanaId) {}

    /** Estimado, real y desviación % (nula si lo estimado es 0). */
    public record Medida(BigDecimal estimado, BigDecimal real, BigDecimal desviacion) {}

    /**
     * {@code realSinCosto}: parte de lo vendido no tiene costo, y el margen real y su desviación quedan vacíos
     * (cambio margen-ventas-sin-costo). En el total, si le pasa a alguna fila.
     */
    public record FilaComparacion(UUID productoId, String codigo, String nombre, Medida unidades, Medida descuento,
                                  Medida ventaNeta, Medida margen, boolean realSinCosto) {}

    /**
     * Una fila de la comparación de una campaña por promoción ({@code clave} = id) o por canal (clave = canal).
     * {@code realSinCosto}: como en {@link FilaComparacion}.
     */
    public record FilaGrupo(String clave, String nombre, Medida unidades, Medida descuento, Medida ventaNeta,
                            Medida margen, boolean realSinCosto) {}

    /** {@code promociones} y {@code canales}: solo en los escenarios de campaña. */
    public record Comparacion(UUID escenarioId, String tipo, LocalDate desde, LocalDate hasta, int diasTranscurridos,
                              int diasTotales, boolean parcial, List<FilaComparacion> productos,
                              FilaComparacion total, List<FilaGrupo> promociones, List<FilaGrupo> canales) {}

    private final EscenarioRepositorio escenarios;
    private final SimulacionServicio simulacion;
    private final HistorialVentas historial;
    private final PreciosApi precios;
    private final ObjectMapper mapper;
    private final SedeConsulta sedes;

    EscenariosServicio(EscenarioRepositorio escenarios, SimulacionServicio simulacion, HistorialVentas historial,
                       PreciosApi precios, ObjectMapper mapper, SedeConsulta sedes) {
        this.sedes = sedes;
        this.escenarios = escenarios;
        this.simulacion = simulacion;
        this.historial = historial;
        this.precios = precios;
        this.mapper = mapper;
    }

    private Map<String, Object> mapa(Object valor) {
        return mapper.convertValue(valor, new TypeReference<Map<String, Object>>() {});
    }

    private EscenarioSimulacion entidad(UUID id) {
        return escenarios.findById(id).filter(e -> visible(e, tieneTodas()))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Escenario no encontrado"));
    }

    /** El resultado guarda cifras de ventas: lo ve quien tiene acceso a todas las sedes con que se calculó. */
    private boolean visible(EscenarioSimulacion e, boolean tieneTodas) {
        return tieneTodas || e.getSedes() != null && e.getSedes().stream().allMatch(sedes::tieneAcceso);
    }

    /** Tiene el permiso, o asignadas todas las sedes que existen (como en una empresa de una sola tienda). */
    private boolean tieneTodas() {
        return sedes.accesoTotal() || sedes.todas().stream().allMatch(s -> sedes.tieneAcceso(s.id()));
    }

    /** Lo vendido en las sedes con que se calculó el escenario, para comparar lo mismo con lo mismo. */
    private List<LineaCosteada> vendido(EscenarioSimulacion e, LocalDate desde, LocalDate hasta, Set<UUID> productos) {
        return historial.lineas(desde, hasta, null, productos).stream()
                .filter(l -> e.getSedes() == null || e.getSedes().contains(l.linea().sedeId())).toList();
    }

    private Object resultado(EscenarioSimulacion e) {
        return switch (e.getTipo()) {
            case EscenarioSimulacion.PROMOCION -> mapper.convertValue(e.getResultado(), SimulacionPromocion.class);
            case EscenarioSimulacion.CAMPANA -> mapper.convertValue(e.getResultado(), SimulacionCampana.class);
            default -> mapper.convertValue(e.getResultado(), SimulacionPrecio.class);
        };
    }

    private EscenarioVista vista(EscenarioSimulacion e) {
        return new EscenarioVista(e.getId(), e.getNombre(), e.getTipo(), e.getDatos(), resultado(e),
                e.getPromocionId(), e.getDesdePrecio(), e.getCreadoPor(), e.getCreadoEn(), e.getCampanaId());
    }

    // ---------- CRUD ----------

    @Transactional
    public EscenarioVista guardar(Guardar g) {
        if (g == null || g.nombre() == null || g.nombre().isBlank()) {
            throw ErrorNegocio.validacion("nombre", "El nombre es obligatorio");
        }
        String nombre = g.nombre().trim();
        if (nombre.length() > 120) {
            throw ErrorNegocio.validacion("nombre", "El nombre no puede pasar de 120 caracteres");
        }
        if (g.simulacion() == null) {
            throw ErrorNegocio.validacion("simulacion", "Indique los datos de la simulación");
        }
        EscenarioSimulacion e;
        if (EscenarioSimulacion.PROMOCION.equals(g.tipo())) {
            PromocionSolicitud s = convertir(g.simulacion(), PromocionSolicitud.class);
            SimulacionPromocion r = simulacion.promocion(s);
            e = new EscenarioSimulacion(nombre, EscenarioSimulacion.PROMOCION, mapa(s), mapa(r), null);
        } else if (EscenarioSimulacion.PRECIO.equals(g.tipo())) {
            PrecioSolicitud s = convertir(g.simulacion(), PrecioSolicitud.class);
            SimulacionPrecio r = simulacion.precio(s);
            e = new EscenarioSimulacion(nombre, EscenarioSimulacion.PRECIO, mapa(s), mapa(r), s.desde());
        } else if (EscenarioSimulacion.CAMPANA.equals(g.tipo())) {
            CampanaSolicitud s = convertir(g.simulacion(), CampanaSolicitud.class);
            SimulacionCampana r = simulacion.campana(s);
            e = new EscenarioSimulacion(nombre, EscenarioSimulacion.CAMPANA, mapa(s), mapa(r), null);
            e.setCampanaId(s.campanaId());
        } else {
            throw ErrorNegocio.validacion("tipo", "El tipo debe ser PROMOCION, PRECIO o CAMPANA");
        }
        e.setSedes(sedes.accesibles().map(List::copyOf).orElse(null));
        return vista(escenarios.saveAndFlush(e));
    }

    private <T> T convertir(Map<String, Object> datos, Class<T> tipo) {
        try {
            return mapper.convertValue(datos, tipo);
        } catch (IllegalArgumentException ex) {
            throw ErrorNegocio.validacion("simulacion", "Datos de simulación no válidos");
        }
    }

    @Transactional(readOnly = true)
    public List<EscenarioResumen> listar() {
        boolean tieneTodas = tieneTodas();
        return escenarios.findAllByOrderByCreadoEnDesc().stream().filter(e -> visible(e, tieneTodas)).map(e -> new EscenarioResumen(e.getId(),
                e.getNombre(), e.getTipo(), e.getPromocionId(), e.getDesdePrecio(), e.getCreadoPor(), e.getCreadoEn(),
                e.getCampanaId())).toList();
    }

    @Transactional(readOnly = true)
    public EscenarioVista consultar(UUID id) {
        return vista(entidad(id));
    }

    @Transactional
    public void eliminar(UUID id) {
        escenarios.delete(entidad(id));
    }

    // ---------- Promoción desde el escenario ----------

    @Transactional
    public EscenarioVista crearPromocion(UUID id, CrearPromocion c) {
        if (!UsuarioActual.permisos().contains(PERMISO_PROMOCIONES)) {
            throw new AccessDeniedException("Se requiere " + PERMISO_PROMOCIONES);
        }
        EscenarioSimulacion e = entidad(id);
        if (!EscenarioSimulacion.PROMOCION.equals(e.getTipo())) {
            throw ErrorNegocio.validacion("tipo", "Solo un escenario de promoción puede crear una promoción");
        }
        if (e.getPromocionId() != null) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "ESCENARIO_CON_PROMOCION",
                    "El escenario ya creó una promoción").con("promocionId", e.getPromocionId());
        }
        PromocionDatos d = convertir(e.getDatos(), PromocionSolicitud.class).promocion();
        String nombre = c == null || c.nombre() == null || c.nombre().isBlank() ? d.nombre() : c.nombre().trim();
        PromocionDatos conNombre = new PromocionDatos(nombre, d.tipo(), d.porcentaje(), d.monto(), d.lleva(), d.paga(),
                d.desde(), d.hasta(), d.dias(), d.productos(), d.categorias(), d.sedes(), d.escalas(),
                d.modelos(), d.canales(), d.precioOferta(), d.horaDesde(), d.horaHasta(), d.cupo(),
                d.maxPorPedido());
        e.setPromocionId(precios.crearPromocion(conNombre));
        return vista(escenarios.saveAndFlush(e));
    }

    // ---------- Comparación ----------

    static BigDecimal desviacion(BigDecimal estimado, BigDecimal real) {
        if (estimado == null || real == null || estimado.signum() == 0) return null;
        return real.subtract(estimado).multiply(CIEN).divide(estimado, 2, RoundingMode.HALF_UP);
    }

    private static Medida medida(BigDecimal estimado, BigDecimal real) {
        BigDecimal e = estimado == null ? null : estimado.setScale(2, RoundingMode.HALF_UP);
        BigDecimal r = real == null ? null : real.setScale(2, RoundingMode.HALF_UP);
        return new Medida(e, r, desviacion(e, r));
    }

    /** Acumulador de lo real de un producto, una promoción o un canal. */
    private static final class Real {
        BigDecimal unidades = BigDecimal.ZERO, descuento = BigDecimal.ZERO, neta = BigDecimal.ZERO,
                costo = BigDecimal.ZERO;
        /** Alguna línea sin costo: el margen real queda vacío (D5). */
        boolean sinCosto;

        void sumar(LineaCosteada lc) {
            unidades = unidades.add(lc.linea().cantidad());
            descuento = descuento.add(lc.linea().descuento());
            neta = neta.add(lc.linea().neto());
            if (lc.costo() == null) sinCosto = true;
            else costo = costo.add(lc.costo());
        }

        /** Nulo si parte de lo vendido no tiene costo. */
        BigDecimal margen() { return sinCosto ? null : neta.subtract(costo); }
    }

    private static BigDecimal suma(List<FilaComparacion> filas, java.util.function.Function<FilaComparacion, Medida> m,
                                   boolean estimado) {
        BigDecimal total = BigDecimal.ZERO;
        for (FilaComparacion f : filas) {
            BigDecimal v = estimado ? m.apply(f).estimado() : m.apply(f).real();
            if (v == null) return null;
            total = total.add(v);
        }
        return total;
    }

    private static FilaComparacion total(List<FilaComparacion> filas) {
        return new FilaComparacion(null, null, "Total",
                medida(suma(filas, FilaComparacion::unidades, true), suma(filas, FilaComparacion::unidades, false)),
                filas.isEmpty() || filas.get(0).descuento() == null ? null
                        : medida(suma(filas, FilaComparacion::descuento, true), suma(filas, FilaComparacion::descuento, false)),
                filas.isEmpty() || filas.get(0).ventaNeta() == null ? null
                        : medida(suma(filas, FilaComparacion::ventaNeta, true), suma(filas, FilaComparacion::ventaNeta, false)),
                medida(suma(filas, FilaComparacion::margen, true), suma(filas, FilaComparacion::margen, false)),
                filas.stream().anyMatch(FilaComparacion::realSinCosto));
    }

    private static ErrorNegocio noIniciado(LocalDate desde) {
        return new ErrorNegocio(HttpStatus.UNPROCESSABLE_ENTITY, "ESCENARIO_NO_INICIADO",
                "El escenario todavía no empieza").con("desde", desde);
    }

    @Transactional(readOnly = true)
    public Comparacion comparar(UUID id) {
        EscenarioSimulacion e = entidad(id);
        return switch (e.getTipo()) {
            case EscenarioSimulacion.PROMOCION -> compararPromocion(e);
            case EscenarioSimulacion.CAMPANA -> compararCampana(e);
            default -> compararPrecio(e);
        };
    }

    private static BigDecimal por(BigDecimal v, BigDecimal factor) {
        return v == null ? null : v.multiply(factor);
    }

    private static FilaGrupo grupo(String clave, String nombre, SimuladorPromocion.Escenario estimado,
                                   BigDecimal factor, Real real, boolean conCosto) {
        Real r = real == null ? new Real() : real;
        return new FilaGrupo(clave, nombre, medida(por(estimado.unidades(), factor), r.unidades),
                medida(por(estimado.descuento(), factor), r.descuento),
                medida(por(estimado.ventaNeta(), factor), r.neta),
                medida(conCosto ? por(estimado.margen(), factor) : null, conCosto ? r.margen() : null), r.sinCosto);
    }

    /**
     * Campaña contra lo real: las ventas de sus productos en sus canales durante su vigencia (hasta hoy), contra lo
     * estimado prorrateado por los días transcurridos. Por promoción cuenta las líneas que llevan esa promoción. Si
     * algún producto no tiene costo, el margen queda vacío en el total, las promociones y los canales. Si parte de lo
     * vendido de un producto, una promoción o un canal no tiene costo, su margen real queda vacío, y el del total.
     */
    private Comparacion compararCampana(EscenarioSimulacion e) {
        SimulacionCampana r = mapper.convertValue(e.getResultado(), SimulacionCampana.class);
        LocalDate desde = r.campana().desde();
        LocalDate hasta = r.campana().hasta();
        LocalDate hoy = Fechas.hoy();
        if (hoy.isBefore(desde)) throw noIniciado(desde);
        LocalDate fin = hasta.isBefore(hoy) ? hasta : hoy;
        int transcurridos = (int) java.time.temporal.ChronoUnit.DAYS.between(desde, fin) + 1;
        int totales = r.diasCampana();
        BigDecimal factor = totales == 0 ? BigDecimal.ZERO
                : BigDecimal.valueOf(transcurridos).divide(BigDecimal.valueOf(totales), 8, RoundingMode.HALF_UP);

        Set<String> canales = Set.copyOf(r.campana().canales());
        Set<UUID> ids = r.resultado().productos().stream().map(SimuladorCampana.ProductoSimulado::id)
                .collect(Collectors.toSet());
        Map<UUID, Real> porProducto = new HashMap<>();
        Map<UUID, Real> porPromocion = new HashMap<>();
        Map<String, Real> porCanal = new HashMap<>();
        boolean conCosto = true;
        for (LineaCosteada lc : vendido(e, desde, fin, ids)) {
            if (!canales.isEmpty() && !canales.contains(lc.linea().canal())) continue;
            porProducto.computeIfAbsent(lc.linea().productoId(), k -> new Real()).sumar(lc);
            porCanal.computeIfAbsent(lc.linea().canal(), k -> new Real()).sumar(lc);
            if (lc.linea().promocionId() != null) {
                porPromocion.computeIfAbsent(lc.linea().promocionId(), k -> new Real()).sumar(lc);
            }
        }
        List<FilaComparacion> filas = new ArrayList<>();
        for (SimuladorCampana.ProductoSimulado p : r.resultado().productos()) {
            SimuladorPromocion.Escenario con = p.conPromociones();
            Real real = porProducto.getOrDefault(p.id(), new Real());
            boolean costo = con.margen() != null;
            conCosto &= costo;
            filas.add(new FilaComparacion(p.id(), p.codigo(), p.nombre(), medida(por(con.unidades(), factor),
                    real.unidades), medida(por(con.descuento(), factor), real.descuento),
                    medida(por(con.ventaNeta(), factor), real.neta),
                    medida(por(con.margen(), factor), costo ? real.margen() : null), real.sinCosto));
        }
        boolean costos = conCosto;
        List<FilaGrupo> promociones = r.resultado().promociones().stream().map(p -> grupo(
                p.promocionId().toString(), p.nombre(), p.conPromocion(), factor, porPromocion.get(p.promocionId()),
                costos)).toList();
        // Los canales estimados y, con estimado 0, los que vendieron sin historial en el período base.
        java.util.TreeSet<String> nombresCanal = new java.util.TreeSet<>(r.resultado().porCanal().keySet());
        nombresCanal.addAll(porCanal.keySet());
        SimuladorPromocion.Escenario cero = new SimuladorPromocion.Escenario(BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, costos ? BigDecimal.ZERO : null, costos ? BigDecimal.ZERO : null);
        List<FilaGrupo> porCanales = nombresCanal.stream().map(c -> grupo(c, c,
                r.resultado().porCanal().getOrDefault(c, cero), factor, porCanal.get(c), costos)).toList();
        return new Comparacion(e.getId(), e.getTipo(), desde, fin, transcurridos, totales, fin.isBefore(hasta), filas,
                total(filas), promociones, porCanales);
    }

    private Comparacion compararPromocion(EscenarioSimulacion e) {
        PromocionSimulada promo = precios.validarPromocion(convertir(e.getDatos(), PromocionSolicitud.class).promocion());
        SimulacionPromocion r = mapper.convertValue(e.getResultado(), SimulacionPromocion.class);
        LocalDate hoy = Fechas.hoy();
        if (hoy.isBefore(promo.desde())) throw noIniciado(promo.desde());
        LocalDate fin = promo.hasta().isBefore(hoy) ? promo.hasta() : hoy;
        int transcurridos = SimuladorPromocion.diasQueRige(promo.desde(), fin, promo::rigeEl);
        int totales = r.diasPromocion();
        BigDecimal factor = totales == 0 ? BigDecimal.ZERO
                : BigDecimal.valueOf(transcurridos).divide(BigDecimal.valueOf(totales), 8, RoundingMode.HALF_UP);

        Set<UUID> ids = r.productos().stream().map(SimuladorPromocion.ProductoSimulado::id).collect(Collectors.toSet());
        Map<UUID, Real> reales = new HashMap<>();
        for (LineaCosteada lc : vendido(e, promo.desde(), fin, ids)) {
            if (!promo.rigeEl(lc.linea().fecha())) continue;
            if (!promo.sedes().isEmpty() && !promo.sedes().contains(lc.linea().sedeId())) continue;
            reales.computeIfAbsent(lc.linea().productoId(), k -> new Real()).sumar(lc);
        }
        List<FilaComparacion> filas = new ArrayList<>();
        for (SimuladorPromocion.ProductoSimulado p : r.productos()) {
            SimuladorPromocion.Escenario con = p.conPromocion();
            Real real = reales.getOrDefault(p.id(), new Real());
            filas.add(new FilaComparacion(p.id(), p.codigo(), p.nombre(),
                    medida(con.unidades().multiply(factor), real.unidades),
                    medida(con.descuento().multiply(factor), real.descuento),
                    medida(con.ventaNeta().multiply(factor), real.neta),
                    medida(con.margen() == null ? null : con.margen().multiply(factor),
                            p.costo() == null ? null : real.margen()), real.sinCosto));
        }
        return new Comparacion(e.getId(), e.getTipo(), promo.desde(), fin, transcurridos, totales,
                fin.isBefore(promo.hasta()), filas, total(filas), null, null);
    }

    private Comparacion compararPrecio(EscenarioSimulacion e) {
        LocalDate desde = e.getDesdePrecio();
        LocalDate hoy = Fechas.hoy();
        if (desde == null) {
            throw new ErrorNegocio(HttpStatus.UNPROCESSABLE_ENTITY, "ESCENARIO_NO_INICIADO",
                    "El escenario de precio no tiene fecha de inicio");
        }
        if (hoy.isBefore(desde)) throw noIniciado(desde);
        SimulacionPrecio r = mapper.convertValue(e.getResultado(), SimulacionPrecio.class);
        int transcurridos = (int) java.time.temporal.ChronoUnit.DAYS.between(desde, hoy) + 1;
        BigDecimal factor = BigDecimal.ONE.add(r.variacionUnidades().divide(CIEN, 8, RoundingMode.HALF_UP));

        Set<UUID> ids = r.productos().stream().map(SimuladorPrecio.ProductoSimulado::id).collect(Collectors.toSet());
        Map<UUID, Real> reales = new HashMap<>();
        vendido(e, desde, hoy, ids)
                .forEach(lc -> reales.computeIfAbsent(lc.linea().productoId(), k -> new Real()).sumar(lc));
        List<FilaComparacion> filas = new ArrayList<>();
        for (SimuladorPrecio.ProductoSimulado p : r.productos()) {
            BigDecimal unidades = r.diasBase() == 0 ? BigDecimal.ZERO : p.unidadesBase().multiply(factor)
                    .multiply(BigDecimal.valueOf(transcurridos)).divide(BigDecimal.valueOf(r.diasBase()), 8,
                            RoundingMode.HALF_UP);
            Real real = reales.getOrDefault(p.id(), new Real());
            filas.add(new FilaComparacion(p.id(), p.codigo(), p.nombre(), medida(unidades, real.unidades), null, null,
                    medida(p.margenUnitarioNuevo() == null ? null : unidades.multiply(p.margenUnitarioNuevo()),
                            p.costo() == null ? null : real.margen()), real.sinCosto));
        }
        return new Comparacion(e.getId(), e.getTipo(), desde, hoy, transcurridos, transcurridos, false, filas,
                total(filas), null, null);
    }

    // ---------- Exportación ----------

    @Transactional(readOnly = true)
    public Tabla tablaEscenario(UUID id) {
        EscenarioSimulacion e = entidad(id);
        if (EscenarioSimulacion.CAMPANA.equals(e.getTipo())) return tablaCampana(e);
        if (EscenarioSimulacion.PROMOCION.equals(e.getTipo())) {
            SimulacionPromocion r = mapper.convertValue(e.getResultado(), SimulacionPromocion.class);
            List<String> encabezados = List.of("Código", "Producto", "Precio", "Costo", "Unidades sin promoción",
                    "Margen sin promoción", "Unidades con promoción", "Venta bruta", "Descuento", "Venta neta",
                    "Costo con promoción", "Margen con promoción", "Diferencia de margen", "Aumento de equilibrio %");
            List<List<Object>> filas = r.productos().stream().map(p -> Arrays.<Object>asList(p.codigo(), p.nombre(),
                    p.precio(), p.costo(), p.sinPromocion().unidades(), p.sinPromocion().margen(),
                    p.conPromocion().unidades(), p.conPromocion().ventaBruta(), p.conPromocion().descuento(),
                    p.conPromocion().ventaNeta(), p.conPromocion().costo(), p.conPromocion().margen(),
                    p.diferenciaMargen(), p.aumentoEquilibrio())).toList();
            var t = r.total();
            List<Object> totales = Arrays.asList("Total", null, null, null, t.sinPromocion().unidades(),
                    t.sinPromocion().margen(), t.conPromocion().unidades(), t.conPromocion().ventaBruta(),
                    t.conPromocion().descuento(), t.conPromocion().ventaNeta(), t.conPromocion().costo(),
                    t.conPromocion().margen(), t.diferenciaMargen(), t.aumentoEquilibrio());
            return new Tabla(e.getNombre(), encabezados, filas, totales);
        }
        SimulacionPrecio r = mapper.convertValue(e.getResultado(), SimulacionPrecio.class);
        List<String> encabezados = List.of("Código", "Producto", "Precio actual", "Precio nuevo", "Costo",
                "Margen por unidad actual", "Margen por unidad nuevo", "Unidades del período", "Unidades estimadas",
                "Margen actual", "Margen nuevo", "Unidades para igualar", "Variación para igualar %", "Stock",
                "Valor del stock actual", "Valor del stock nuevo");
        List<List<Object>> filas = r.productos().stream().map(p -> Arrays.<Object>asList(p.codigo(), p.nombre(),
                p.precioActual(), p.precioNuevo(), p.costo(), p.margenUnitarioActual(), p.margenUnitarioNuevo(),
                p.unidadesBase(), p.unidadesNuevas(), p.margenPeriodoActual(), p.margenPeriodoNuevo(),
                p.unidadesEquilibrio(), p.variacionEquilibrio(), p.stock(), p.valorStockActual(),
                p.valorStockNuevo())).toList();
        var t = r.total();
        List<Object> totales = Arrays.asList("Total", null, null, null, null, null, null, t.unidadesBase(),
                t.unidadesNuevas(), t.margenPeriodoActual(), t.margenPeriodoNuevo(), null, null, null,
                t.valorStockActual(), t.valorStockNuevo());
        return new Tabla(e.getNombre(), encabezados, filas, totales);
    }

    /** Una fila por producto, luego una por promoción y una por canal, con lo estimado sin y con la campaña. */
    private Tabla tablaCampana(EscenarioSimulacion e) {
        SimulacionCampana r = mapper.convertValue(e.getResultado(), SimulacionCampana.class);
        List<String> encabezados = List.of("Tipo", "Código", "Nombre", "Unidades sin campaña", "Margen sin campaña",
                "Unidades con campaña", "Venta bruta", "Descuento", "Venta neta", "Costo", "Margen con campaña",
                "Cupo agotado", "Sin costo");
        List<List<Object>> filas = new ArrayList<>();
        for (SimuladorCampana.ProductoSimulado p : r.resultado().productos()) {
            filas.add(filaCampana("Producto", p.codigo(), p.nombre(), p.sinPromociones(), p.conPromociones(), null,
                    p.sinCosto()));
        }
        for (SimuladorCampana.PorPromocion p : r.resultado().promociones()) {
            filas.add(filaCampana("Promoción", null, p.nombre(), null, p.conPromocion(),
                    p.cupo() == null ? null : p.cupoAgotado() ? "Sí" : "No", false));
        }
        r.resultado().porCanal().forEach((canal, c) -> filas.add(filaCampana("Canal", canal, canal, null, c, null, false)));
        return new Tabla(e.getNombre(), encabezados, filas, filaCampana("Total", null, null,
                r.resultado().sinPromociones(), r.resultado().conPromociones(), null, false));
    }

    private static List<Object> filaCampana(String tipo, String codigo, String nombre, SimuladorPromocion.Escenario sin,
                                            SimuladorPromocion.Escenario con, String agotado,
                                            boolean sinCosto) {
        return Arrays.asList(tipo, codigo, nombre, sin == null ? null : sin.unidades(), sin == null ? null : sin.margen(),
                con.unidades(), con.ventaBruta(), con.descuento(), con.ventaNeta(), con.costo(), con.margen(), agotado,
                sinCosto ? "Sí" : null);
    }

    public static Tabla tablaComparacion(String nombre, Comparacion c) {
        List<String> encabezados = new ArrayList<>(List.of("Código", "Producto"));
        boolean promocion = !EscenarioSimulacion.PRECIO.equals(c.tipo());
        List<String> medidas = promocion ? List.of("Unidades", "Descuento", "Venta neta", "Margen")
                : List.of("Unidades", "Margen");
        for (String m : medidas) {
            encabezados.add(m + " estimado");
            encabezados.add(m + " real");
            encabezados.add(m + " desviación %");
        }
        encabezados.add("Real sin costo");
        java.util.function.Function<FilaComparacion, List<Object>> fila = f -> {
            List<Object> v = new ArrayList<>(Arrays.asList(f.codigo(), f.nombre()));
            List<Medida> ms = promocion ? Arrays.asList(f.unidades(), f.descuento(), f.ventaNeta(), f.margen())
                    : Arrays.asList(f.unidades(), f.margen());
            for (Medida m : ms) {
                v.add(m == null ? null : m.estimado());
                v.add(m == null ? null : m.real());
                v.add(m == null ? null : m.desviacion());
            }
            v.add(f.realSinCosto() ? "Sí" : null);
            return v;
        };
        List<Object> totales = fila.apply(c.total());
        totales.set(0, "Total");
        totales.set(1, null);
        List<List<Object>> filas = new ArrayList<>(c.productos().stream().map(fila).toList());
        // Campaña: después de los productos, una fila por promoción y una por canal.
        java.util.function.BiFunction<String, FilaGrupo, List<Object>> grupo = (tipo, g) -> fila.apply(
                new FilaComparacion(null, tipo, g.nombre(), g.unidades(), g.descuento(), g.ventaNeta(), g.margen(),
                        g.realSinCosto()));
        if (c.promociones() != null) c.promociones().forEach(g -> filas.add(grupo.apply("Promoción", g)));
        if (c.canales() != null) c.canales().forEach(g -> filas.add(grupo.apply("Canal", g)));
        return new Tabla(nombre, encabezados, filas, totales);
    }

    @Transactional(readOnly = true)
    public String nombre(UUID id) {
        return entidad(id).getNombre();
    }
}
