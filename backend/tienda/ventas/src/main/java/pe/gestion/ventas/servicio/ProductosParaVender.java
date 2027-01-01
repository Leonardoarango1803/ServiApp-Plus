package pe.gestion.ventas.servicio;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.catalogo.CatalogoApi.ProductoInfo;
import pe.gestion.catalogo.CatalogoApi.Tarjeta;
import pe.gestion.catalogo.CatalogoApi.Tarjetas;
import pe.gestion.catalogo.CatalogoApi.ValorVariante;
import pe.gestion.catalogo.FotosApi;
import pe.gestion.catalogo.FotosApi.FotoInfo;
import pe.gestion.compartido.api.PreciosConsulta;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.inventario.InventarioApi;
import pe.gestion.inventario.InventarioApi.OtroLugar;

/**
 * Búsqueda de productos para vender, con el precio y el almacén que usaría la venta. No trae costos: la usa quien solo
 * tiene {@code VENTAS:CREAR}.
 */
@Service
public class ProductosParaVender {

    /** Más variantes que estas no se listan en la tarjeta: se abre la tabla de tallas del modelo. */
    static final int MAX_LISTADAS = 6;

    /**
     * Sin {@code precio} si {@code sinPrecio}. {@code stock} es lo que la venta puede sacar: no cuenta lo que está en
     * una ubicación. {@code otrosLugares} solo viene si es 0 o menos.
     */
    public record ProductoVenta(UUID id, String codigo, String nombre, String unidad, UUID categoriaId, UUID modeloId,
                                List<ValorVariante> atributos, UUID fotoId, BigDecimal precio, boolean sinPrecio,
                                BigDecimal stock, List<OtroLugar> otrosLugares) {}

    /** {@code variantes}: las activas; {@code coinciden}: las que cumplen lo buscado. La foto es de {@code fotoProductoId}. */
    public record ModeloVenta(UUID id, String codigo, String nombre, BigDecimal precioDesde, boolean sinPrecio,
                              BigDecimal stock, int variantes, int coinciden, UUID fotoId, UUID fotoProductoId) {}

    /** Un producto suelto va sin {@code modelo}; un modelo lista sus productos solo si conviene tenerlos a la mano. */
    public record TarjetaVenta(ModeloVenta modelo, List<ProductoVenta> productos) {}

    /** {@code total} cuenta tarjetas. {@code exacto}: el texto es el código o el código de barras del producto. */
    public record ResultadoBusqueda(List<TarjetaVenta> contenido, long total, int pagina, int tamano, boolean exacto,
                                    UUID almacenId) {}

    private final VentasServicio ventas;
    private final ModoVentas modo;
    private final SedeConsulta sedes;
    private final CatalogoApi catalogo;
    private final FotosApi fotos;
    private final InventarioApi inventario;
    private final ObjectProvider<PreciosConsulta> precios;

    ProductosParaVender(VentasServicio ventas, ModoVentas modo, SedeConsulta sedes, CatalogoApi catalogo,
                        FotosApi fotos, InventarioApi inventario, ObjectProvider<PreciosConsulta> precios) {
        this.ventas = ventas;
        this.modo = modo;
        this.sedes = sedes;
        this.catalogo = catalogo;
        this.fotos = fotos;
        this.inventario = inventario;
        this.precios = precios;
    }

