package pe.gestion.precios.promociones;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.catalogo.CatalogoApi.ProductoInfo;
import pe.gestion.compartido.api.AccesoModulo;
import pe.gestion.compartido.api.PromocionesVenta;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.precios.datos.Cupon;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import pe.gestion.precios.datos.Promocion;
import pe.gestion.precios.datos.PromocionCupoUso;
import pe.gestion.precios.datos.RepositoriosPrecios.PromocionCupoUsoRepositorio;
import pe.gestion.precios.datos.RepositoriosPrecios.CuponRepositorio;
import pe.gestion.precios.datos.RepositoriosPrecios.PromocionRepositorio;
import pe.gestion.precios.datos.RepositoriosPrecios.UsoCuponRepositorio;
import pe.gestion.precios.datos.RepositoriosPrecios.UsoPromocionRepositorio;
import pe.gestion.precios.datos.UsoCupon;
import pe.gestion.precios.datos.UsoPromocion;
import pe.gestion.precios.servicio.ProgramadosServicio;

/**
 * Promociones y cupones de una venta detallada o un pedido web: cálculo por canal y hora, registro de usos con bloqueo
 * del cupón, consumo del cupo de las ofertas con bloqueo de la promoción, y liberación.
 */
@Service
class PromocionesVentaServicio implements PromocionesVenta {

    @PersistenceContext
    private EntityManager em;

    private final PromocionCupoUsoRepositorio cupoUsos;
    private final AccesoModulo modulos;
    private final CatalogoApi catalogo;
    private final PromocionRepositorio promociones;
    private final CuponRepositorio cupones;
    private final UsoPromocionRepositorio usosPromocion;
    private final UsoCuponRepositorio usosCupon;
    private final ProgramadosServicio programados;

    PromocionesVentaServicio(AccesoModulo modulos, CatalogoApi catalogo, PromocionRepositorio promociones,
                             CuponRepositorio cupones, UsoPromocionRepositorio usosPromocion,
                             UsoCuponRepositorio usosCupon, ProgramadosServicio programados,
                             PromocionCupoUsoRepositorio cupoUsos) {
        this.cupoUsos = cupoUsos;
        this.modulos = modulos;
        this.catalogo = catalogo;
        this.promociones = promociones;
        this.cupones = cupones;
        this.usosPromocion = usosPromocion;
        this.usosCupon = usosCupon;
        this.programados = programados;
    }

    @Override
    public boolean disponible() {
        return modulos.activo(Modulos.PRECIOS);
    }

    @Override
    @Transactional
    public void aplicarPreciosProgramados(LocalDate hoy) {
        programados.aplicarVencidos(hoy);
    }

    static LocalDate fecha(OffsetDateTime momento) {
        return momento.atZoneSameInstant(Fechas.ZONA).toLocalDate();
    }

    static LocalTime hora(OffsetDateTime momento) {
        return momento.atZoneSameInstant(Fechas.ZONA).toLocalTime();
    }

    static MotorPromociones.Regla regla(Promocion p) {
        return new MotorPromociones.Regla(p.getId(), p.getNombre(), p.getTipo(), p.getPorcentaje(), p.getMonto(),
                p.getLleva(), p.getPaga(), p.getDesde(), p.getHasta(), p.getDiasSemana(), p.getEstado(),
                p.getProductos(), p.getCategorias(), p.getSedes(),
                p.getEscalas().stream().sorted(Comparator.comparing(Promocion.Escala::getDesdeCantidad))
                        .map(e -> new MotorPromociones.Escala(e.getDesdeCantidad(), e.getPrecio())).toList(),
                p.getCreadoEn(), p.getModelos(), p.getCanales(), p.getHoraDesde(), p.getHoraHasta(), p.getCupo(),
                p.getMaxPorPedido(), p.getPrecioOferta());
    }

    static MotorCupones.Regla regla(Cupon c) {
        return new MotorCupones.Regla(c.getId(), c.getCodigo(), c.getTipo(), c.getValor(), c.getTope(), c.getMinimo(),
                c.getLimiteUsos(), c.isAcumulable(), c.getDesde(), c.getHasta(), c.isActivo(), c.getCanales());
    }

