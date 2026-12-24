package pe.gestion.reportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import pe.gestion.compartido.api.FuenteReporte;
import pe.gestion.compartido.api.FuenteReporte.Campo;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.reportes.consulta.ConstructorConsulta;
import pe.gestion.reportes.consulta.ConstructorConsulta.Plan;
import pe.gestion.reportes.consulta.Definicion;
import pe.gestion.reportes.consulta.Definicion.Columna;
import pe.gestion.reportes.consulta.Definicion.Filtro;
import pe.gestion.reportes.consulta.Definicion.Grafico;
import pe.gestion.reportes.consulta.Definicion.Orden;
import pe.gestion.reportes.consulta.FechasRelativas;
import pe.gestion.reportes.consulta.FechasRelativas.Rango;
import pe.gestion.reportes.consulta.Formula;
import pe.gestion.reportes.consulta.ValidadorDefinicion;

/** Cambio reportes-personalizados, tarea 3.1: piezas puras del motor de reportes. */
class MotorReportesTest {

    static final LocalDate HOY = LocalDate.of(2027, 7, 20); // martes

    static final FuenteReporte LINEAS = new FuenteReporte.Simple("VENTAS_LINEAS", "Líneas", "Ventas", "VENTAS",
            "VENTAS:VER", "rpt_ventas_lineas", "fecha", "sede_id", List.of(
            new Campo("fecha", "Fecha", FuenteReporte.FECHA, "fecha"),
            new Campo("sede", "Sede", FuenteReporte.TEXTO, "sede"),
            new Campo("producto", "Producto", FuenteReporte.TEXTO, "producto"),
            new Campo("categoria", "Categoría", FuenteReporte.TEXTO, "categoria"),
            new Campo("cantidad", "Cantidad", FuenteReporte.DECIMAL, "cantidad"),
            new Campo("ventaNeta", "Venta neta", FuenteReporte.DINERO, "venta_neta"),
            new Campo("margen", "Margen", FuenteReporte.DINERO, "margen")));

    static Columna col(String codigo) {
        return new Columna(codigo, null, null, null, null, null);
    }

    static Columna suma(String codigo) {
        return new Columna(codigo, null, "SUMA", null, null, null);
    }

    static Columna calculada(String codigo, String formula) {
        return new Columna(codigo, null, null, null, formula, null);
    }

    static Filtro filtro(String campo, String operador, Object valor) {
        return new Filtro(campo, operador, valor, null, null, null);
    }

    static Definicion def(List<Columna> columnas, List<Filtro> filtros, List<String> agrupar, Grafico grafico) {
        return new Definicion(columnas, filtros, agrupar, null, grafico);
    }

    static String campoError(Runnable r) {
        try {
            r.run();
        } catch (ErrorNegocio e) {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> errores = (List<Map<String, Object>>) e.propiedades().get("errores");
            return errores.get(0).get("campo") + ": " + e.getMessage();
        }
        throw new AssertionError("Se esperaba un error de validación");
    }

    // ---------- Fechas relativas ----------

