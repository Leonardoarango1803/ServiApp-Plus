package pe.gestion.reportes.servicio;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.hibernate.Session;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import pe.gestion.compartido.api.FuenteReporte;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.api.FuenteReporte.Campo;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.reportes.consulta.ConstructorConsulta;
import pe.gestion.reportes.consulta.ConstructorConsulta.Consulta;
import pe.gestion.reportes.consulta.ConstructorConsulta.Lista;
import pe.gestion.reportes.consulta.ConstructorConsulta.Plan;
import pe.gestion.reportes.consulta.Definicion;
import pe.gestion.reportes.consulta.Definicion.Columna;
import pe.gestion.reportes.consulta.Definicion.Filtro;
import pe.gestion.reportes.consulta.Tipos;

/**
 * Ejecuta un reporte ya validado sobre la base de la empresa: en una transacción de solo lectura, con un tiempo
 * máximo por consulta y con el límite de grupos.
 */
@Component
public class EjecucionReportes {

    public static final String DETALLE = "DETALLE";
    public static final String SUBTOTAL = "SUBTOTAL";
    public static final String TOTAL = "TOTAL";
    static final int MAX_CATEGORIAS = 50;

    public record ColumnaResultado(String codigo, String etiqueta, String tipo) {}

    public record Fila(String nivel, List<Object> valores) {}

    public record Serie(String nombre, List<Object> valores) {}

    public record GraficoResultado(String tipo, List<Object> categorias, List<Serie> series, boolean truncado) {}

    /** {@code costosOcultos}: el diseño se ejecutó sin sus campos de costo (cambio permiso-costos-y-ganancia). */
    public record Resultado(List<ColumnaResultado> columnas, List<Fila> filas, List<Object> totales, Integer pagina,
                            Integer tamano, Long totalFilas, Integer totalPaginas, GraficoResultado grafico,
                            boolean costosOcultos) {

        public Resultado conCostosOcultos(boolean ocultos) {
            return new Resultado(columnas, filas, totales, pagina, tamano, totalFilas, totalPaginas, grafico, ocultos);
        }
    }

    private final EntityManager em;
    private final LimitesReportes limites;
    private final SedeConsulta sedes;

    private final EjecucionesReportes ejecuciones;

    EjecucionReportes(EntityManager em, LimitesReportes limites, SedeConsulta sedes, EjecucionesReportes ejecuciones) {
        this.em = em;
        this.limites = limites;
        this.sedes = sedes;
        this.ejecuciones = ejecuciones;
    }

    /** Una página del reporte (sin agrupar) o el reporte completo (agrupado). */
    @Transactional(readOnly = true)
    public Resultado ejecutar(FuenteReporte fuente, Definicion d, List<Filtro> filtros, int pagina, int tamano) {
        return correr(fuente, d, filtros, pagina, tamano, false);
    }

    /**
     * Todas las filas, para exportar; más filas que el límite de exportación es un error. No toma lugar de ejecución:
     * quien exporta lo toma con {@link EjecucionesReportes#tomarActual()} y lo mantiene hasta generar el archivo.
     */
    @Transactional(readOnly = true)
    public Resultado ejecutarTodo(FuenteReporte fuente, Definicion d, List<Filtro> filtros) {
        return consultarConLimites(fuente, d, filtros, 0, limites.maxFilasExportacion(), true);
    }

    private Resultado correr(FuenteReporte fuente, Definicion d, List<Filtro> filtros, int pagina, int tamano,
                             boolean todo) {
        // Antes de consultar: un lugar del usuario y uno de la empresa (cambio limitar-rangos-y-ejecuciones).
        try (EjecucionesReportes.Permiso permiso = ejecuciones.tomarActual()) {
            return consultarConLimites(fuente, d, filtros, pagina, tamano, todo);
        }
    }

    private Resultado consultarConLimites(FuenteReporte fuente, Definicion d, List<Filtro> filtros, int pagina,
                                          int tamano, boolean todo) {
        // Único paso de la ejecución, la vista previa y la descarga: todas quedan limitadas a las sedes del usuario.
        Plan plan = ConstructorConsulta.armar(fuente, d, filtros, Fechas.hoy(), pagina, tamano,
                sedes.accesibles().orElse(null));
        List<ColumnaResultado> columnas = d.columnasSeguras().stream()
                .map(c -> new ColumnaResultado(c.codigo(), etiqueta(fuente, c), Tipos.resultado(fuente, c))).toList();
        return em.unwrap(Session.class).doReturningWork(con -> {
            try {
                try (Statement st = con.createStatement()) {
                    st.execute("SET LOCAL statement_timeout = " + limites.tiempoMaximoMs());
                }
                return plan.agrupado()
                        ? agrupado(con, d, plan, columnas)
                        : sinAgrupar(con, d, plan, columnas, pagina, tamano, todo);
            } catch (SQLException e) {
                if ("57014".equals(e.getSQLState())) {
                    throw ErrorNegocio.regla("REPORTE_TIEMPO_AGOTADO", "El reporte tardó más de "
                            + limites.tiempoMaximoMs() / 1000 + " segundos y se canceló; agregue filtros o agrupe")
                            .con("segundos", limites.tiempoMaximoMs() / 1000);
                }
                throw e;
            }
        });
    }