    /** Unidades restantes del cupo de cada promoción con cupo (nunca negativas). */
    private Map<UUID, BigDecimal> restantes(Collection<Promocion> conCupo) {
        Map<UUID, BigDecimal> r = new HashMap<>();
        if (conCupo.isEmpty()) return r;
        Map<UUID, BigDecimal> usadas = new HashMap<>();
        cupoUsos.usadas(conCupo.stream().map(Promocion::getId).toList())
                .forEach(f -> usadas.put((UUID) f[0], (BigDecimal) f[1]));
        for (Promocion p : conCupo) {
            r.put(p.getId(), p.getCupo().subtract(usadas.getOrDefault(p.getId(), BigDecimal.ZERO)).max(BigDecimal.ZERO));
        }
        return r;
    }

    @Override
    @Transactional(readOnly = true)
    public Resultado calcular(UUID sedeId, OffsetDateTime momento, List<Linea> lineas, String cupon, String canal) {
        LocalDate fecha = fecha(momento);
        Map<UUID, ProductoInfo> productos = catalogo.productos(lineas.stream().map(Linea::productoId).toList());
        Map<UUID, UUID> padres = new HashMap<>();
        catalogo.categorias().forEach(c -> padres.put(c.id(), c.padreId()));
        List<Promocion> vigentes = promociones.vigentesEn(fecha);
        Map<UUID, BigDecimal> restante = restantes(vigentes.stream().filter(p -> p.getCupo() != null).toList());
        List<MotorPromociones.Regla> candidatas = vigentes.stream().map(PromocionesVentaServicio::regla).toList();
        List<MotorPromociones.Entrada> entradas = lineas.stream().map(l -> new MotorPromociones.Entrada(l.productoId(),
                Optional.ofNullable(productos.get(l.productoId())).map(ProductoInfo::categoriaId).orElse(null),
                l.cantidad(), l.precioBase(), l.precioUnitario(), l.descuentoManual(), l.descuentoPersonal(),
                Optional.ofNullable(productos.get(l.productoId())).map(ProductoInfo::modeloId).orElse(null))).toList();
        List<MotorPromociones.Salida> salidas = MotorPromociones.resolver(entradas, candidatas,
                new MotorPromociones.Contexto(sedeId, fecha, hora(momento), canal, restante), padres);

        List<LineaResultado> resultado = new ArrayList<>();
        List<MotorCupones.Linea> netas = new ArrayList<>();
        for (int i = 0; i < lineas.size(); i++) {
            Linea l = lineas.get(i);
            MotorPromociones.Salida s = salidas.get(i);
            resultado.add(new LineaResultado(s.descuento(), s.promocion() == null ? null : s.promocion().id(),
                    s.promocion() == null ? null : s.promocion().nombre(), s.origen(), s.unidades()));
            BigDecimal precio = l.precioUnitario() == null ? l.precioBase() : l.precioUnitario();
            BigDecimal importe = l.cantidad().multiply(precio).setScale(2, RoundingMode.HALF_UP);
            netas.add(new MotorCupones.Linea(importe.subtract(s.descuento()), ORIGEN_PROMOCION.equals(s.origen())));
        }
        return new Resultado(resultado, cupon(cupon, fecha, canal, netas));
    }

    private CuponResultado cupon(String codigo, LocalDate fecha, String canal, List<MotorCupones.Linea> netas) {
        if (codigo == null || codigo.isBlank()) return null;
        Optional<Cupon> c = cupones.findByCodigoNormalizado(Cupon.normalizar(codigo));
        if (c.isEmpty()) {
            return new CuponResultado(null, codigo.trim(), false, MotorCupones.NO_EXISTE, null, BigDecimal.ZERO.setScale(2));
        }
        Cupon cupon = c.get();
        MotorCupones.Resultado r = MotorCupones.aplicar(regla(cupon),
                usosCupon.countByCuponIdAndAnuladoFalse(cupon.getId()), fecha, canal, netas);
        return new CuponResultado(cupon.getId(), cupon.getCodigo(), r.valido(), r.motivo(), r.falta(), r.descuento());
    }

