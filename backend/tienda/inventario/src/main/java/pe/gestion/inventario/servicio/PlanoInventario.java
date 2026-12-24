package pe.gestion.inventario.servicio;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.almacenes.AlmacenesApi;
import pe.gestion.almacenes.AlmacenesApi.PlanoBase;
import pe.gestion.almacenes.AlmacenesApi.UbicacionPlano;
import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.catalogo.CatalogoApi.ProductoInfo;
import pe.gestion.compartido.api.Pagina;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.inventario.datos.RepositoriosInventario.StockRepositorio;

/**
 * Plano de un almacén con su stock, para un visor 3D: la geometría viene de almacenes y aquí se agrega el stock por
 * ubicación (propio y del subárbol), el detalle de una ubicación y dónde está un producto.
 */
@Service
public class PlanoInventario {

    /** Unidades y productos distintos. */
    public record Resumen(BigDecimal unidades, int productos) {}

    public record UbicacionConStock(UbicacionPlano ubicacion, Resumen propio, Resumen conHijas) {}

    public record CantidadEnUbicacion(UUID ubicacionId, BigDecimal cantidad) {}

    /** Dónde está un producto dentro del almacén. */
    public record ProductoEnPlano(UUID id, String codigo, String nombre, BigDecimal total, BigDecimal sinUbicacion,
                                  List<CantidadEnUbicacion> ubicaciones) {}

    public record Plano(AlmacenesApi.AlmacenInfo almacen, AlmacenesApi.Medidas medidas,
                        List<AlmacenesApi.NivelInfo> niveles, List<UbicacionConStock> ubicaciones,
                        Resumen sinUbicacion, ProductoEnPlano producto) {}

    public record ProductoDeUbicacion(UUID productoId, String codigo, String nombre, BigDecimal cantidad,
                                      UUID ubicacionId, String codigoUbicacion, String ruta) {}

    /** Tamaño máximo de página de los productos de una ubicación. */
    static final int TAMANO_MAXIMO = 100;

    private record Fila(UUID ubicacionId, UUID productoId, BigDecimal cantidad) {}

    private final AlmacenesApi almacenes;
    private final CatalogoApi catalogo;
    private final StockRepositorio stock;

    PlanoInventario(AlmacenesApi almacenes, CatalogoApi catalogo, StockRepositorio stock) {
        this.almacenes = almacenes;
        this.catalogo = catalogo;
        this.stock = stock;
    }

    private PlanoBase base(UUID almacenId) {
        return almacenes.plano(almacenId).orElseThrow(() -> ErrorNegocio.noEncontrado("Almacén no encontrado"));
    }

    private List<Fila> filas(UUID almacenId) {
        return stock.filasDeAlmacen(almacenId).stream()
                .map(o -> new Fila((UUID) o[0], (UUID) o[1], (BigDecimal) o[2])).toList();
    }

