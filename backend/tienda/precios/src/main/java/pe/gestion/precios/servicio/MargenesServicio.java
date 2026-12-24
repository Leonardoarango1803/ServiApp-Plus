package pe.gestion.precios.servicio;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.catalogo.CatalogoApi.CategoriaInfo;
import pe.gestion.catalogo.CatalogoApi.ProductoInfo;
import pe.gestion.compartido.api.Parametros;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.inventario.InventarioApi;
import pe.gestion.precios.datos.MargenObjetivo;
import pe.gestion.precios.datos.RepositoriosPrecios.MargenObjetivoRepositorio;

/** Margen objetivo de empresa, categoría y producto, base de costo y redondeo del precio sugerido. */
@Service
public class MargenesServicio {

    static final BigDecimal MARGEN_POR_DEFECTO = BigDecimal.valueOf(30);
    static final BigDecimal MARGEN_MAXIMO = BigDecimal.valueOf(1000);

    public record ConfiguracionDatos(BigDecimal margenEmpresa, String baseCosto, String redondeo) {}

    public record MargenDatos(BigDecimal porcentaje) {}

    public record MargenVista(UUID id, String nombre, BigDecimal porcentaje) {}

    public record Configuracion(BigDecimal margenEmpresa, String baseCosto, String redondeo,
                                List<MargenVista> categorias, List<MargenVista> productos) {}

    private final MargenObjetivoRepositorio margenes;
    private final CatalogoApi catalogo;
    private final InventarioApi inventario;
    private final Parametros parametros;

    MargenesServicio(MargenObjetivoRepositorio margenes, CatalogoApi catalogo, InventarioApi inventario,
                     Parametros parametros) {
        this.margenes = margenes;
        this.catalogo = catalogo;
        this.inventario = inventario;
        this.parametros = parametros;
    }

    // ---------- Configuración ----------

    BigDecimal margenEmpresa() {
        return parametros.decimal(Parametros.MARGEN_OBJETIVO, null, MARGEN_POR_DEFECTO);
    }

    String baseCosto() {
        return parametros.valor(Parametros.BASE_COSTO_PRECIO, null).filter(CalculoPrecio.BASES::contains)
                .orElse(CalculoPrecio.PROMEDIO);
    }

    String redondeo() {
        return parametros.valor(Parametros.REDONDEO_PRECIO, null).filter(CalculoPrecio.REDONDEOS::contains)
                .orElse("0.10");
    }

