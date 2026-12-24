package pe.gestion.reportes.consulta;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import pe.gestion.compartido.api.FuenteReporte;
import pe.gestion.compartido.api.FuenteReporte.Campo;
import pe.gestion.reportes.consulta.Definicion.Columna;
import pe.gestion.reportes.consulta.Definicion.Filtro;
import pe.gestion.reportes.consulta.Definicion.Orden;

/**
 * Arma las consultas de un reporte ya validado. Es puro: devuelve SQL con parámetros posicionales ({@code ?}) y sus
 * valores. Los identificadores salen solo de las columnas declaradas por la fuente y de alias generados
 * ({@code c0}, {@code c1}, …, {@code n1}, {@code n2}); los valores del usuario van siempre como parámetros.
 */
public final class ConstructorConsulta {

    /** Parámetro de arreglo para {@code = ANY(?)}. */
    public record Lista(String tipoSql, List<Object> valores) {}

    public record Consulta(String sql, List<Object> parametros) {}

    /**
     * Consultas de un reporte. Sin agrupar: {@code datos} paginados, {@code conteo} de filas y {@code totales} (nulo si
     * ninguna columna pide total). Agrupado: {@code datos} con ROLLUP y {@code conteo} de grupos de detalle.
     */
    public record Plan(Consulta datos, Consulta conteo, Consulta totales, int niveles) {

        public boolean agrupado() {
            return niveles > 0;
        }
    }

    private ConstructorConsulta() {}

    /** Los filtros guardados, salvo los de un campo que trae un filtro adicional, más los adicionales. */
    public static List<Filtro> combinar(List<Filtro> guardados, List<Filtro> adicionales) {
        if (adicionales == null || adicionales.isEmpty()) return guardados;
        Set<String> campos = adicionales.stream().map(Filtro::campo).collect(Collectors.toSet());
        List<Filtro> resultado = new ArrayList<>();
        guardados.stream().filter(f -> !campos.contains(f.campo())).forEach(resultado::add);
        resultado.addAll(adicionales);
        return resultado;
    }

    /**
     * Arma las consultas del reporte. {@code sedes} limita las filas a esas sedes más las de toda la empresa (columna de
     * sede nula); {@code null} es sin límite (acceso a todas las sedes). La condición va primero en el {@code WHERE},
     * que comparten las consultas de datos, conteo, totales y subtotales.
     */
    public static Plan armar(FuenteReporte fuente, Definicion d, List<Filtro> filtros, LocalDate hoy, int pagina,
                             int tamano, Set<UUID> sedes) {
        List<Object> params = new ArrayList<>();
        String where = where(fuente, filtros, hoy, params, sedes);
        String desde = " FROM " + fuente.vista() + where;
        return d.agruparSeguro().isEmpty()
                ? sinAgrupar(fuente, d, desde, params, pagina, tamano)
                : agrupado(fuente, d, desde, params);
    }

    // ---------- Sin agrupar ----------

    private static Plan sinAgrupar(FuenteReporte fuente, Definicion d, String desde, List<Object> params, int pagina,
                                   int tamano) {
        List<Columna> columnas = d.columnasSeguras();
        Map<String, String> expresiones = new HashMap<>();
        columnas.stream().filter(c -> c.formula() == null)
                .forEach(c -> expresiones.put(c.codigo(), fuente.campo(c.codigo()).columna()));
        List<String> select = new ArrayList<>();
        List<String> totales = new ArrayList<>();
        Map<String, String> alias = alias(columnas);
        for (Columna c : columnas) {
            String expr = expresion(c, expresiones);
            select.add(expr + " AS " + alias.get(c.codigo()));
            if (c.total() != null) {
                totales.add(agregado(c.total(), expr, Tipos.resultado(fuente, c)) + " AS " + alias.get(c.codigo()));
            }
        }
        List<String> orden = new ArrayList<>();
        for (Orden o : ordenEfectivo(d)) orden.add(alias.get(o.columna()) + " " + direccion(o) + " NULLS LAST");
        columnas.forEach(c -> orden.add(alias.get(c.codigo()) + " ASC NULLS LAST"));

        List<Object> datosParams = new ArrayList<>(params);
        datosParams.add(tamano);
        datosParams.add((long) pagina * tamano);
        Consulta datos = new Consulta("SELECT " + String.join(", ", select) + desde + " ORDER BY "
                + String.join(", ", orden) + " LIMIT ? OFFSET ?", datosParams);
        Consulta conteo = new Consulta("SELECT count(*)" + desde, new ArrayList<>(params));
        Consulta total = totales.isEmpty() ? null
                : new Consulta("SELECT " + String.join(", ", totales) + desde, new ArrayList<>(params));
        return new Plan(datos, conteo, total, 0);
    }

