package pe.gestion.reportes;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import pe.gestion.compartido.api.FuenteReporte;
import pe.gestion.compartido.api.FuenteReporte.Campo;
import pe.gestion.reportes.consulta.Definicion;
import pe.gestion.reportes.consulta.Definicion.Columna;
import pe.gestion.reportes.consulta.Definicion.Filtro;
import pe.gestion.reportes.consulta.Definicion.Grafico;
import pe.gestion.reportes.consulta.Definicion.Orden;
import pe.gestion.reportes.consulta.LimpiezaCostos;
import pe.gestion.reportes.consulta.ValidadorDefinicion;

/** Cambio permiso-costos-y-ganancia, tarea 1.1: el diseño de un reporte sin sus costos ni su ganancia. */
class LimpiezaCostosTest {

    private static final FuenteReporte FUENTE = new FuenteReporte.Simple("VENTAS_LINEAS", "Líneas", "Ventas", "VENTAS",
            "VENTAS:VER", "rpt_ventas_lineas", "fecha", "sede_id", List.of(
            new Campo("fecha", "Fecha", FuenteReporte.FECHA, "fecha"),
            new Campo("categoria", "Categoría", FuenteReporte.TEXTO, "categoria"),
            new Campo("cantidad", "Cantidad", FuenteReporte.DECIMAL, "cantidad"),
            new Campo("ventaNeta", "Venta neta", FuenteReporte.DINERO, "venta_neta"),
            new Campo("costo", "Costo", FuenteReporte.DINERO, "costo").deCosto(),
            new Campo("margen", "Margen", FuenteReporte.DINERO, "margen").deCosto()));

    private static Columna campo(String codigo) {
        return new Columna(codigo, null, null, null, null, null);
    }

    private static Columna suma(String codigo) {
        return new Columna(codigo, null, "SUMA", null, null, null);
    }

    private static Columna formula(String codigo, String formula) {
        return new Columna(codigo, null, null, null, formula, null);
    }

    private static Filtro mayor(String campo, Object valor) {
        return new Filtro(campo, "MAYOR", valor, null, null, null);
    }

    private static List<String> codigos(Definicion d) {
        return d.columnasSeguras().stream().map(Columna::codigo).toList();
    }

    /** Limpia y comprueba que lo que queda sigue siendo un diseño válido. */
    private static Definicion limpio(Definicion d) {
        ValidadorDefinicion.validar(FUENTE, d);
        Definicion r = LimpiezaCostos.limpiar(FUENTE, d).orElseThrow();
        ValidadorDefinicion.validar(FUENTE, r);
        assertThat(LimpiezaCostos.usa(FUENTE, r)).isFalse();
        return r;
    }

    @Test
    void sinCostosQuedaIgual() {
        Definicion d = new Definicion(List.of(campo("categoria"), suma("ventaNeta")), List.of(mayor("ventaNeta", 5)),
                List.of("categoria"), List.of(new Orden("ventaNeta", "DESC")),
                new Grafico("BARRAS", List.of("ventaNeta")));
        assertThat(LimpiezaCostos.usa(FUENTE, d)).isFalse();
        assertThat(LimpiezaCostos.limpiar(FUENTE, d)).contains(d);
    }

    @Test
    void quitaColumnasFormulasOrdenYSeries() {
        Definicion d = new Definicion(List.of(campo("categoria"), suma("ventaNeta"), suma("margen"),
                formula("margenPct", "margen / ventaNeta * 100"), formula("negativo", "-(1 + (costo) * 2)"),
                suma("costo"), formula("doble", "ventaNeta * 2")), null, List.of("categoria"),
                List.of(new Orden("margen", "DESC"), new Orden("margenPct", "ASC"), new Orden("ventaNeta", "DESC")),
                new Grafico("LINEAS", List.of("margenPct", "ventaNeta", "margen")));
        assertThat(LimpiezaCostos.usa(FUENTE, d)).isTrue();
        Definicion r = limpio(d);
        assertThat(codigos(r)).containsExactly("categoria", "ventaNeta", "doble");
        assertThat(r.orden()).containsExactly(new Orden("ventaNeta", "DESC"));
        assertThat(r.grafico()).isEqualTo(new Grafico("LINEAS", List.of("ventaNeta")));
        assertThat(r.agrupar()).containsExactly("categoria");
    }

    @Test
    void quitaElGraficoSinSeries() {
        Definicion r = limpio(new Definicion(List.of(campo("categoria"), suma("ventaNeta"), suma("margen")), null,
                List.of("categoria"), null, new Grafico("TORTA", List.of("margen"))));
        assertThat(r.grafico()).isNull();
        assertThat(codigos(r)).containsExactly("categoria", "ventaNeta");
    }

    @Test
    void quitaLosFiltrosAunqueNoHayaColumnasDeCosto() {
        Definicion d = new Definicion(List.of(campo("categoria"), campo("cantidad")),
                List.of(mayor("margen", 5), mayor("cantidad", 1)), null, null, null);
        assertThat(LimpiezaCostos.usa(FUENTE, d)).isTrue();
        assertThat(limpio(d).filtros()).containsExactly(mayor("cantidad", 1));
    }

    @Test
    void contarUnCostoTambienEsUnCosto() {
        Definicion r = limpio(new Definicion(List.of(campo("categoria"),
                new Columna("costo", "Filas", "CONTEO", null, null, null)), null, List.of("categoria"), null, null));
        assertThat(codigos(r)).containsExactly("categoria");
    }

    @Test
    void sinColumnasOAgrupadoPorUnCostoNoSePuedeUsar() {
        assertThat(LimpiezaCostos.limpiar(FUENTE, new Definicion(List.of(campo("margen"),
                formula("doble", "margen * 2")), null, null, null, null))).isEmpty();
        assertThat(LimpiezaCostos.limpiar(FUENTE, new Definicion(List.of(campo("costo"), suma("ventaNeta")), null,
                List.of("costo"), null, null))).isEmpty();
    }
}