    /** Con {@code modeloId}, trae ese modelo con todas sus variantes y no mira el texto, la categoría ni la página. */
    @Transactional(readOnly = true)
    public ResultadoBusqueda buscar(String texto, UUID categoriaId, UUID modeloId, UUID sedeId, int pagina,
                                    int tamano) {
        UUID sede = sedes.resolverParaEscribir(sedeId);
        modo.exigirDetallado(sede);
        UUID almacen = ventas.almacenDeVenta(sede, null).id();
        Tarjetas t = modeloId == null ? catalogo.paraVender(texto, categoriaId, pagina, tamano)
                : new Tarjetas(List.of(catalogo.modeloParaVender(modeloId)), 1, 0, 1, false);

        List<ProductoInfo> todos = t.contenido().stream().flatMap(x -> x.variantes().stream()).toList();
        List<UUID> ids = todos.stream().map(ProductoInfo::id).toList();
        PreciosConsulta consulta = precios.getIfAvailable();
        Map<UUID, BigDecimal> deSede = consulta == null || ids.isEmpty() ? Map.of() : consulta.preciosDeSede(sede, ids);
        Map<UUID, BigDecimal> precio = new HashMap<>();
        todos.forEach(p -> precio.put(p.id(), deSede.getOrDefault(p.id(), p.precioPuesto())));
        Map<UUID, BigDecimal> stock = inventario.vendibles(ids, almacen);
        Map<UUID, List<FotoInfo>> imagenes = fotos.fotos(ids);

        List<List<ProductoInfo>> listados = t.contenido().stream().map(x -> listados(x, modeloId != null)).toList();
        List<UUID> agotados = listados.stream().flatMap(Collection::stream).map(ProductoInfo::id)
                .filter(id -> stock.getOrDefault(id, BigDecimal.ZERO).signum() <= 0).toList();
        Map<UUID, List<OtroLugar>> otros = inventario.otrosLugares(agotados, sede, almacen);

        List<TarjetaVenta> tarjetas = new java.util.ArrayList<>();
        for (int i = 0; i < listados.size(); i++) {
            Tarjeta x = t.contenido().get(i);
            List<ProductoVenta> productos = listados.get(i).stream().map(p -> new ProductoVenta(p.id(), p.codigo(),
                    p.nombre(), p.unidad(), p.categoriaId(), p.modeloId(), p.atributos(), foto(imagenes, p.id()),
                    precio.get(p.id()), precio.get(p.id()) == null, stock.getOrDefault(p.id(), BigDecimal.ZERO),
                    otros.get(p.id()))).toList();
            tarjetas.add(new TarjetaVenta(x.modeloId() == null ? null : modelo(x, precio, stock, imagenes), productos));
        }
        return new ResultadoBusqueda(tarjetas, t.total(), t.pagina(), t.tamano(), t.exacto(), almacen);
    }

    private static List<ProductoInfo> listados(Tarjeta t, boolean todas) {
        if (t.modeloId() == null || todas) {
            return t.variantes();
        }
        boolean listar = t.coinciden().size() < t.variantes().size() && t.coinciden().size() <= MAX_LISTADAS;
        return listar ? t.variantes().stream().filter(p -> t.coinciden().contains(p.id())).toList() : List.of();
    }

    private static ModeloVenta modelo(Tarjeta t, Map<UUID, BigDecimal> precio, Map<UUID, BigDecimal> stock,
                                      Map<UUID, List<FotoInfo>> imagenes) {
        BigDecimal desde = t.variantes().stream().map(p -> precio.get(p.id())).filter(Objects::nonNull)
                .min(BigDecimal::compareTo).orElse(null);
        // Una talla en negativo no quita las que quedan de otra.
        BigDecimal suma = t.variantes().stream().map(p -> stock.getOrDefault(p.id(), BigDecimal.ZERO).max(BigDecimal.ZERO))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        UUID conFoto = t.variantes().stream().map(ProductoInfo::id).filter(imagenes::containsKey).findFirst().orElse(null);
        return new ModeloVenta(t.modeloId(), t.codigo(), t.nombre(), desde, desde == null, suma, t.variantes().size(),
                t.coinciden().size(), conFoto == null ? null : foto(imagenes, conFoto), conFoto);
    }

    private static UUID foto(Map<UUID, List<FotoInfo>> imagenes, UUID productoId) {
        List<FotoInfo> lista = imagenes.get(productoId);
        return lista == null || lista.isEmpty() ? null : lista.getFirst().id();
    }
}