    // ---------- Agrupado ----------

    private static Plan agrupado(FuenteReporte fuente, Definicion d, String desde, List<Object> params) {
        List<Columna> columnas = d.columnasSeguras();
        List<String> agrupar = d.agruparSeguro();
        Map<String, Columna> porCodigo = new LinkedHashMap<>();
        columnas.forEach(c -> porCodigo.put(c.codigo(), c));
        Map<String, String> alias = alias(columnas);

        Map<String, String> expresiones = new HashMap<>();
        for (Columna c : columnas) {
            if (c.formula() != null) continue;
            String col = fuente.campo(c.codigo()).columna();
            expresiones.put(c.codigo(), agrupar.contains(c.codigo())
                    ? grupo(col, c.periodo())
                    : agregado(c.agregado(), col, fuente.campo(c.codigo()).tipo()));
        }
        List<String> grupos = agrupar.stream().map(expresiones::get).toList();
        List<String> select = new ArrayList<>();
        for (Columna c : columnas) select.add(expresion(c, expresiones) + " AS " + alias.get(c.codigo()));
        for (int i = 0; i < grupos.size(); i++) select.add("GROUPING(" + grupos.get(i) + ") AS n" + (i + 1));

        String g1 = alias.get(agrupar.get(0));
        String g2 = agrupar.size() > 1 ? alias.get(agrupar.get(1)) : null;
        List<Orden> ordenUsuario = ordenEfectivo(d);
        List<String> orden = new ArrayList<>();
        orden.add("n1");
        for (Orden o : ordenUsuario) {
            String a = alias.get(o.columna());
            if (o.columna().equals(agrupar.get(0))) {
                orden.add(a + " " + direccion(o) + " NULLS LAST");
            } else if (g2 == null) {
                orden.add(a + " " + direccion(o) + " NULLS LAST");
            } else if (!o.columna().equals(agrupar.get(1))) {
                // Los grupos del primer nivel se ordenan por el valor de su subtotal.
                orden.add("(array_agg(" + a + ") FILTER (WHERE n2 = 1) OVER (PARTITION BY n1, " + g1 + "))[1] "
                        + direccion(o) + " NULLS LAST");
            }
        }
        orden.add(g1 + " ASC NULLS LAST");
        if (g2 != null) {
            orden.add("n2");
            for (Orden o : ordenUsuario) {
                if (o.columna().equals(agrupar.get(0))) continue;
                orden.add(alias.get(o.columna()) + " " + direccion(o) + " NULLS LAST");
            }
            orden.add(g2 + " ASC NULLS LAST");
        }
        String sql = "SELECT * FROM (SELECT " + String.join(", ", select) + desde + " GROUP BY ROLLUP ("
                + String.join(", ", grupos) + ")) q ORDER BY " + String.join(", ", orden);
        Consulta conteo = new Consulta("SELECT count(*) FROM (SELECT 1" + desde + " GROUP BY "
                + String.join(", ", grupos) + ") g", new ArrayList<>(params));
        return new Plan(new Consulta(sql, new ArrayList<>(params)), conteo, null, grupos.size());
    }

    private static String grupo(String columna, String periodo) {
        if (periodo == null || periodo.equals("DIA")) return columna;
        String unidad = switch (periodo) {
            case "SEMANA" -> "week";
            case "MES" -> "month";
            default -> "year";
        };
        return "date_trunc('" + unidad + "', " + columna + ")::date";
    }

    // ---------- Comunes ----------

    private static Map<String, String> alias(List<Columna> columnas) {
        Map<String, String> alias = new HashMap<>();
        for (int i = 0; i < columnas.size(); i++) alias.put(columnas.get(i).codigo(), "c" + i);
        return alias;
    }

    private static String expresion(Columna c, Map<String, String> expresiones) {
        if (c.formula() == null) return expresiones.get(c.codigo());
        return "round(" + Formula.sql(Formula.analizar(c.formula()), expresiones::get) + ", 2)";
    }

    static String agregado(String agregado, String expr, String tipo) {
        boolean booleano = FuenteReporte.BOOLEANO.equals(tipo);
        return switch (agregado) {
            case ValidadorDefinicion.SUMA -> "sum(" + expr + ")";
            case ValidadorDefinicion.PROMEDIO -> "round(avg(" + expr + "), "
                    + (FuenteReporte.DINERO.equals(tipo) ? 2 : 4) + ")";
            case ValidadorDefinicion.CONTEO -> "count(" + expr + ")";
            case ValidadorDefinicion.MINIMO -> (booleano ? "bool_and(" : "min(") + expr + ")";
            default -> (booleano ? "bool_or(" : "max(") + expr + ")";
        };
    }

