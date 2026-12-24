package pe.gestion.reportes.consulta;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import pe.gestion.compartido.api.FuenteReporte;
import pe.gestion.compartido.api.FuenteReporte.Campo;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.reportes.consulta.Definicion.Columna;
import pe.gestion.reportes.consulta.Definicion.Filtro;
import pe.gestion.reportes.consulta.Definicion.Grafico;
import pe.gestion.reportes.consulta.Definicion.Orden;

/**
 * Valida un diseño contra su fuente. Devuelve el primer error como error de validación con la ruta del elemento que
 * falla, por ejemplo {@code columnas[2].codigo} o {@code filtros[0].operador}.
 */
public final class ValidadorDefinicion {

    public static final int MAX_COLUMNAS = 30;
    public static final int MAX_FILTROS = 20;
    public static final int MAX_AGRUPAR = 2;
    public static final int MAX_ORDEN = 3;
    public static final int MAX_FORMULA = 300;
    public static final int MAX_ETIQUETA = 60;
    public static final int MAX_SERIES = 3;
    public static final int MAX_VALORES_LISTA = 500;

    public static final String SUMA = "SUMA";
    public static final String PROMEDIO = "PROMEDIO";
    public static final String CONTEO = "CONTEO";
    public static final String MINIMO = "MINIMO";
    public static final String MAXIMO = "MAXIMO";
    public static final List<String> AGREGADOS = List.of(SUMA, PROMEDIO, CONTEO, MINIMO, MAXIMO);
    public static final List<String> PERIODOS = List.of("DIA", "SEMANA", "MES", "ANIO");
    public static final List<String> GRAFICOS = List.of("BARRAS", "LINEAS", "TORTA");

    public static final String IGUAL = "IGUAL";
    public static final String DISTINTO = "DISTINTO";
    public static final String EN_LISTA = "EN_LISTA";
    public static final String VACIO = "VACIO";
    public static final String NO_VACIO = "NO_VACIO";
    public static final String CONTIENE = "CONTIENE";
    public static final String EMPIEZA = "EMPIEZA";
    public static final String MAYOR = "MAYOR";
    public static final String MAYOR_IGUAL = "MAYOR_IGUAL";
    public static final String MENOR = "MENOR";
    public static final String MENOR_IGUAL = "MENOR_IGUAL";
    public static final String ENTRE = "ENTRE";
    public static final String RELATIVO = "RELATIVO";
    private static final Set<String> PARA_TODOS = Set.of(IGUAL, DISTINTO, EN_LISTA, VACIO, NO_VACIO);
    private static final Set<String> PARA_TEXTO = Set.of(CONTIENE, EMPIEZA);
    private static final Set<String> PARA_RANGOS = Set.of(MAYOR, MAYOR_IGUAL, MENOR, MENOR_IGUAL, ENTRE);
    private static final Set<String> UN_VALOR = Set.of(IGUAL, DISTINTO, CONTIENE, EMPIEZA, MAYOR, MAYOR_IGUAL, MENOR,
            MENOR_IGUAL);

    private static final Pattern CODIGO = Pattern.compile("[A-Za-z][A-Za-z0-9_]{0,39}");

    private ValidadorDefinicion() {}

    private static ErrorNegocio error(String ruta, String mensaje) {
        return ErrorNegocio.validacion(ruta, mensaje);
    }

