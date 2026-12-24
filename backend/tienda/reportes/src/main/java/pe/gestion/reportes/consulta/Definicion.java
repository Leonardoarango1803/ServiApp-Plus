package pe.gestion.reportes.consulta;

import java.util.List;

/**
 * Diseño de un reporte sobre una fuente: columnas, filtros, agrupación, orden y gráfico. Se guarda como JSON y se
 * valida con {@link ValidadorDefinicion} antes de usarse.
 */
public record Definicion(List<Columna> columnas, List<Filtro> filtros, List<String> agrupar, List<Orden> orden,
                         Grafico grafico) {

    /**
     * Una columna: un campo de la fuente o, con {@code formula}, una columna calculada. {@code agregado} se usa al
     * agrupar; {@code periodo} agrupa una fecha por DIA, SEMANA, MES o ANIO; {@code total} es el total sin agrupar.
     */
    public record Columna(String codigo, String etiqueta, String agregado, String periodo, String formula,
                          String total) {}

    /**
     * Un filtro. {@code valor} para operadores de un valor, {@code valores} para EN_LISTA y ENTRE (desde, hasta),
     * {@code relativo} y {@code dias} para el operador RELATIVO.
     */
    public record Filtro(String campo, String operador, Object valor, List<Object> valores, String relativo,
                         Integer dias) {}

    public record Orden(String columna, String direccion) {}

    public record Grafico(String tipo, List<String> series) {}

    public List<Columna> columnasSeguras() { return columnas == null ? List.of() : columnas; }
    public List<Filtro> filtrosSeguros() { return filtros == null ? List.of() : filtros; }
    public List<String> agruparSeguro() { return agrupar == null ? List.of() : agrupar; }
    public List<Orden> ordenSeguro() { return orden == null ? List.of() : orden; }
}