    private static List<Orden> ordenEfectivo(Definicion d) {
        if (!d.ordenSeguro().isEmpty()) return d.ordenSeguro();
        return List.of(new Orden(d.columnasSeguras().get(0).codigo(), "ASC"));
    }

    private static String direccion(Orden o) {
        return "DESC".equals(o.direccion()) ? "DESC" : "ASC";
    }

    private static String where(FuenteReporte fuente, List<Filtro> filtros, LocalDate hoy, List<Object> params,
                                Set<UUID> sedes) {
        List<String> condiciones = new ArrayList<>();
        String columna = fuente.columnaSede();
        if (sedes != null && columna != null) {
            condiciones.add("(" + columna + " IS NULL OR " + columna + " = ANY(?))");
            params.add(new Lista("uuid", new ArrayList<Object>(sedes)));
        }
        if (filtros != null) {
            for (Filtro f : filtros) condiciones.add(condicion(fuente.campo(f.campo()), f, hoy, params));
        }
        if (condiciones.isEmpty()) return "";
        return " WHERE " + String.join(" AND ", condiciones);
    }

    private static String condicion(Campo campo, Filtro f, LocalDate hoy, List<Object> params) {
        String col = campo.columna();
        String tipo = campo.tipo();
        boolean texto = FuenteReporte.TEXTO.equals(tipo);
        switch (f.operador()) {
            case ValidadorDefinicion.VACIO:
                return texto ? "(" + col + " IS NULL OR " + col + " = '')" : col + " IS NULL";
            case ValidadorDefinicion.NO_VACIO:
                return texto ? "(" + col + " IS NOT NULL AND " + col + " <> '')" : col + " IS NOT NULL";
            case ValidadorDefinicion.EN_LISTA: {
                List<Object> valores = new ArrayList<>();
                f.valores().forEach(v -> valores.add(Valores.convertir(tipo, v)));
                params.add(new Lista(Valores.tipoSql(tipo), valores));
                return col + " = ANY(?)";
            }
            case ValidadorDefinicion.ENTRE:
                params.add(Valores.convertir(tipo, f.valores().get(0)));
                params.add(Valores.convertir(tipo, f.valores().get(1)));
                return col + " BETWEEN ? AND ?";
            case ValidadorDefinicion.RELATIVO: {
                FechasRelativas.Rango r = FechasRelativas.resolver(f.relativo(), f.dias(), hoy);
                params.add(r.desde());
                params.add(r.hasta());
                return col + " BETWEEN ? AND ?";
            }
            case ValidadorDefinicion.CONTIENE:
                params.add("%" + escaparLike(f.valor().toString()) + "%");
                return col + " ILIKE ? ESCAPE '\\'";
            case ValidadorDefinicion.EMPIEZA:
                params.add(escaparLike(f.valor().toString()) + "%");
                return col + " ILIKE ? ESCAPE '\\'";
            default:
                params.add(Valores.convertir(tipo, f.valor()));
                String op = switch (f.operador()) {
                    case ValidadorDefinicion.IGUAL -> " = ?";
                    case ValidadorDefinicion.DISTINTO -> " IS DISTINCT FROM ?";
                    case ValidadorDefinicion.MAYOR -> " > ?";
                    case ValidadorDefinicion.MAYOR_IGUAL -> " >= ?";
                    case ValidadorDefinicion.MENOR -> " < ?";
                    default -> " <= ?";
                };
                return col + op;
        }
    }

    static String escaparLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    // ---------- Etiquetas de período ----------

    private static final DateTimeFormatter MES = DateTimeFormatter.ofPattern("yyyy-MM");

    /** Etiqueta del período de una fecha agrupada: AAAA-MM-DD, AAAA-Wnn (semana ISO), AAAA-MM o AAAA. */
    public static String etiquetaPeriodo(String periodo, LocalDate fecha) {
        if (fecha == null) return null;
        return switch (periodo) {
            case "SEMANA" -> String.format("%d-W%02d", fecha.get(IsoFields.WEEK_BASED_YEAR),
                    fecha.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR));
            case "MES" -> fecha.format(MES);
            case "ANIO" -> String.valueOf(fecha.getYear());
            default -> fecha.toString();
        };
    }
}
