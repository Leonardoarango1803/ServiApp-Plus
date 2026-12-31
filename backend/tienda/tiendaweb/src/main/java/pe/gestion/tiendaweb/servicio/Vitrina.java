package pe.gestion.tiendaweb.servicio;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.catalogo.CatalogoApi.CategoriaInfo;
import pe.gestion.catalogo.CatalogoApi.ModeloInfo;
import pe.gestion.catalogo.CatalogoApi.ProductoInfo;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.ModeloPublicadoRepositorio;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.ProductoPublicadoRepositorio;
import pe.gestion.tiendaweb.datos.Tienda.ModeloPublicado;
import pe.gestion.tiendaweb.datos.Tienda.ProductoPublicado;

/**
 * Lo que la tienda publica hoy: productos sueltos activos y modelos con sus variantes activas no excluidas. Un
 * producto desactivado en el catálogo o sin precio base no se muestra, sin despublicarlo. Cada modelo es un solo artículo.
 */
@Component
public class Vitrina {

    public static final String PRODUCTO = "PRODUCTO";
    public static final String MODELO = "MODELO";

    /** Artículo de la tienda: un producto suelto o un modelo con sus variantes publicadas. */
    public record Articulo(String tipo, UUID id, String nombre, String descripcion, UUID categoriaId, int orden,
                           boolean destacado, List<ProductoInfo> productos, ModeloInfo modelo) {

        public String unidad() {
            return productos.get(0).unidad();
        }
    }

    public record Contenido(List<Articulo> articulos, Map<UUID, ProductoInfo> productos,
                            Map<UUID, Articulo> articuloDeProducto) {

        public boolean publicado(UUID productoId) {
            return productos.containsKey(productoId);
        }
    }

    private final ProductoPublicadoRepositorio productosPublicados;
    private final ModeloPublicadoRepositorio modelosPublicados;
    private final CatalogoApi catalogo;

    Vitrina(ProductoPublicadoRepositorio productosPublicados, ModeloPublicadoRepositorio modelosPublicados,
            CatalogoApi catalogo) {
        this.productosPublicados = productosPublicados;
        this.modelosPublicados = modelosPublicados;
        this.catalogo = catalogo;
    }

    @Transactional(readOnly = true)
    public Contenido contenido() {
        List<Articulo> articulos = new ArrayList<>();
        List<ProductoPublicado> sueltos = productosPublicados.findByExcluidoFalse();
        Map<UUID, ProductoInfo> infos = catalogo.productos(sueltos.stream().map(p -> p.productoId).toList());
        for (ProductoPublicado p : sueltos) {
            ProductoInfo i = infos.get(p.productoId);
            if (i == null || !i.activo() || i.sinPrecio() || i.modeloId() != null) continue;
            articulos.add(new Articulo(PRODUCTO, i.id(), i.nombre(), p.descripcion, i.categoriaId(), p.orden,
                    p.destacado, List.of(i), null));
        }
        Set<UUID> excluidos = new HashSet<>();
        productosPublicados.findByExcluidoTrue().forEach(p -> excluidos.add(p.productoId));
        for (ModeloPublicado m : modelosPublicados.findAll()) {
            ModeloInfo info = catalogo.modelo(m.modeloId).orElse(null);
            if (info == null || !info.activo()) continue;
            List<ProductoInfo> variantes = info.variantes().stream()
                    .filter(v -> v.activo() && !v.sinPrecio() && !excluidos.contains(v.id())).toList();
            if (variantes.isEmpty()) continue;
            articulos.add(new Articulo(MODELO, info.id(), info.nombre(), m.descripcion, variantes.get(0).categoriaId(),
                    m.orden, m.destacado, variantes, info));
        }
        articulos.sort(Comparator.comparingInt(Articulo::orden).thenComparing(a -> normalizar(a.nombre())));
        Map<UUID, ProductoInfo> productos = new LinkedHashMap<>();
        Map<UUID, Articulo> deProducto = new HashMap<>();
        for (Articulo a : articulos) {
            for (ProductoInfo p : a.productos()) {
                productos.put(p.id(), p);
                deProducto.put(p.id(), a);
            }
        }
        return new Contenido(articulos, productos, deProducto);
    }

    /** La categoría y todas sus subcategorías. */
    public Set<UUID> conSubcategorias(UUID categoriaId) {
        List<CategoriaInfo> todas = catalogo.categorias();
        Set<UUID> r = new HashSet<>();
        r.add(categoriaId);
        boolean cambio = true;
        while (cambio) {
            cambio = false;
            for (CategoriaInfo c : todas) {
                if (c.padreId() != null && r.contains(c.padreId()) && r.add(c.id())) cambio = true;
            }
        }
        return r;
    }

    /** Minúsculas y sin tildes. */
    public static String normalizar(String texto) {
        if (texto == null) return "";
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase();
    }

    /** Todas las palabras de la búsqueda están en el nombre o en el código de alguno de sus productos. */
    public static boolean coincide(Articulo a, String busqueda) {
        if (busqueda == null || busqueda.isBlank()) return true;
        StringBuilder texto = new StringBuilder(normalizar(a.nombre()));
        for (ProductoInfo p : a.productos()) {
            texto.append(' ').append(normalizar(p.nombre())).append(' ').append(normalizar(p.codigo()));
        }
        String t = texto.toString();
        for (String palabra : normalizar(busqueda).trim().split("\\s+")) {
            if (!t.contains(palabra)) return false;
        }
        return true;
    }
}
