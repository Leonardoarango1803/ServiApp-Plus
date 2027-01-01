package pe.gestion.reportes.consulta;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import pe.gestion.compartido.api.FuenteReporte;
import pe.gestion.compartido.api.FuenteReporte.Campo;
import pe.gestion.reportes.consulta.Definicion.Columna;
import pe.gestion.reportes.consulta.Definicion.Filtro;
import pe.gestion.reportes.consulta.Definicion.Grafico;

/**
 * Quita de un diseño los costos y la ganancia, para quien no puede verlos. Se aplica antes de armar la consulta: así un
 * orden, un filtro o un cálculo tampoco los dejan averiguar. Recibe diseños ya validados.
 */
public final class LimpiezaCostos {

    private LimpiezaCostos() {}

    /** Si el diseño usa algún campo de costo, en una columna o en un filtro. */
    public static boolean usa(FuenteReporte fuente, Definicion d) {
        return d.columnasSeguras().stream().anyMatch(c -> c.formula() == null && costo(fuente, c.codigo()))
                || usa(fuente, d.filtrosSeguros());
    }

    public static boolean usa(FuenteReporte fuente, List<Filtro> filtros) {
        return filtros.stream().anyMatch(f -> costo(fuente, f.campo()));
    }

    /**
     * El diseño sin campos de costo ni lo que depende de ellos: cálculos, filtros, órdenes y series del gráfico. Vacío si
     * no queda ninguna columna o si agrupa por un costo, porque sin ese grupo el resultado sería otro.
     */
    public static Optional<Definicion> limpiar(FuenteReporte fuente, Definicion d) {
        if (!usa(fuente, d)) return Optional.of(d);
        Set<String> quitadas = new HashSet<>();
        for (Columna c : d.columnasSeguras()) {
            if (c.formula() == null && costo(fuente, c.codigo())) quitadas.add(c.codigo());
        }
        if (d.agruparSeguro().stream().anyMatch(quitadas::contains)) return Optional.empty();
        // Un cálculo solo usa campos, nunca otro cálculo: basta una pasada.
        Set<String> campos = Set.copyOf(quitadas);
        for (Columna c : d.columnasSeguras()) {
            if (c.formula() != null && Formula.referencias(Formula.analizar(c.formula())).stream()
                    .anyMatch(r -> campos.contains(r.codigo()))) {
                quitadas.add(c.codigo());
            }
        }
        List<Columna> columnas = d.columnasSeguras().stream().filter(c -> !quitadas.contains(c.codigo())).toList();
        if (columnas.isEmpty()) return Optional.empty();
        return Optional.of(new Definicion(columnas,
                d.filtrosSeguros().stream().filter(f -> !costo(fuente, f.campo())).toList(), d.agrupar(),
                d.ordenSeguro().stream().filter(o -> !quitadas.contains(o.columna())).toList(),
                grafico(d.grafico(), quitadas)));
    }

    private static Grafico grafico(Grafico g, Set<String> quitadas) {
        if (g == null) return null;
        List<String> series = g.series().stream().filter(s -> !quitadas.contains(s)).toList();
        return series.isEmpty() ? null : new Grafico(g.tipo(), series);
    }

    private static boolean costo(FuenteReporte fuente, String codigo) {
        Campo c = fuente.campo(codigo);
        return c != null && c.costo();
    }
}