    public static void validar(FuenteReporte fuente, Definicion d) {
        if (d == null) throw error("definicion", "Falta el diseño del reporte");
        List<Columna> columnas = d.columnasSeguras();
        if (columnas.isEmpty()) throw error("columnas", "El reporte necesita al menos una columna");
        if (columnas.size() > MAX_COLUMNAS) {
            throw error("columnas", "El reporte admite hasta " + MAX_COLUMNAS + " columnas");
        }
        List<String> agrupar = d.agruparSeguro();
        boolean agrupado = !agrupar.isEmpty();
        Map<String, Columna> porCodigo = new HashMap<>();
        for (int i = 0; i < columnas.size(); i++) {
            Columna c = columnas.get(i);
            String ruta = "columnas[" + i + "]";
            if (c == null) throw error(ruta, "Columna vacía");
            columna(fuente, c, ruta, agrupado);
            if (porCodigo.put(c.codigo(), c) != null) {
                throw error(ruta + ".codigo", "La columna " + c.codigo() + " está repetida");
            }
        }
        agrupacion(columnas, agrupar, porCodigo);
        for (int i = 0; i < columnas.size(); i++) {
            Columna c = columnas.get(i);
            if (c.formula() != null) formula(fuente, c, "columnas[" + i + "].formula", porCodigo);
        }
        filtros(fuente, d.filtrosSeguros(), "filtros");
        orden(d.ordenSeguro(), porCodigo);
        grafico(fuente, d.grafico(), agrupado, porCodigo);
    }

    private static void columna(FuenteReporte fuente, Columna c, String ruta, boolean agrupado) {
        if (c.codigo() == null || c.codigo().isBlank()) throw error(ruta + ".codigo", "Falta el código de la columna");
        if (c.etiqueta() != null && c.etiqueta().length() > MAX_ETIQUETA) {
            throw error(ruta + ".etiqueta", "La etiqueta admite hasta " + MAX_ETIQUETA + " caracteres");
        }
        Campo campo = fuente.campo(c.codigo());
        if (c.formula() != null) {
            if (!CODIGO.matcher(c.codigo()).matches()) {
                throw error(ruta + ".codigo", "El código " + c.codigo() + " debe empezar con una letra y tener solo "
                        + "letras, números y _ (hasta 40)");
            }
            if (campo != null) {
                throw error(ruta + ".codigo", "El código " + c.codigo() + " ya es un campo de la fuente; use otro");
            }
            if (c.agregado() != null) throw error(ruta + ".agregado", "Una columna calculada no lleva agregado");
            if (c.periodo() != null) throw error(ruta + ".periodo", "Una columna calculada no lleva período");
        } else if (campo == null) {
            throw error(ruta + ".codigo", "La columna " + c.codigo() + " no existe en la fuente " + fuente.codigo());
        }
        String tipo = campo == null ? FuenteReporte.DECIMAL : campo.tipo();
        if (c.agregado() != null) {
            if (!agrupado) throw error(ruta + ".agregado", "El agregado solo se usa al agrupar; sin agrupar use total");
            agregado(c.agregado(), tipo, ruta + ".agregado");
        }
        if (c.total() != null) {
            if (agrupado) throw error(ruta + ".total", "El total por columna solo se usa sin agrupar");
            agregado(c.total(), tipo, ruta + ".total");
        }
        if (c.periodo() != null) {
            if (!PERIODOS.contains(c.periodo())) {
                throw error(ruta + ".periodo", "Período no válido: " + c.periodo() + ". Use " + PERIODOS);
            }
            if (!FuenteReporte.FECHA.equals(tipo)) {
                throw error(ruta + ".periodo", "Solo una columna de fecha se agrupa por período");
            }
        }
    }

    private static void agregado(String agregado, String tipo, String ruta) {
        if (!AGREGADOS.contains(agregado)) throw error(ruta, "Agregado no válido: " + agregado + ". Use " + AGREGADOS);
        if ((SUMA.equals(agregado) || PROMEDIO.equals(agregado)) && !Tipos.numerico(tipo)) {
            throw error(ruta, agregado + " solo se usa con columnas numéricas");
        }
    }