    @Override
    @Transactional
    public void registrarUso(UUID ventaId, List<UUID> lineaIds, UUID sedeId, OffsetDateTime momento,
                             List<Linea> lineas, Resultado resultado) {
        LocalDate fecha = fecha(momento);
        for (int i = 0; i < resultado.lineas().size(); i++) {
            LineaResultado r = resultado.lineas().get(i);
            if (ORIGEN_PROMOCION.equals(r.origen()) && r.promocionId() != null) {
                usosPromocion.save(new UsoPromocion(ventaId, lineaIds.get(i), r.promocionId(), sedeId, fecha,
                        lineas.get(i).cantidad(), r.descuento()));
            }
        }
        CuponResultado c = resultado.cupon();
        if (c == null) return;
        if (!c.valido()) throw PromocionesVenta.cuponNoValido(c);
        Cupon cupon = cupones.bloquear(c.cuponId())
                .orElseThrow(() -> PromocionesVenta.cuponNoValido(new CuponResultado(null, c.codigo(), false,
                        MotorCupones.NO_EXISTE, null, BigDecimal.ZERO)));
        long usados = usosCupon.countByCuponIdAndAnuladoFalse(cupon.getId());
        if (cupon.getLimiteUsos() != null && usados >= cupon.getLimiteUsos()) {
            throw PromocionesVenta.cuponNoValido(new CuponResultado(cupon.getId(), cupon.getCodigo(), false,
                    MotorCupones.AGOTADO, null, BigDecimal.ZERO));
        }
        usosCupon.save(new UsoCupon(ventaId, cupon.getId(), sedeId, fecha, c.descuento()));
    }

    @Override
    @Transactional
    public void liberar(UUID ventaId) {
        usosPromocion.findByVentaId(ventaId).forEach(UsoPromocion::anular);
        usosCupon.findByVentaId(ventaId).ifPresent(UsoCupon::anular);
        liberarCupo(ventaId.toString());
    }

    // ---------- Cupo de las ofertas ----------

    /** Unidades con promoción que pide el resultado, por promoción. */
    private static Map<UUID, BigDecimal> pedidas(Resultado r) {
        Map<UUID, BigDecimal> m = new TreeMap<>();
        for (LineaResultado l : r.lineas()) {
            if (ORIGEN_PROMOCION.equals(l.origen()) && l.promocionId() != null && l.unidadesPromocion() != null) {
                m.merge(l.promocionId(), l.unidadesPromocion(), BigDecimal::add);
            }
        }
        return m;
    }

    /** Bloquea en orden de id las promociones con cupo y devuelve su cupo. */
    @SuppressWarnings("unchecked")
    private Map<UUID, BigDecimal> bloquearConCupo(Collection<UUID> ids) {
        Map<UUID, BigDecimal> cupos = new LinkedHashMap<>();
        if (ids.isEmpty()) return cupos;
        List<Object[]> filas = em.createNativeQuery(
                        "SELECT id, cupo FROM promocion WHERE id IN (:ids) AND cupo IS NOT NULL ORDER BY id FOR UPDATE")
                .setParameter("ids", ids).getResultList();
        filas.forEach(f -> cupos.put((UUID) f[0], (BigDecimal) f[1]));
        return cupos;
    }

    /** Si el cupo restante de cada promoción bloqueada alcanza lo pedido. */
    private boolean alcanza(Map<UUID, BigDecimal> pedidas, Map<UUID, BigDecimal> cupos) {
        if (cupos.isEmpty()) return true;
        cupoUsos.flush();
        Map<UUID, BigDecimal> usadas = new HashMap<>();
        cupoUsos.usadas(cupos.keySet()).forEach(f -> usadas.put((UUID) f[0], (BigDecimal) f[1]));
        for (var c : cupos.entrySet()) {
            BigDecimal restante = c.getValue().subtract(usadas.getOrDefault(c.getKey(), BigDecimal.ZERO));
            if (restante.compareTo(pedidas.get(c.getKey())) < 0) return false;
        }
        return true;
    }

