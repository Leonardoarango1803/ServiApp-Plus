package pe.gestion.precios.promociones;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.catalogo.CatalogoApi.ProductoInfo;
import pe.gestion.precios.PreciosApi;
import pe.gestion.precios.datos.Promocion;
import pe.gestion.precios.datos.RepositoriosPrecios.PromocionRepositorio;
import pe.gestion.precios.servicio.MargenesServicio;
import pe.gestion.precios.servicio.Tarifario;

/** Implementación de {@link PreciosApi}: reusa la validación, el motor de promociones y el tarifario. */
@Service
class PreciosApiServicio implements PreciosApi {

    private final PromocionesServicio promociones;
    private final PromocionRepositorio repositorio;
    private final MargenesServicio margenes;
    private final CatalogoApi catalogo;
    private final pe.gestion.precios.campanas.CampanasServicio campanas;
    private final pe.gestion.compartido.api.SedeConsulta sedes;

    PreciosApiServicio(PromocionesServicio promociones, PromocionRepositorio repositorio, MargenesServicio margenes,
                       CatalogoApi catalogo, pe.gestion.precios.campanas.CampanasServicio campanas,
                       pe.gestion.compartido.api.SedeConsulta sedes) {
        this.sedes = sedes;
        this.campanas = campanas;
        this.promociones = promociones;
        this.repositorio = repositorio;
        this.margenes = margenes;
        this.catalogo = catalogo;
    }

    @Override
    @Transactional(readOnly = true)
    public List<PromocionInfo> promociones() {
        return repositorio.findAll().stream().filter(p -> PromocionesServicio.visible(p, sedes))
                .map(PreciosApiServicio::info).toList();
    }

    private static PromocionInfo info(pe.gestion.precios.datos.Promocion p) {
        return new PromocionInfo(p.getId(), p.getEstado(), p.getCreadoEn(),
                new PromocionSimulada(p.getNombre(), p.getTipo(), p.getPorcentaje(), p.getMonto(), p.getLleva(),
                        p.getPaga(), p.getDesde(), p.getHasta(), MotorPromociones.dias(p.getDiasSemana()),
                        Set.copyOf(p.getProductos()), Set.copyOf(p.getCategorias()), Set.copyOf(p.getSedes()),
                        PromocionesServicio.escalasOrdenadas(p), Set.copyOf(p.getModelos()), Set.copyOf(p.getCanales()),
                        p.getPrecioOferta(), p.getHoraDesde(), p.getHoraHasta(), p.getCupo(), p.getMaxPorPedido()));
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Optional<CampanaInfo> campana(UUID campanaId) {
        return campanas.buscar(campanaId).map(c -> new CampanaInfo(c.getId(), c.getCodigo(), c.getNombre(),
                c.getDesde(), c.getHasta(), Set.copyOf(c.getCanales()), campanas.productosDestacados(c),
                repositorio.findByCampanaIdOrderByNombreAsc(c.getId()).stream()
                        .filter(p -> PromocionesServicio.visible(p, sedes)).map(PreciosApiServicio::info)
                        .toList()));
    }

    @Override
    @Transactional(readOnly = true)
    public PromocionSimulada validarPromocion(PromocionDatos datos) {
        return promociones.validarSinGuardar(datos);
    }

    static MotorPromociones.Regla regla(PromocionSimulada p) {
        return new MotorPromociones.Regla(null, p.nombre(), p.tipo(), p.porcentaje(), p.monto(), p.lleva(), p.paga(),
                p.desde(), p.hasta(), MotorPromociones.mascara(p.dias()), Promocion.ACTIVA, p.productos(),
                p.categorias(), p.sedes(), p.escalas() == null ? List.of() : p.escalas().stream()
                        .map(e -> new MotorPromociones.Escala(e.desde(), e.precio())).toList(), OffsetDateTime.now(),
                p.modelos(), p.canales(), p.horaDesde(), p.horaHasta(), p.cupo(), p.maxPorPedido(), p.precioOferta());
    }

    @Override
    public BigDecimal descuento(PromocionSimulada promocion, BigDecimal cantidad, BigDecimal precio) {
        return MotorPromociones.descuento(regla(promocion), cantidad, precio);
    }

    @Override
    @Transactional(readOnly = true)
    public Set<UUID> productosAlcanzados(PromocionSimulada promocion, Collection<UUID> productoIds) {
        Map<UUID, UUID> padres = new HashMap<>();
        catalogo.categorias().forEach(c -> padres.put(c.id(), c.padreId()));
        MotorPromociones.Regla r = regla(promocion);
        Set<UUID> limite = productoIds == null ? null : new HashSet<>(productoIds);
        Set<UUID> resultado = new LinkedHashSet<>();
        for (ProductoInfo p : catalogo.activos()) {
            if (limite != null && !limite.contains(p.id())) continue;
            if (MotorPromociones.alcanza(r, p.id(), p.categoriaId(), p.modeloId(), padres)) resultado.add(p.id());
        }
        return resultado;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, BigDecimal> costosBase(Collection<UUID> productoIds) {
        Map<UUID, BigDecimal> resultado = new HashMap<>();
        if (productoIds == null || productoIds.isEmpty()) return resultado;
        Tarifario t = margenes.tarifario(productoIds);
        catalogo.productos(productoIds).values().forEach(p -> {
            BigDecimal costo = t.calcular(p).costoBase();
            if (costo != null && costo.signum() > 0) resultado.put(p.id(), costo);
        });
        return resultado;
    }

    @Override
    @Transactional
    public UUID crearPromocion(PromocionDatos datos) {
        return promociones.crear(datos).id();
    }
}