    @Test
    void fechasRelativas() {
        assertThat(FechasRelativas.resolver("MES_ANTERIOR", null, HOY))
                .isEqualTo(new Rango(LocalDate.of(2027, 6, 1), LocalDate.of(2027, 6, 30)));
        assertThat(FechasRelativas.resolver("ULTIMOS_N_DIAS", 7, HOY))
                .isEqualTo(new Rango(LocalDate.of(2027, 7, 14), HOY));
        assertThat(FechasRelativas.resolver("SEMANA_ACTUAL", null, HOY))
                .isEqualTo(new Rango(LocalDate.of(2027, 7, 19), HOY));
        assertThat(FechasRelativas.resolver("SEMANA_ANTERIOR", null, HOY))
                .isEqualTo(new Rango(LocalDate.of(2027, 7, 12), LocalDate.of(2027, 7, 18)));
        LocalDate domingo = LocalDate.of(2027, 7, 25);
        assertThat(FechasRelativas.resolver("SEMANA_ACTUAL", null, domingo))
                .isEqualTo(new Rango(LocalDate.of(2027, 7, 19), domingo));
        assertThat(FechasRelativas.resolver("ANIO_ACTUAL", null, HOY)).isEqualTo(new Rango(LocalDate.of(2027, 1, 1), HOY));
        assertThat(FechasRelativas.resolver("MES_ACTUAL", null, HOY)).isEqualTo(new Rango(LocalDate.of(2027, 7, 1), HOY));
        assertThat(FechasRelativas.resolver("MES_ANTERIOR", null, LocalDate.of(2027, 1, 10)))
                .isEqualTo(new Rango(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)));
        assertThat(FechasRelativas.resolver("AYER", null, HOY)).isEqualTo(new Rango(HOY.minusDays(1), HOY.minusDays(1)));
        assertThat(FechasRelativas.resolver("HOY", null, HOY)).isEqualTo(new Rango(HOY, HOY));
    }

    // ---------- Fórmulas ----------

    static String sql(String formula) {
        return Formula.sql(Formula.analizar(formula), c -> c);
    }

    @Test
    void formulasPrecedenciaParentesisYSigno() {
        assertThat(sql("1 + 2 * 3")).isEqualTo("(1::numeric + (2::numeric * 3::numeric))");
        assertThat(sql("(1 + 2) * 3")).isEqualTo("((1::numeric + 2::numeric) * 3::numeric)");
        assertThat(sql("10 - 4 - 3")).isEqualTo("((10::numeric - 4::numeric) - 3::numeric)");
        assertThat(sql("-a * 2.5")).isEqualTo("((-(a)::numeric) * 2.5::numeric)");
        assertThat(sql("margen / ventaNeta * 100"))
                .isEqualTo("(((margen)::numeric / NULLIF((ventaNeta)::numeric, 0)) * 100::numeric)");
        assertThat(Formula.referencias(Formula.analizar("a + b * a"))).extracting(Formula.Referencia::codigo)
                .containsExactly("a", "b", "a");
    }

    @Test
    void formulasConErroresDeSintaxis() {
        assertThatThrownBy(() -> Formula.analizar("a +")).hasMessageContaining("posición 4");
        assertThatThrownBy(() -> Formula.analizar("a $ b")).hasMessageContaining("'$'").hasMessageContaining("posición 3");
        assertThatThrownBy(() -> Formula.analizar("(a + b")).hasMessageContaining("Falta ')'");
        assertThatThrownBy(() -> Formula.analizar("2. + a")).hasMessageContaining("incompleto");
        assertThatThrownBy(() -> Formula.analizar("a b")).hasMessageContaining("Sobra 'b'");
        assertThatThrownBy(() -> Formula.analizar("  ")).hasMessageContaining("vacía");
        assertThatThrownBy(() -> Formula.analizar("a; drop table x")).hasMessageContaining("posición 2");
    }

    // ---------- Validador ----------

    @Test
    void campoQueNoExiste() {
        assertThat(campoError(() -> ValidadorDefinicion.validar(LINEAS,
                def(List.of(col("producto"), col("talla")), null, null, null))))
                .startsWith("columnas[1].codigo").contains("talla");
    }

    @Test
    void operadorQueNoCorresponde() {
        assertThat(campoError(() -> ValidadorDefinicion.validar(LINEAS, def(List.of(col("producto")),
                List.of(filtro("ventaNeta", "CONTIENE", "1")), null, null))))
                .startsWith("filtros[0].operador");
        assertThat(campoError(() -> ValidadorDefinicion.validar(LINEAS, def(List.of(col("producto")),
                List.of(filtro("ventaNeta", "MAYOR", "cien")), null, null))))
                .startsWith("filtros[0].valor");
        assertThat(campoError(() -> ValidadorDefinicion.validar(LINEAS, def(List.of(col("producto")),
                List.of(new Filtro("fecha", "RELATIVO", null, null, "ULTIMOS_N_DIAS", 0)), null, null))))
                .startsWith("filtros[0].dias");
        assertThat(campoError(() -> ValidadorDefinicion.validar(LINEAS, def(List.of(col("producto")),
                List.of(new Filtro("fecha", "ENTRE", null, List.of("2027-01-01"), null, null)), null, null))))
                .startsWith("filtros[0].valores");
        assertThat(campoError(() -> ValidadorDefinicion.validar(LINEAS, def(List.of(col("producto")),
                List.of(new Filtro("producto", "RELATIVO", null, null, "HOY", null)), null, null))))
                .startsWith("filtros[0].operador");
    }

    @Test
    void columnaSinAgregadoYFormulaConTexto() {
        assertThat(campoError(() -> ValidadorDefinicion.validar(LINEAS,
                def(List.of(col("categoria"), col("producto"), suma("ventaNeta")), null, List.of("categoria"), null))))
                .startsWith("columnas[1].agregado").contains("producto");
        assertThat(campoError(() -> ValidadorDefinicion.validar(LINEAS,
                def(List.of(col("producto"), suma("ventaNeta"), calculada("raro", "producto * 2")), null,
                        List.of("producto"), null))))
                .startsWith("columnas[2].formula").contains("producto");
        assertThat(campoError(() -> ValidadorDefinicion.validar(LINEAS,
                def(List.of(col("producto"), suma("ventaNeta"), calculada("x", "ventaNeta / costo")), null,
                        List.of("producto"), null))))
                .startsWith("columnas[2].formula").contains("costo");
        assertThat(campoError(() -> ValidadorDefinicion.validar(LINEAS,
                def(List.of(col("producto"), new Columna("ventaNeta", null, "SUMA", null, null, null)), null, null,
                        null))))
                .startsWith("columnas[1].agregado");
        assertThat(campoError(() -> ValidadorDefinicion.validar(LINEAS,
                def(List.of(col("producto"), new Columna("producto", null, null, null, null, null)), null, null,
                        null))))
                .startsWith("columnas[1].codigo").contains("repetida");
        assertThat(campoError(() -> ValidadorDefinicion.validar(LINEAS,
                def(List.of(col("categoria"), new Columna("producto", null, "SUMA", null, null, null)), null,
                        List.of("categoria"), null))))
                .startsWith("columnas[1].agregado").contains("numéricas");
    }

    @Test
    void graficoYLimites() {
        assertThat(campoError(() -> ValidadorDefinicion.validar(LINEAS,
                def(List.of(col("producto"), col("ventaNeta")), null, null,
                        new Grafico("BARRAS", List.of("ventaNeta"))))))
                .startsWith("grafico");
        assertThat(campoError(() -> ValidadorDefinicion.validar(LINEAS,
                def(List.of(col("categoria"), suma("ventaNeta"), suma("margen")), null, List.of("categoria"),
                        new Grafico("TORTA", List.of("ventaNeta", "margen"))))))
                .startsWith("grafico.series");
        assertThat(campoError(() -> ValidadorDefinicion.validar(LINEAS,
                def(List.of(col("categoria"), suma("ventaNeta")), null, List.of("categoria"),
                        new Grafico("BARRAS", List.of("categoria"))))))
                .startsWith("grafico.series[0]");
        List<Columna> muchas = new ArrayList<>(Collections.nCopies(31, col("producto")));
        assertThat(campoError(() -> ValidadorDefinicion.validar(LINEAS, def(muchas, null, null, null))))
                .startsWith("columnas:");
        assertThat(campoError(() -> ValidadorDefinicion.validar(LINEAS, def(List.of(
                calculada("x", "1" + " + 1".repeat(100))), null, null, null))))
                .startsWith("columnas[0].formula").contains("300");
        assertThat(campoError(() -> ValidadorDefinicion.validar(LINEAS, def(List.of(
                new Columna("producto", "x".repeat(61), null, null, null, null)), null, null, null))))
                .startsWith("columnas[0].etiqueta");
        assertThat(campoError(() -> ValidadorDefinicion.validar(LINEAS,
                def(List.of(col("producto"), col("sede"), col("categoria"), suma("ventaNeta")), null,
                        List.of("producto", "sede", "categoria"), null))))
                .startsWith("agrupar");
        // Un diseño correcto no falla.
        ValidadorDefinicion.validar(LINEAS, new Definicion(List.of(col("categoria"),
                new Columna("fecha", null, null, "MES", null, null), suma("ventaNeta"), suma("margen"),
                calculada("margenPct", "margen / ventaNeta * 100")),
                List.of(new Filtro("fecha", "RELATIVO", null, null, "MES_ANTERIOR", null),
                        new Filtro("categoria", "EN_LISTA", null, List.of("Polos", "Gorras"), null, null)),
                List.of("categoria", "fecha"), List.of(new Orden("ventaNeta", "DESC")),
                new Grafico("BARRAS", List.of("ventaNeta", "margenPct"))));
    }

    // ---------- Constructor de consultas ----------

    @Test
    void consultaSinAgruparConParametros() {
        Definicion d = new Definicion(List.of(col("producto"), new Columna("ventaNeta", "Neto", null, null, null, "SUMA"),
                calculada("doble", "ventaNeta * 2")),
                List.of(filtro("producto", "CONTIENE", "50%_off'; drop"),
                        new Filtro("categoria", "EN_LISTA", null, List.of("Polos", "Gorras"), null, null),
                        filtro("ventaNeta", "MAYOR", 100),
                        new Filtro("fecha", "RELATIVO", null, null, "MES_ANTERIOR", null)),
                null, List.of(new Orden("ventaNeta", "DESC")), null);
        ValidadorDefinicion.validar(LINEAS, d);
        Plan p = ConstructorConsulta.armar(LINEAS, d, d.filtros(), HOY, 1, 100, null);
        assertThat(p.agrupado()).isFalse();
        assertThat(p.datos().sql()).isEqualTo("SELECT producto AS c0, venta_neta AS c1, "
                + "round(((venta_neta)::numeric * 2::numeric), 2) AS c2 FROM rpt_ventas_lineas WHERE "
                + "producto ILIKE ? ESCAPE '\\' AND categoria = ANY(?) AND venta_neta > ? AND fecha BETWEEN ? AND ? "
                + "ORDER BY c1 DESC NULLS LAST, c0 ASC NULLS LAST, c1 ASC NULLS LAST, c2 ASC NULLS LAST "
                + "LIMIT ? OFFSET ?");
        assertThat(p.datos().parametros()).containsExactly("%50\\%\\_off'; drop%",
                new ConstructorConsulta.Lista("text", List.of("Polos", "Gorras")), new java.math.BigDecimal("100"),
                LocalDate.of(2027, 6, 1), LocalDate.of(2027, 6, 30), 100, 100L);
        assertThat(p.conteo().sql()).startsWith("SELECT count(*) FROM rpt_ventas_lineas WHERE");
        assertThat(p.totales().sql()).startsWith("SELECT sum(venta_neta) AS c1 FROM rpt_ventas_lineas WHERE");
        for (String sql : List.of(p.datos().sql(), p.conteo().sql(), p.totales().sql())) {
            assertThat(sql).doesNotContain("50%", "drop", "Polos", "100", "2027");
        }
    }

    @Test
    void consultaAgrupadaConRollupYPeriodo() {
        Definicion d = new Definicion(List.of(col("sede"), new Columna("fecha", null, null, "MES", null, null),
                suma("ventaNeta"), suma("margen"), calculada("pct", "margen / ventaNeta * 100")),
                null, List.of("sede", "fecha"), List.of(new Orden("ventaNeta", "DESC")), null);
        ValidadorDefinicion.validar(LINEAS, d);
        Plan p = ConstructorConsulta.armar(LINEAS, d, d.filtrosSeguros(), HOY, 0, 100, null);
        assertThat(p.niveles()).isEqualTo(2);
        assertThat(p.datos().sql()).isEqualTo("SELECT * FROM (SELECT sede AS c0, "
                + "date_trunc('month', fecha)::date AS c1, sum(venta_neta) AS c2, sum(margen) AS c3, "
                + "round((((sum(margen))::numeric / NULLIF((sum(venta_neta))::numeric, 0)) * 100::numeric), 2) AS c4, "
                + "GROUPING(sede) AS n1, GROUPING(date_trunc('month', fecha)::date) AS n2 FROM rpt_ventas_lineas "
                + "GROUP BY ROLLUP (sede, date_trunc('month', fecha)::date)) q ORDER BY n1, "
                + "(array_agg(c2) FILTER (WHERE n2 = 1) OVER (PARTITION BY n1, c0))[1] DESC NULLS LAST, "
                + "c0 ASC NULLS LAST, n2, c2 DESC NULLS LAST, c1 ASC NULLS LAST");
        assertThat(p.conteo().sql()).isEqualTo("SELECT count(*) FROM (SELECT 1 FROM rpt_ventas_lineas GROUP BY sede, "
                + "date_trunc('month', fecha)::date) g");
        assertThat(ConstructorConsulta.etiquetaPeriodo("SEMANA", LocalDate.of(2027, 1, 1))).isEqualTo("2026-W53");
        assertThat(ConstructorConsulta.etiquetaPeriodo("MES", HOY)).isEqualTo("2027-07");
        assertThat(ConstructorConsulta.etiquetaPeriodo("ANIO", HOY)).isEqualTo("2027");
        assertThat(ConstructorConsulta.etiquetaPeriodo("DIA", HOY)).isEqualTo("2027-07-20");
    }

    // ---------- Límite de sedes (cambio completar-filtros-por-sede) ----------

    static final UUID NORTE = UUID.fromString("00000000-0000-0000-0000-0000000004f0");

    /** La misma fuente que {@link #LINEAS}, pero declarada de toda la empresa (sin columna de sede). */
    static final FuenteReporte LINEAS_SIN_SEDE = new FuenteReporte.Simple("VENTAS_LINEAS", "Líneas", "Ventas",
            "VENTAS", "VENTAS:VER", "rpt_ventas_lineas", "fecha", null, LINEAS.campos());

    static final String SEDES = "(sede_id IS NULL OR sede_id = ANY(?))";

    static Definicion sinAgrupar() {
        return new Definicion(List.of(col("producto"), new Columna("ventaNeta", null, null, null, null, "SUMA")),
                List.of(filtro("sede", "IGUAL", "Centro"), filtro("ventaNeta", "MAYOR", 100)), null, null, null);
    }

    static Definicion agrupadaPorSede() {
        return new Definicion(List.of(col("sede"), col("categoria"), suma("ventaNeta")),
                List.of(filtro("categoria", "DISTINTO", "Medias")), List.of("sede", "categoria"), null, null);
    }

    @Test
    void conSedesLaCondicionVaPrimeroEnDatosConteoYTotales() {
        Definicion d = sinAgrupar();
        ValidadorDefinicion.validar(LINEAS, d);
        Plan p = ConstructorConsulta.armar(LINEAS, d, d.filtros(), HOY, 0, 100, Set.of(NORTE));
        String where = " FROM rpt_ventas_lineas WHERE " + SEDES + " AND sede = ? AND venta_neta > ?";
        ConstructorConsulta.Lista sedes = new ConstructorConsulta.Lista("uuid", List.of(NORTE));

        assertThat(p.agrupado()).isFalse();
        assertThat(p.datos().sql()).isEqualTo("SELECT producto AS c0, venta_neta AS c1" + where
                + " ORDER BY c0 ASC NULLS LAST, c0 ASC NULLS LAST, c1 ASC NULLS LAST LIMIT ? OFFSET ?");
        assertThat(p.datos().parametros()).containsExactly(sedes, "Centro", new java.math.BigDecimal("100"), 100, 0L);
        assertThat(p.conteo().sql()).isEqualTo("SELECT count(*)" + where);
        assertThat(p.conteo().parametros()).containsExactly(sedes, "Centro", new java.math.BigDecimal("100"));
        assertThat(p.totales().sql()).isEqualTo("SELECT sum(venta_neta) AS c1" + where);
        assertThat(p.totales().parametros()).containsExactly(sedes, "Centro", new java.math.BigDecimal("100"));
        // El id de la sede nunca va en el SQL.
        for (String sql : List.of(p.datos().sql(), p.conteo().sql(), p.totales().sql())) {
            assertThat(sql).doesNotContain(NORTE.toString());
        }
    }

    @Test
    void conSedesLaCondicionVaPrimeroEnElRollupYSuConteo() {
        Definicion d = agrupadaPorSede();
        ValidadorDefinicion.validar(LINEAS, d);
        Plan p = ConstructorConsulta.armar(LINEAS, d, d.filtrosSeguros(), HOY, 0, 100, Set.of(NORTE));
        String where = " FROM rpt_ventas_lineas WHERE " + SEDES + " AND categoria IS DISTINCT FROM ?";
        ConstructorConsulta.Lista sedes = new ConstructorConsulta.Lista("uuid", List.of(NORTE));

        assertThat(p.niveles()).isEqualTo(2);
        assertThat(p.datos().sql()).startsWith("SELECT * FROM (SELECT sede AS c0, categoria AS c1, "
                + "sum(venta_neta) AS c2, GROUPING(sede) AS n1, GROUPING(categoria) AS n2" + where
                + " GROUP BY ROLLUP (sede, categoria)) q ORDER BY ");
        assertThat(p.datos().parametros()).containsExactly(sedes, "Medias");
        assertThat(p.conteo().sql()).isEqualTo("SELECT count(*) FROM (SELECT 1" + where
                + " GROUP BY sede, categoria) g");
        assertThat(p.conteo().parametros()).containsExactly(sedes, "Medias");
        assertThat(p.totales()).isNull();
    }

    @Test
    void conSedesYSinFiltrosLaCondicionEsLaUnica() {
        Definicion d = new Definicion(List.of(col("producto")), null, null, null, null);
        Plan p = ConstructorConsulta.armar(LINEAS, d, d.filtrosSeguros(), HOY, 0, 100, Set.of(NORTE));
        assertThat(p.conteo().sql()).isEqualTo("SELECT count(*) FROM rpt_ventas_lineas WHERE " + SEDES);
        assertThat(p.conteo().parametros())
                .containsExactly(new ConstructorConsulta.Lista("uuid", List.of(NORTE)));
    }

    @Test
    void sinLimiteDeSedesOFuenteDeTodaLaEmpresaElSqlNoCambia() {
        for (Definicion d : List.of(sinAgrupar(), agrupadaPorSede())) {
            Plan sinLimite = ConstructorConsulta.armar(LINEAS, d, d.filtrosSeguros(), HOY, 0, 100, null);
            for (String sql : List.of(sinLimite.datos().sql(), sinLimite.conteo().sql())) {
                assertThat(sql).doesNotContain("sede_id").doesNotContain("uuid");
            }
            assertThat(sinLimite.conteo().parametros()).noneMatch(v -> v instanceof ConstructorConsulta.Lista);
            // Una fuente de toda la empresa no se filtra aunque el usuario tenga sedes.
            assertThat(ConstructorConsulta.armar(LINEAS_SIN_SEDE, d, d.filtrosSeguros(), HOY, 0, 100, Set.of(NORTE)))
                    .isEqualTo(sinLimite);
        }
        Definicion d = sinAgrupar();
        assertThat(ConstructorConsulta.armar(LINEAS, d, d.filtros(), HOY, 0, 100, null).conteo().sql())
                .isEqualTo("SELECT count(*) FROM rpt_ventas_lineas WHERE sede = ? AND venta_neta > ?");
    }

    @Test
    void filtrosAdicionalesReemplazanLosDelMismoCampo() {
        List<Filtro> guardados = List.of(new Filtro("fecha", "RELATIVO", null, null, "MES_ACTUAL", null),
                filtro("sede", "IGUAL", "Centro"));
        List<Filtro> adicionales = List.of(new Filtro("fecha", "ENTRE", null, List.of("2027-01-01", "2027-03-31"),
                null, null));
        assertThat(ConstructorConsulta.combinar(guardados, adicionales)).extracting(Filtro::campo, Filtro::operador)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("sede", "IGUAL"),
                        org.assertj.core.groups.Tuple.tuple("fecha", "ENTRE"));
        assertThat(ConstructorConsulta.combinar(guardados, null)).isSameAs(guardados);
    }
}