    private Resultado sinAgrupar(Connection con, Definicion d, Plan plan, List<ColumnaResultado> columnas, int pagina,
                                 int tamano, boolean todo) throws SQLException {
        long total = ((Number) consultar(con, plan.conteo(), 1).get(0)[0]).longValue();
        if (todo && total > limites.maxFilasExportacion()) {
            throw ErrorNegocio.regla("REPORTE_DEMASIADO_GRANDE", "El reporte tiene " + total
                    + " filas y se exportan hasta " + limites.maxFilasExportacion() + "; agregue filtros o agrupe")
                    .con("filas", total).con("maximo", limites.maxFilasExportacion());
        }
        List<Fila> filas = new ArrayList<>();
        for (Object[] f : consultar(con, plan.datos(), columnas.size())) filas.add(new Fila(DETALLE, Arrays.asList(f)));
        List<Object> totales = null;
        if (plan.totales() != null) {
            Object[] t = consultar(con, plan.totales(), (int) d.columnasSeguras().stream()
                    .filter(c -> c.total() != null).count()).get(0);
            totales = new ArrayList<>();
            int k = 0;
            for (Columna c : d.columnasSeguras()) totales.add(c.total() == null ? null : t[k++]);
        }
        int paginas = (int) ((total + tamano - 1) / tamano);
        return new Resultado(columnas, filas, totales, todo ? null : pagina, todo ? null : tamano, total,
                todo ? null : paginas, null, false);
    }

    private Resultado agrupado(Connection con, Definicion d, Plan plan, List<ColumnaResultado> columnas)
            throws SQLException {
        long grupos = ((Number) consultar(con, plan.conteo(), 1).get(0)[0]).longValue();
        if (grupos > limites.maxGrupos()) {
            throw ErrorNegocio.regla("REPORTE_DEMASIADO_GRANDE", "El reporte tiene " + grupos
                    + " grupos y se admiten hasta " + limites.maxGrupos() + "; agrupe por un período mayor o filtre")
                    .con("grupos", grupos).con("maximo", limites.maxGrupos());
        }
        List<Columna> cols = d.columnasSeguras();
        int n = cols.size();
        List<Fila> filas = new ArrayList<>();
        List<Object> totales = null;
        for (Object[] f : consultar(con, plan.datos(), n + plan.niveles())) {
            List<Object> valores = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                Object v = f[i];
                if (cols.get(i).periodo() != null && v instanceof LocalDate fecha) {
                    v = ConstructorConsulta.etiquetaPeriodo(cols.get(i).periodo(), fecha);
                }
                valores.add(v);
            }
            String nivel = ((Number) f[n]).intValue() == 1 ? TOTAL
                    : plan.niveles() > 1 && ((Number) f[n + 1]).intValue() == 1 ? SUBTOTAL : DETALLE;
            filas.add(new Fila(nivel, valores));
            if (TOTAL.equals(nivel)) totales = valores;
        }
        return new Resultado(columnas, filas, totales, null, null, grupos, null,
                grafico(d, columnas, filas, plan.niveles()), false);
    }

    private static GraficoResultado grafico(Definicion d, List<ColumnaResultado> columnas, List<Fila> filas,
                                            int niveles) {
        if (d.grafico() == null) return null;
        int categoria = indice(columnas, d.agruparSeguro().get(0));
        String nivel = niveles == 1 ? DETALLE : SUBTOTAL;
        List<Fila> fuente = filas.stream().filter(f -> nivel.equals(f.nivel())).toList();
        List<Fila> usadas = fuente.subList(0, Math.min(MAX_CATEGORIAS, fuente.size()));
        List<Object> categorias = usadas.stream().map(f -> f.valores().get(categoria)).toList();
        List<Serie> series = new ArrayList<>();
        for (String s : d.grafico().series()) {
            int i = indice(columnas, s);
            series.add(new Serie(columnas.get(i).etiqueta(), usadas.stream().map(f -> f.valores().get(i)).toList()));
        }
        return new GraficoResultado(d.grafico().tipo(), categorias, series, fuente.size() > MAX_CATEGORIAS);
    }

    private static int indice(List<ColumnaResultado> columnas, String codigo) {
        for (int i = 0; i < columnas.size(); i++) if (columnas.get(i).codigo().equals(codigo)) return i;
        throw new IllegalStateException("Columna no encontrada: " + codigo);
    }

    static String etiqueta(FuenteReporte fuente, Columna c) {
        if (c.etiqueta() != null && !c.etiqueta().isBlank()) return c.etiqueta();
        Campo campo = c.formula() == null ? fuente.campo(c.codigo()) : null;
        return campo == null ? c.codigo() : campo.etiqueta();
    }

    // ---------- JDBC ----------

    private static List<Object[]> consultar(Connection con, Consulta q, int columnas) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(q.sql())) {
            List<Object> params = q.parametros();
            for (int i = 0; i < params.size(); i++) asignar(con, ps, i + 1, params.get(i));
            List<Object[]> filas = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Object[] fila = new Object[columnas];
                    for (int i = 0; i < columnas; i++) fila[i] = valor(rs.getObject(i + 1));
                    filas.add(fila);
                }
            }
            return filas;
        }
    }

    private static void asignar(Connection con, PreparedStatement ps, int i, Object v) throws SQLException {
        if (v instanceof Lista l) {
            Object[] valores = l.valores().stream()
                    .map(x -> x instanceof LocalDate f ? java.sql.Date.valueOf(f) : x).toArray();
            ps.setArray(i, con.createArrayOf(l.tipoSql(), valores));
        } else if (v instanceof LocalDate f) {
            ps.setObject(i, f);
        } else {
            ps.setObject(i, v);
        }
    }

    private static Object valor(Object v) {
        if (v instanceof java.sql.Date d) return d.toLocalDate();
        return v;
    }
}
