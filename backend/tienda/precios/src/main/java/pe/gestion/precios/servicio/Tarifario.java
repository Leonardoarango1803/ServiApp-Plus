package pe.gestion.precios.servicio;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import pe.gestion.catalogo.CatalogoApi.CategoriaInfo;
import pe.gestion.catalogo.CatalogoApi.ProductoInfo;

/**
 * Foto de lo necesario para calcular el precio sugerido de varios productos: parámetros de la empresa, árbol de
 * categorías, márgenes por categoría y producto, y últimos costos de compra.
 */
public final class Tarifario {

    public static final String ORIGEN_PRODUCTO = "PRODUCTO";
    public static final String ORIGEN_CATEGORIA = "CATEGORIA";
    public static final String ORIGEN_EMPRESA = "EMPRESA";
    public static final String SIN_COSTO = "SIN_COSTO";
    public static final String SIN_PRECIO = "SIN_PRECIO";

    public record Calculo(BigDecimal costoPromedio, BigDecimal ultimoCosto, BigDecimal costoBase,
                          BigDecimal margenObjetivo, String origenMargen, UUID origenMargenId, BigDecimal margenReal,
                          BigDecimal precioSugerido, String motivoSinSugerido) {}

    private final BigDecimal margenEmpresa;
    private final String baseCosto;
    private final String redondeo;
    private final Map<UUID, UUID> padres = new HashMap<>();
    private final Map<UUID, BigDecimal> margenCategoria;
    private final Map<UUID, BigDecimal> margenProducto;
    private final Map<UUID, BigDecimal> ultimosCostos;

    public Tarifario(BigDecimal margenEmpresa, String baseCosto, String redondeo, List<CategoriaInfo> categorias,
              Map<UUID, BigDecimal> margenCategoria, Map<UUID, BigDecimal> margenProducto,
              Map<UUID, BigDecimal> ultimosCostos) {
        this.margenEmpresa = margenEmpresa;
        this.baseCosto = baseCosto;
        this.redondeo = redondeo;
        categorias.forEach(c -> padres.put(c.id(), c.padreId()));
        this.margenCategoria = margenCategoria;
        this.margenProducto = margenProducto;
        this.ultimosCostos = ultimosCostos;
    }

    public String baseCosto() { return baseCosto; }
    public String redondeo() { return redondeo; }

    public Calculo calcular(ProductoInfo p) {
        BigDecimal promedio = p.costo();
        BigDecimal ultimo = ultimosCostos.get(p.id());
        BigDecimal base = CalculoPrecio.ULTIMA_COMPRA.equals(baseCosto) && ultimo != null ? ultimo : promedio;
        BigDecimal margen = margenProducto.get(p.id());
        String origen = ORIGEN_PRODUCTO;
        UUID origenId = margen != null ? p.id() : null;
        if (margen == null) {
            Set<UUID> vistos = new HashSet<>();
            UUID c = p.categoriaId();
            while (c != null && vistos.add(c)) {
                if (margenCategoria.containsKey(c)) {
                    margen = margenCategoria.get(c);
                    origen = ORIGEN_CATEGORIA;
                    origenId = c;
                    break;
                }
                c = padres.get(c);
            }
        }
        if (margen == null) {
            margen = margenEmpresa;
            origen = ORIGEN_EMPRESA;
            origenId = null;
        }
        BigDecimal sugerido = CalculoPrecio.sugerido(base, margen, redondeo);
        return new Calculo(promedio, ultimo, base, margen, origen, origenId, CalculoPrecio.margen(p.precioPuesto(), base),
                sugerido, sugerido == null ? SIN_COSTO : null);
    }

    /** La categoría y todas sus subcategorías. */
    public Set<UUID> descendientes(UUID raiz) {
        Map<UUID, List<UUID>> hijos = new HashMap<>();
        padres.forEach((id, padre) -> {
            if (padre != null) hijos.computeIfAbsent(padre, k -> new ArrayList<>()).add(id);
        });
        Set<UUID> resultado = new HashSet<>();
        List<UUID> pendientes = new ArrayList<>(List.of(raiz));
        while (!pendientes.isEmpty()) {
            UUID actual = pendientes.removeLast();
            if (resultado.add(actual)) pendientes.addAll(hijos.getOrDefault(actual, List.of()));
        }
        return resultado;
    }

    public boolean existeCategoria(UUID id) {
        return padres.containsKey(id);
    }
}
