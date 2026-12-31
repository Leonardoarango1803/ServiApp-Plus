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
import pe.gestion.reportes.consulta.LimpiezaCostos.Limpio;

/** Cambio permiso-costos-y-ganancia, tarea 1.1: el diseño sin los campos de costo, sin base de datos (D4). */
class LimpiezaCostosTest {

    private static final FuenteReporte FUENTE = new FuenteReporte.Simple("LINEAS", "Líneas", "Ventas", "VENTAS",
            "VENTAS:VER", "rpt_lineas", "fecha", "sede_id", List.of(
            new Campo("fecha", "Fecha", FuenteReporte.FECHA, "fecha"),
            new Campo("categoria", "Categoría", FuenteReporte.TEXTO, "categoria"),
            new Campo("ventaNeta", "Venta neta", FuenteReporte.DINERO, "venta_neta"),
            new Campo("costo", "Costo", FuenteReporte.DINERO, "costo").deCosto(),
            new Campo("margen", "Margen", FuenteReporte.DINERO, "margen").deCosto()));

    private static Columna col(String codigo, String agregado) {
        return new Columna(codigo, null, agregado, null, null, null);
    }

    private static Columna calculada(String codigo, String formula) {
        return new Columna(codigo, null, null, null, formula, null);
    }

    private static Filtro mayor(String campo, Object valor) {
        return new Filtro(campo, "MAYOR", valor, null, null, null);
    }

    private static List<String> codigos(Definicion d) {
        return d.columnasSeguras().stream().map(Columna::codigo).toList();
    }

    /** Ventas y margen por categoría, con el cálculo del margen sobre la venta, ordenado por margen y con gráfico. */
    private static Definicion ventasYMargen() {
        return new Definicion(List.of(col("categoria", null), col("ventaNeta", "SUMA"), col("margen", "SUMA"),
                calculada("pct", "margen / ventaNeta * 100")),
                List.of(mayor("ventaNeta", 0), mayor("margen", 5)), List.of("categoria"),
                List.of(new Orden("margen", "DESC"), new Orden("categoria", "ASC")),
                new Grafico("BARRAS", List.of("ventaNeta", "margen")));
    }

    @Test
    void quitaColumnasFormulasFiltrosOrdenYSeries() {
        Limpio l = LimpiezaCostos.limpiar(FUENTE, ventasYMargen());
        assertThat(l.ocultos()).isTrue();
        assertThat(l.inutilizable()).isFalse();
        assertThat(codigos(l.definicion())).containsExactly("categoria", "ventaNeta");
        assertThat(l.definicion().filtrosSeguros()).extracting(Filtro::campo).containsExactly("ventaNeta");
        assertThat(l.definicion().ordenSeguro()).extracting(Orden::columna).containsExactly("categoria");
        assertThat(l.definicion().grafico().series()).containsExactly("ventaNeta");
        assertThat(l.definicion().agruparSeguro()).containsExactly("categoria");
    }

    @Test
    void sinSeriesQueQuedenNoHayGrafico() {
        Definicion d = new Definicion(List.of(col("categoria", null), col("ventaNeta", "SUMA"),
                col("costo", "SUMA")), null, List.of("categoria"), null, new Grafico("TORTA", List.of("costo")));
        Limpio l = LimpiezaCostos.limpiar(FUENTE, d);
        assertThat(l.definicion().grafico()).isNull();
        assertThat(codigos(l.definicion())).containsExactly("categoria", "ventaNeta");
    }

    @Test
    void soloCostosQuedaSinColumnas() {
        Definicion d = new Definicion(List.of(col("costo", null), calculada("doble", "costo * 2")), null, null,
                null, null);
        Limpio l = LimpiezaCostos.limpiar(FUENTE, d);
        assertThat(l.ocultos()).isTrue();
        assertThat(l.inutilizable()).isTrue();
    }

    @Test
    void agruparPorUnCostoLoVuelveInutilizable() {
        Definicion d = new Definicion(List.of(col("margen", null), col("ventaNeta", "SUMA")), null,
                List.of("margen"), null, null);
        assertThat(LimpiezaCostos.limpiar(FUENTE, d).inutilizable()).isTrue();
    }

    @Test
    void unFiltroPorCostoSeQuitaAunqueNoSeaColumna() {
        Definicion d = new Definicion(List.of(col("categoria", null)), List.of(mayor("margen", 5)), null, null,
                null);
        Limpio l = LimpiezaCostos.limpiar(FUENTE, d);
        assertThat(l.ocultos()).isTrue();
        assertThat(l.definicion().filtrosSeguros()).isEmpty();
        assertThat(LimpiezaCostos.filtranPorCosto(FUENTE, d.filtrosSeguros())).isTrue();
        assertThat(LimpiezaCostos.filtranPorCosto(FUENTE, List.of(mayor("ventaNeta", 1)))).isFalse();
    }

    @Test
    void unDisenoSinCostosNoCambia() {
        Definicion d = new Definicion(List.of(col("categoria", null), col("ventaNeta", "SUMA"),
                calculada("mitad", "ventaNeta / 2")), null, List.of("categoria"), null, null);
        Limpio l = LimpiezaCostos.limpiar(FUENTE, d);
        assertThat(l.ocultos()).isFalse();
        assertThat(l.inutilizable()).isFalse();
        assertThat(l.definicion()).isSameAs(d);
    }

    @Test
    void unaCalculadaConElMismoNombreQueUnCostoNoSeConfunde() {
        Definicion d = new Definicion(List.of(col("ventaNeta", null), calculada("costoEstimado", "ventaNeta * 0.6")),
                null, null, null, null);
        assertThat(LimpiezaCostos.limpiar(FUENTE, d).ocultos()).isFalse();
    }
}
