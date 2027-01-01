package pe.gestion.simuladores.servicio;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.catalogo.CatalogoApi.CategoriaInfo;
import pe.gestion.catalogo.CatalogoApi.ProductoInfo;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.simuladores.calculo.Rentabilidad;
import pe.gestion.simuladores.calculo.Rentabilidad.Grupo;
import pe.gestion.compartido.exportacion.Tabla;
import pe.gestion.simuladores.servicio.HistorialVentas.LineaCosteada;

/** Rentabilidad de lo vendido por producto o categoría en un rango. */
@Service
public class RentabilidadServicio {

    public static final String PRODUCTO = "PRODUCTO";
    public static final String CATEGORIA = "CATEGORIA";
    public static final String SIN_CATEGORIA = "Sin categoría";

    public record Reporte(LocalDate desde, LocalDate hasta, UUID sedeId, UUID categoriaId, String agrupar,
                         String orden, List<Rentabilidad.Fila> filas, Rentabilidad.Totales totales) {}

    private final HistorialVentas historial;
    private final CatalogoApi catalogo;
    private final SedeConsulta sedes;

    RentabilidadServicio(HistorialVentas historial, CatalogoApi catalogo, SedeConsulta sedes) {
        this.historial = historial;
        this.catalogo = catalogo;
        this.sedes = sedes;
    }

    /** La categoría y todas sus subcategorías. */
    static Set<UUID> conSubcategorias(UUID raiz, List<CategoriaInfo> categorias) {
        Set<UUID> resultado = new HashSet<>();
        resultado.add(raiz);
        boolean cambio = true;
        while (cambio) {
            cambio = false;
            for (CategoriaInfo c : categorias) {
                if (c.padreId() != null && resultado.contains(c.padreId()) && resultado.add(c.id())) cambio = true;
            }
        }
        return resultado;
    }

    @Transactional(readOnly = true)
    public Reporte reporte(LocalDate desde, LocalDate hasta, UUID sedeId, UUID categoriaId, String agrupar,
                           String orden) {
        LocalDate h = hasta == null ? Fechas.hoy() : hasta;
        LocalDate d = desde == null ? h.minusDays(29) : desde;
        if (d.isAfter(h)) {
            throw ErrorNegocio.validacion("desde", "La fecha de inicio no puede ser posterior a la de fin");
        }
        if (ChronoUnit.DAYS.between(d, h) >= 366) {
            throw ErrorNegocio.validacion("hasta", "El rango no puede pasar de 366 días");
        }
        String agrupacion = agrupar == null ? PRODUCTO : agrupar;
        if (!PRODUCTO.equals(agrupacion) && !CATEGORIA.equals(agrupacion)) {
            throw ErrorNegocio.validacion("agrupar", "Agrupe por PRODUCTO o CATEGORIA");
        }
        String ordenado = orden == null ? Rentabilidad.MARGEN : orden;
        if (!Rentabilidad.ORDENES.contains(ordenado)) {
            throw ErrorNegocio.validacion("orden", "Ordene por MARGEN, VENTA, UNIDADES o MARGEN_PORCENTAJE");
        }
        // Con sedeId, esa sede (si hay acceso); sin él, las sedes del usuario.
        java.util.Optional<java.util.Set<UUID>> visibles = sedes.paraConsulta(sedeId);
        List<CategoriaInfo> categorias = catalogo.categorias();
        Map<UUID, CategoriaInfo> porId = categorias.stream().collect(Collectors.toMap(CategoriaInfo::id, c -> c));
        Set<UUID> filtro = null;
        if (categoriaId != null) {
            if (!porId.containsKey(categoriaId)) {
                throw ErrorNegocio.validacion("categoriaId", "Categoría no encontrada");
            }
            filtro = conSubcategorias(categoriaId, categorias);
        }

        List<LineaCosteada> lineas = historial.lineas(d, h, sedeId, null).stream()
                .filter(l -> visibles.map(v -> v.contains(l.linea().sedeId())).orElse(true)).toList();
        Map<UUID, ProductoInfo> productos = catalogo.productos(lineas.stream().map(l -> l.linea().productoId())
                .collect(Collectors.toSet()));
        List<Rentabilidad.Linea> entradas = new ArrayList<>();
        for (LineaCosteada lc : lineas) {
            ProductoInfo p = productos.get(lc.linea().productoId());
            UUID categoria = p == null ? null : p.categoriaId();
            if (filtro != null && (categoria == null || !filtro.contains(categoria))) continue;
            Grupo grupo;
            if (PRODUCTO.equals(agrupacion)) {
                grupo = new Grupo(lc.linea().productoId(), p == null ? null : p.codigo(), p == null ? null : p.nombre());
            } else if (categoria == null || !porId.containsKey(categoria)) {
                grupo = new Grupo(null, null, SIN_CATEGORIA);
            } else {
                grupo = new Grupo(categoria, null, porId.get(categoria).nombre());
            }
            entradas.add(new Rentabilidad.Linea(grupo, lc.linea().cantidad(), lc.linea().bruto(),
                    lc.linea().descuento(), lc.linea().cuponProrrateado(), lc.costo()));
        }
        Rentabilidad.Resultado r = Rentabilidad.calcular(entradas, ordenado);
        return new Reporte(d, h, sedeId, categoriaId, agrupacion, ordenado, r.filas(), r.totales());
    }

    /** Con la columna "Venta sin costo": la venta neta que no suma en el margen (cambio margen-ventas-sin-costo). */
    public static Tabla tabla(Reporte r) {
        List<String> encabezados = List.of("Posición", "Código", PRODUCTO.equals(r.agrupar()) ? "Producto" : "Categoría",
                "Unidades", "Venta bruta", "Descuentos", "Cupón", "Venta neta", "Costo", "Margen", "Margen % venta",
                "Margen % costo", "Participación %", "Venta sin costo");
        List<List<Object>> filas = r.filas().stream().map(f -> java.util.Arrays.<Object>asList(f.posicion(), f.codigo(),
                f.nombre(), f.unidades(), f.ventaBruta(), f.descuentos(), f.cupon(), f.ventaNeta(), f.costo(),
                f.margen(), f.margenVenta(), f.margenCosto(), f.participacion(), f.ventaNetaSinCosto())).toList();
        Rentabilidad.Totales t = r.totales();
        List<Object> totales = java.util.Arrays.asList(null, null, "Total", t.unidades(), t.ventaBruta(),
                t.descuentos(), t.cupon(), t.ventaNeta(), t.costo(), t.margen(), t.margenVenta(), t.margenCosto(),
                t.margen() == null || t.margen().signum() == 0 ? null : java.math.BigDecimal.valueOf(100).setScale(2),
                t.ventaNetaSinCosto());
        return new Tabla("Rentabilidad", encabezados, filas, totales);
    }
}