    @Override
    @Transactional
    public boolean cupoAlcanza(Resultado resultado) {
        Map<UUID, BigDecimal> pedidas = pedidas(resultado);
        return alcanza(pedidas, bloquearConCupo(pedidas.keySet()));
    }

    @Override
    @Transactional
    public boolean consumirCupo(String referencia, String tipo, Resultado resultado) {
        Map<UUID, BigDecimal> pedidas = pedidas(resultado);
        Map<UUID, BigDecimal> cupos = bloquearConCupo(pedidas.keySet());
        if (!alcanza(pedidas, cupos)) return false;
        cupos.keySet().forEach(id -> cupoUsos.save(new PromocionCupoUso(id, referencia, tipo, pedidas.get(id))));
        return true;
    }

    @Override
    @Transactional
    public void liberarCupo(String referencia) {
        cupoUsos.findByReferenciaAndLiberadoFalse(referencia).forEach(PromocionCupoUso::liberar);
    }

    @Override
    @Transactional
    public void pasarCupoAVenta(String pedidoRef, UUID ventaId) {
        cupoUsos.findByReferenciaAndLiberadoFalse(pedidoRef).forEach(u -> u.pasarAVenta(ventaId));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, Oferta> ofertas(Collection<UUID> promocionIds) {
        Map<UUID, Oferta> r = new HashMap<>();
        if (promocionIds.isEmpty()) return r;
        List<Promocion> ps = promociones.findAllById(promocionIds).stream()
                .filter(p -> p.getHoraHasta() != null || p.getCupo() != null).toList();
        Map<UUID, BigDecimal> restante = restantes(ps.stream().filter(p -> p.getCupo() != null).toList());
        for (Promocion p : ps) {
            r.put(p.getId(), new Oferta(p.getId(), p.getHasta(), p.getHoraHasta(), p.getCupo(), restante.get(p.getId())));
        }
        return r;
    }

    @Override
    @Transactional
    public void reservarUso(String pedidoRef, CuponResultado c, UUID sedeId, OffsetDateTime momento) {
        if (c == null) return;
        if (!c.valido()) throw PromocionesVenta.cuponNoValido(c);
        Cupon cupon = cupones.bloquear(c.cuponId())
                .orElseThrow(() -> PromocionesVenta.cuponNoValido(new CuponResultado(null, c.codigo(), false,
                        MotorCupones.NO_EXISTE, null, BigDecimal.ZERO)));
        Optional<UsoCupon> previo = usosCupon.findFirstByPedidoRefAndAnuladoFalse(pedidoRef);
        previo.ifPresent(UsoCupon::anular);
        usosCupon.flush();
        long usados = usosCupon.countByCuponIdAndAnuladoFalse(cupon.getId());
        if (cupon.getLimiteUsos() != null && usados >= cupon.getLimiteUsos()) {
            throw PromocionesVenta.cuponNoValido(new CuponResultado(cupon.getId(), cupon.getCodigo(), false,
                    MotorCupones.AGOTADO, null, BigDecimal.ZERO));
        }
        usosCupon.save(UsoCupon.dePedido(pedidoRef, cupon.getId(), sedeId, fecha(momento), c.descuento()));
    }

    @Override
    @Transactional
    public void pasarUsoAVenta(String pedidoRef, UUID ventaId, OffsetDateTime momento) {
        usosCupon.findFirstByPedidoRefAndAnuladoFalse(pedidoRef).ifPresent(u -> u.pasarAVenta(ventaId, fecha(momento)));
    }

    @Override
    @Transactional
    public void liberarPedido(String pedidoRef) {
        usosCupon.findFirstByPedidoRefAndAnuladoFalse(pedidoRef).filter(u -> u.getVentaId() == null)
                .ifPresent(UsoCupon::anular);
    }
}