    private static void agrupacion(List<Columna> columnas, List<String> agrupar, Map<String, Columna> porCodigo) {
        if (agrupar.size() > MAX_AGRUPAR) {
            throw error("agrupar", "Se agrupa por hasta " + MAX_AGRUPAR + " columnas");
        }
        Set<String> vistos = new HashSet<>();
        for (int i = 0; i < agrupar.size(); i++) {
            String codigo = agrupar.get(i);
            String ruta = "agrupar[" + i + "]";
            Columna c = codigo == null ? null : porCodigo.get(codigo);
            if (c == null) throw error(ruta, "Se agrupa por " + codigo + ", que no es una columna del reporte");
            if (c.formula() != null) throw error(ruta, "No se agrupa por una columna calculada");
            if (!vistos.add(codigo)) throw error(ruta, "La columna " + codigo + " está repetida en la agrupación");
        }
        for (int i = 0; i < columnas.size(); i++) {
            Columna c = columnas.get(i);
            String ruta = "columnas[" + i + "]";
            boolean grupo = vistos.contains(c.codigo());
            if (grupo && c.agregado() != null) {
                throw error(ruta + ".agregado", "La columna " + c.codigo() + " agrupa; no lleva agregado");
            }
            if (!grupo && c.periodo() != null) {
                throw error(ruta + ".periodo", "El período solo se usa en una columna por la que se agrupa");
            }
            if (!agrupar.isEmpty() && !grupo && c.formula() == null && c.agregado() == null) {
                throw error(ruta + ".agregado", "La columna " + c.codigo() + " necesita un agregado ("
                        + String.join(", ", AGREGADOS) + ") o agrupar por ella");
            }
        }
    }

    private static void formula(FuenteReporte fuente, Columna c, String ruta, Map<String, Columna> porCodigo) {
        if (c.formula().length() > MAX_FORMULA) {
            throw error(ruta, "La fórmula admite hasta " + MAX_FORMULA + " caracteres");
        }
        Formula.Nodo nodo;
        try {
            nodo = Formula.analizar(c.formula());
        } catch (Formula.ErrorFormula e) {
            throw error(ruta, e.getMessage());
        }
        for (Formula.Referencia r : Formula.referencias(nodo)) {
            Columna ref = porCodigo.get(r.codigo());
            if (ref == null) {
                throw error(ruta, r.codigo() + " no es una columna del reporte (posición " + r.posicion() + ")");
            }
            if (ref.formula() != null) {
                throw error(ruta, "La fórmula no puede usar otra columna calculada: " + r.codigo());
            }
            if (!Tipos.numerico(Tipos.resultado(fuente, ref))) {
                throw error(ruta, "La fórmula solo usa columnas numéricas; " + r.codigo() + " no lo es");
            }
        }
    }

    /** Valida filtros (los del diseño o los adicionales de una ejecución) bajo la ruta dada. */
    public static void filtros(FuenteReporte fuente, List<Filtro> filtros, String raiz) {
        if (filtros.size() > MAX_FILTROS) throw error(raiz, "Se admiten hasta " + MAX_FILTROS + " filtros");
        for (int i = 0; i < filtros.size(); i++) filtro(fuente, filtros.get(i), raiz + "[" + i + "]");
    }