    /** Plano con el stock de cada ubicación; con {@code productoId}, además dónde está ese producto. */
    @Transactional(readOnly = true)
    public Plano plano(UUID almacenId, UUID productoId) {
        PlanoBase base = base(almacenId);
        ProductoInfo producto = productoId == null ? null : catalogo.producto(productoId)
                .orElseThrow(() -> ErrorNegocio.validacion("productoId", "Producto no encontrado"));
        List<Fila> filas = filas(almacenId);
        Map<UUID, UUID> padres = new HashMap<>();
        base.ubicaciones().forEach(u -> padres.put(u.id(), u.padreId()));

        Map<UUID, BigDecimal> propias = new HashMap<>();
        Map<UUID, Set<UUID>> productosPropios = new HashMap<>();
        Map<UUID, BigDecimal> totales = new HashMap<>();
        Map<UUID, Set<UUID>> productosTotales = new HashMap<>();
        BigDecimal sinUbicacion = BigDecimal.ZERO;
        Set<UUID> productosSinUbicacion = new HashSet<>();
        for (Fila f : filas) {
            if (f.ubicacionId() == null || !padres.containsKey(f.ubicacionId())) {
                sinUbicacion = sinUbicacion.add(f.cantidad());
                productosSinUbicacion.add(f.productoId());
                continue;
            }
            propias.merge(f.ubicacionId(), f.cantidad(), BigDecimal::add);
            productosPropios.computeIfAbsent(f.ubicacionId(), k -> new HashSet<>()).add(f.productoId());
            UUID actual = f.ubicacionId();
            for (int guarda = 0; actual != null && guarda < 50; guarda++) {
                totales.merge(actual, f.cantidad(), BigDecimal::add);
                productosTotales.computeIfAbsent(actual, k -> new HashSet<>()).add(f.productoId());
                actual = padres.get(actual);
            }
        }
        List<UbicacionConStock> ubicaciones = base.ubicaciones().stream().map(u -> new UbicacionConStock(u,
                resumen(propias.get(u.id()), productosPropios.get(u.id())),
                resumen(totales.get(u.id()), productosTotales.get(u.id())))).toList();

        ProductoEnPlano enPlano = null;
        if (producto != null) {
            BigDecimal total = BigDecimal.ZERO;
            BigDecimal suelto = BigDecimal.ZERO;
            Map<UUID, BigDecimal> porUbicacion = new HashMap<>();
            for (Fila f : filas) {
                if (!f.productoId().equals(producto.id())) {
                    continue;
                }
                total = total.add(f.cantidad());
                if (f.ubicacionId() == null || !padres.containsKey(f.ubicacionId())) {
                    suelto = suelto.add(f.cantidad());
                } else {
                    porUbicacion.merge(f.ubicacionId(), f.cantidad(), BigDecimal::add);
                }
            }
            List<CantidadEnUbicacion> lista = base.ubicaciones().stream().filter(u -> porUbicacion.containsKey(u.id()))
                    .map(u -> new CantidadEnUbicacion(u.id(), porUbicacion.get(u.id()))).toList();
            enPlano = new ProductoEnPlano(producto.id(), producto.codigo(), producto.nombre(), total, suelto, lista);
        }
        return new Plano(base.almacen(), base.medidas(), base.niveles(), ubicaciones,
                resumen(sinUbicacion, productosSinUbicacion), enPlano);
    }

    private static Resumen resumen(BigDecimal unidades, Set<UUID> productos) {
        return new Resumen(unidades == null ? BigDecimal.ZERO : unidades, productos == null ? 0 : productos.size());
    }

    /**
     * Productos de una ubicación y de sus hijas, con la ubicación exacta de cada uno, ordenados por la ruta de la
     * ubicación y luego por el nombre del producto.
     */
    @Transactional(readOnly = true)
    public Pagina<ProductoDeUbicacion> productosDe(UUID almacenId, UUID ubicacionId, int pagina, int tamano) {
        PlanoBase base = base(almacenId);
        Map<UUID, UbicacionPlano> porId = base.ubicaciones().stream()
                .collect(Collectors.toMap(UbicacionPlano::id, Function.identity()));
        if (!porId.containsKey(ubicacionId)) {
            throw ErrorNegocio.noEncontrado("Ubicación no encontrada");
        }
        Set<UUID> subarbol = new HashSet<>();
        for (UbicacionPlano u : base.ubicaciones()) {
            UUID actual = u.id();
            for (int guarda = 0; actual != null && guarda < 50; guarda++) {
                if (actual.equals(ubicacionId)) {
                    subarbol.add(u.id());
                    break;
                }
                UbicacionPlano p = porId.get(actual);
                actual = p == null ? null : p.padreId();
            }
        }
        List<Fila> filas = filas(almacenId).stream()
                .filter(f -> f.ubicacionId() != null && subarbol.contains(f.ubicacionId())).toList();
        Map<UUID, ProductoInfo> productos = catalogo.productos(filas.stream().map(Fila::productoId)
                .collect(Collectors.toSet()));
        List<ProductoDeUbicacion> todos = new ArrayList<>();
        for (Fila f : filas) {
            UbicacionPlano u = porId.get(f.ubicacionId());
            ProductoInfo p = productos.get(f.productoId());
            todos.add(new ProductoDeUbicacion(f.productoId(), p == null ? null : p.codigo(),
                    p == null ? null : p.nombre(), f.cantidad(), u.id(), u.codigoCompleto(), u.ruta()));
        }
        Comparator<String> texto = Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER);
        todos.sort(Comparator.comparing(ProductoDeUbicacion::ruta, texto)
                .thenComparing(ProductoDeUbicacion::nombre, texto)
                .thenComparing(ProductoDeUbicacion::codigo, texto));
        int t = Math.min(Math.max(tamano, 1), TAMANO_MAXIMO);
        int pag = Math.max(pagina, 0);
        long desde = (long) pag * t;
        List<ProductoDeUbicacion> contenido = desde >= todos.size() ? List.of()
                : todos.subList((int) desde, (int) Math.min(desde + t, todos.size()));
        return new Pagina<>(List.copyOf(contenido), todos.size(), pag, t);
    }
}
