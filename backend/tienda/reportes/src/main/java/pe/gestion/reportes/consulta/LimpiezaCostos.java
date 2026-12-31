package pe.gestion.reportes.consulta;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import pe.gestion.compartido.api.FuenteReporte;
import pe.gestion.compartido.api.FuenteReporte.Campo;
import pe.gestion.reportes.consulta.Definicion.Columna;
import pe.gestion.reportes.consulta.Definicion.Filtro;
import pe.gestion.reportes.consulta.Definicion.Grafico;
import pe.gestion.reportes.consulta.Definicion.Orden;

/**
 * Diseño de un reporte sin los campos de costo, para quien no tiene {@link FuenteReporte#PERMISO_COSTOS} (cambio
 * permiso-costos-y-ganancia, D4). Quita las columnas de costo, las calculadas que las usan, y los filtros, órdenes y
 * series del gráfico sobre lo quitado. No toca la base: se aplica antes de armar la consulta, así que los costos no
 * llegan ni a los totales.
 */
public final class LimpiezaCostos {

    /**
     * El diseño limpio. {@code ocultos}: se quitó algo. {@code inutilizable}: sin costos no queda ninguna columna, o el
     * reporte agrupaba por un costo; sin ese grupo el resultado sería otro reporte.
     */
    public record Limpio(Definicion definicion, boolean ocultos, boolean inutilizable) {}

    private LimpiezaCostos() {}

    /** Códigos de los campos de costo de la fuente. */
    public static Set<String> camposCosto(FuenteReporte fuente) {
        Set<String> r = new HashSet<>();
        for (Campo c : fuente.campos()) if (c.costo()) r.add(c.codigo());
        return r;
    }

    /** Si algún filtro usa un campo de costo. */
    public static boolean filtranPorCosto(FuenteReporte fuente, List<Filtro> filtros) {
        Set<String> costo = camposCosto(fuente);
        return filtros != null && filtros.stream().anyMatch(f -> f != null && costo.contains(f.campo()));
    }

    public static Limpio limpiar(FuenteReporte fuente, Definicion d) {
        Set<String> costo = camposCosto(fuente);
        if (d == null || costo.isEmpty()) return new Limpio(d, false, false);
        Set<String> quitadas = new HashSet<>();
        for (Columna c : d.columnasSeguras()) {
            if (c != null && c.formula() == null && costo.contains(c.codigo())) quitadas.add(c.codigo());
        }
        // Una fórmula solo usa columnas que no son calculadas, así que basta una pasada.
        for (Columna c : d.columnasSeguras()) {
            if (c != null && c.formula() != null && usaQuitadas(c.formula(), quitadas)) quitadas.add(c.codigo());
        }
        List<Columna> columnas = d.columnasSeguras().stream()
                .filter(c -> c == null || !quitadas.contains(c.codigo())).toList();
        List<Filtro> filtros = d.filtrosSeguros().stream()
                .filter(f -> f == null || !costo.contains(f.campo())).toList();
        List<Orden> orden = d.ordenSeguro().stream()
                .filter(o -> o == null || !quitadas.contains(o.columna())).toList();
        Grafico grafico = d.grafico();
        if (grafico != null && grafico.series() != null) {
            List<String> series = grafico.series().stream().filter(s -> !quitadas.contains(s)).toList();
            grafico = series.isEmpty() ? null : new Grafico(grafico.tipo(), series);
        }
        boolean ocultos = !quitadas.isEmpty() || filtros.size() != d.filtrosSeguros().size()
                || orden.size() != d.ordenSeguro().size();
        boolean inutilizable = columnas.isEmpty() || d.agruparSeguro().stream().anyMatch(quitadas::contains);
        if (!ocultos) return new Limpio(d, false, false);
        return new Limpio(new Definicion(columnas, filtros, d.agrupar(), orden, grafico), true, inutilizable);
    }

    /** Una fórmula que no se puede leer se trata como si usara costos: se quita, no se arriesga. */
    private static boolean usaQuitadas(String formula, Set<String> quitadas) {
        if (quitadas.isEmpty()) return false;
        try {
            return Formula.referencias(Formula.analizar(formula)).stream()
                    .anyMatch(r -> quitadas.contains(r.codigo()));
        } catch (RuntimeException e) {
            return true;
        }
    }
}