    private static void filtro(FuenteReporte fuente, Filtro f, String ruta) {
        if (f == null) throw error(ruta, "Filtro vacío");
        Campo campo = f.campo() == null ? null : fuente.campo(f.campo());
        if (campo == null) {
            throw error(ruta + ".campo", "El campo " + f.campo() + " no existe en la fuente " + fuente.codigo());
        }
        String op = f.operador();
        String tipo = campo.tipo();
        boolean valido = op != null && (PARA_TODOS.contains(op)
                || (FuenteReporte.TEXTO.equals(tipo) && PARA_TEXTO.contains(op))
                || ((Tipos.numerico(tipo) || FuenteReporte.FECHA.equals(tipo)) && PARA_RANGOS.contains(op))
                || (FuenteReporte.FECHA.equals(tipo) && RELATIVO.equals(op)));
        if (!valido) {
            throw error(ruta + ".operador", "El operador " + op + " no corresponde al campo " + campo.codigo()
                    + " de tipo " + tipo);
        }
        if (UN_VALOR.contains(op)) {
            convertir(tipo, f.valor(), ruta + ".valor");
        } else if (EN_LISTA.equals(op)) {
            if (f.valores() == null || f.valores().isEmpty()) throw error(ruta + ".valores", "Faltan los valores");
            if (f.valores().size() > MAX_VALORES_LISTA) {
                throw error(ruta + ".valores", "Se admiten hasta " + MAX_VALORES_LISTA + " valores");
            }
            for (int j = 0; j < f.valores().size(); j++) {
                convertir(tipo, f.valores().get(j), ruta + ".valores[" + j + "]");
            }
        } else if (ENTRE.equals(op)) {
            if (f.valores() == null || f.valores().size() != 2) {
                throw error(ruta + ".valores", "ENTRE necesita dos valores: desde y hasta");
            }
            convertir(tipo, f.valores().get(0), ruta + ".valores[0]");
            convertir(tipo, f.valores().get(1), ruta + ".valores[1]");
        } else if (RELATIVO.equals(op)) {
            if (f.relativo() == null || !FechasRelativas.PERIODOS.contains(f.relativo())) {
                throw error(ruta + ".relativo", "Período relativo no válido: " + f.relativo() + ". Use "
                        + FechasRelativas.PERIODOS);
            }
            if (FechasRelativas.ULTIMOS_N_DIAS.equals(f.relativo())
                    && (f.dias() == null || f.dias() < 1 || f.dias() > FechasRelativas.MAX_DIAS)) {
                throw error(ruta + ".dias", "Indique de 1 a " + FechasRelativas.MAX_DIAS + " días");
            }
        }
    }

    private static Object convertir(String tipo, Object valor, String ruta) {
        try {
            return Valores.convertir(tipo, valor);
        } catch (IllegalArgumentException e) {
            throw error(ruta, "Valor no válido para un campo " + tipo + ": " + e.getMessage());
        }
    }

    private static void orden(List<Orden> orden, Map<String, Columna> porCodigo) {
        if (orden.size() > MAX_ORDEN) throw error("orden", "Se ordena por hasta " + MAX_ORDEN + " columnas");
        for (int i = 0; i < orden.size(); i++) {
            Orden o = orden.get(i);
            String ruta = "orden[" + i + "]";
            if (o == null || o.columna() == null || !porCodigo.containsKey(o.columna())) {
                throw error(ruta + ".columna", "Se ordena por " + (o == null ? null : o.columna())
                        + ", que no es una columna del reporte");
            }
            if (o.direccion() != null && !o.direccion().equals("ASC") && !o.direccion().equals("DESC")) {
                throw error(ruta + ".direccion", "Dirección no válida: " + o.direccion() + ". Use ASC o DESC");
            }
        }
    }

    private static void grafico(FuenteReporte fuente, Grafico g, boolean agrupado, Map<String, Columna> porCodigo) {
        if (g == null) return;
        if (!agrupado) throw error("grafico", "El gráfico necesita un reporte agrupado");
        if (g.tipo() == null || !GRAFICOS.contains(g.tipo())) {
            throw error("grafico.tipo", "Tipo de gráfico no válido: " + g.tipo() + ". Use " + GRAFICOS);
        }
        List<String> series = g.series() == null ? List.of() : g.series();
        int max = "TORTA".equals(g.tipo()) ? 1 : MAX_SERIES;
        if (series.isEmpty() || series.size() > max) {
            throw error("grafico.series", "El gráfico " + g.tipo() + " lleva de 1 a " + max + " series");
        }
        for (int i = 0; i < series.size(); i++) {
            Columna c = porCodigo.get(series.get(i));
            boolean agregada = c != null && (c.agregado() != null || c.formula() != null);
            if (!agregada || !Tipos.numerico(Tipos.resultado(fuente, c))) {
                throw error("grafico.series[" + i + "]", "La serie " + series.get(i)
                        + " debe ser una columna numérica agregada o calculada del reporte");
            }
        }
    }
}