    @Transactional(readOnly = true)
    public Configuracion consultar() {
        Map<UUID, String> nombresCategoria = catalogo.categorias().stream()
                .collect(Collectors.toMap(CategoriaInfo::id, CategoriaInfo::nombre));
        List<MargenObjetivo> todos = margenes.findAll();
        Map<UUID, ProductoInfo> productos = catalogo.productos(todos.stream().map(MargenObjetivo::getProductoId)
                .filter(java.util.Objects::nonNull).toList());
        List<MargenVista> categorias = todos.stream().filter(m -> m.getCategoriaId() != null)
                .map(m -> new MargenVista(m.getCategoriaId(), nombresCategoria.get(m.getCategoriaId()), m.getPorcentaje()))
                .sorted(Comparator.comparing(MargenVista::nombre, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        List<MargenVista> porProducto = todos.stream().filter(m -> m.getProductoId() != null)
                .map(m -> new MargenVista(m.getProductoId(),
                        productos.containsKey(m.getProductoId()) ? productos.get(m.getProductoId()).nombre() : null,
                        m.getPorcentaje()))
                .sorted(Comparator.comparing(MargenVista::nombre, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        return new Configuracion(margenEmpresa(), baseCosto(), redondeo(), categorias, porProducto);
    }

    @Transactional
    public Configuracion actualizar(ConfiguracionDatos d) {
        if (d.margenEmpresa() != null) {
            validarPorcentaje(d.margenEmpresa(), "margenEmpresa");
            parametros.establecer(Parametros.MARGEN_OBJETIVO, d.margenEmpresa().toPlainString(), null);
        }
        if (d.baseCosto() != null) {
            if (!CalculoPrecio.BASES.contains(d.baseCosto())) {
                throw ErrorNegocio.validacion("baseCosto", "La base de costo debe ser PROMEDIO o ULTIMA_COMPRA");
            }
            parametros.establecer(Parametros.BASE_COSTO_PRECIO, d.baseCosto(), null);
        }
        if (d.redondeo() != null) {
            if (!CalculoPrecio.REDONDEOS.contains(d.redondeo())) {
                throw ErrorNegocio.validacion("redondeo", "El redondeo debe ser 0.10, 0.50, 1.00 o NINGUNO");
            }
            parametros.establecer(Parametros.REDONDEO_PRECIO, d.redondeo(), null);
        }
        return consultar();
    }

    @Transactional
    public MargenVista fijarCategoria(UUID categoriaId, MargenDatos d) {
        CategoriaInfo c = catalogo.categorias().stream().filter(x -> x.id().equals(categoriaId)).findFirst()
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Categoría no encontrada"));
        validarPorcentaje(d == null ? null : d.porcentaje(), "porcentaje");
        MargenObjetivo m = margenes.findByCategoriaId(categoriaId)
                .orElseGet(() -> MargenObjetivo.deCategoria(categoriaId, d.porcentaje()));
        m.setPorcentaje(d.porcentaje());
        margenes.save(m);
        return new MargenVista(categoriaId, c.nombre(), d.porcentaje());
    }

    @Transactional
    public MargenVista fijarProducto(UUID productoId, MargenDatos d) {
        ProductoInfo p = catalogo.producto(productoId)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Producto no encontrado"));
        validarPorcentaje(d == null ? null : d.porcentaje(), "porcentaje");
        MargenObjetivo m = margenes.findByProductoId(productoId)
                .orElseGet(() -> MargenObjetivo.deProducto(productoId, d.porcentaje()));
        m.setPorcentaje(d.porcentaje());
        margenes.save(m);
        return new MargenVista(productoId, p.nombre(), d.porcentaje());
    }

    @Transactional
    public void quitarCategoria(UUID categoriaId) {
        margenes.findByCategoriaId(categoriaId).ifPresent(margenes::delete);
    }

    @Transactional
    public void quitarProducto(UUID productoId) {
        margenes.findByProductoId(productoId).ifPresent(margenes::delete);
    }

    private static void validarPorcentaje(BigDecimal p, String campo) {
        if (p == null || p.signum() < 0 || p.compareTo(MARGEN_MAXIMO) > 0) {
            throw ErrorNegocio.validacion(campo, "El margen debe estar entre 0 y 1000 %");
        }
    }

    // ---------- Tarifario ----------

    /** Foto para calcular los productos indicados (sus últimos costos se cargan en una consulta). */
    @Transactional(readOnly = true)
    public Tarifario tarifario(Collection<UUID> productoIds) {
        List<MargenObjetivo> todos = margenes.findAll();
        Map<UUID, BigDecimal> porCategoria = todos.stream().filter(m -> m.getCategoriaId() != null)
                .collect(Collectors.toMap(MargenObjetivo::getCategoriaId, MargenObjetivo::getPorcentaje));
        Map<UUID, BigDecimal> porProducto = todos.stream().filter(m -> m.getProductoId() != null)
                .collect(Collectors.toMap(MargenObjetivo::getProductoId, MargenObjetivo::getPorcentaje));
        return new Tarifario(margenEmpresa(), baseCosto(), redondeo(), catalogo.categorias(), porCategoria,
                porProducto, inventario.ultimosCostos(productoIds));
    }

    static <T> Map<UUID, T> porId(Collection<T> elementos, Function<T, UUID> id) {
        return elementos.stream().collect(Collectors.toMap(id, Function.identity(), (a, b) -> a));
    }
}
