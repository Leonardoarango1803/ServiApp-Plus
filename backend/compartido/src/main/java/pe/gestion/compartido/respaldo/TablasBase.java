package pe.gestion.compartido.respaldo;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

import org.postgresql.PGConnection;
import org.postgresql.copy.CopyManager;

import pe.gestion.compartido.exportacion.Neutralizar;

/**
 * Lectura y carga de las tablas de una base de empresa con {@code COPY} en CSV, sin {@code pg_dump}. La estructura no
 * se copia: la recrean las migraciones; aquí solo viajan las filas y los valores de las secuencias.
 */
public final class TablasBase {

    /** Tabla de Flyway: su contenido lo reescriben las migraciones, no se respalda. */
    public static final String HISTORIAL_MIGRACIONES = "flyway_schema_history";

    private static final Pattern IDENTIFICADOR = Pattern.compile("^[a-z_][a-z0-9_]{0,62}$");

    public record Tabla(String nombre, List<String> columnas) {}

    public record Secuencia(String nombre, long valor, boolean llamada) {}

    private TablasBase() {}

    static String id(String nombre) {
        if (nombre == null || !IDENTIFICADOR.matcher(nombre).matches()) {
            throw new IllegalArgumentException("Identificador no válido: " + nombre);
        }
        return "\"" + nombre + "\"";
    }

    private static String columnas(List<String> columnas) {
        return String.join(", ", columnas.stream().map(TablasBase::id).toList());
    }

    /**
     * Deja la conexión en una sola transacción de lectura {@code REPEATABLE READ}: todo lo que se lea después es una
     * foto del mismo instante. Las fechas salen en ISO y la zona horaria es UTC.
     */
    public static void abrirFoto(Connection c) throws SQLException {
        c.setAutoCommit(false);
        c.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
        c.setReadOnly(true);
        try (Statement st = c.createStatement()) {
            st.execute("SET LOCAL DateStyle = 'ISO, YMD'");
            st.execute("SET LOCAL TimeZone = 'UTC'");
            st.execute("SET LOCAL extra_float_digits = 3");
        }
    }

    /** Tablas del esquema public con sus columnas copiables (sin columnas generadas), ordenadas por nombre. */
    public static List<Tabla> tablas(Connection c) throws SQLException {
        Map<String, List<String>> tablas = new LinkedHashMap<>();
        String sql = """
                SELECT cl.relname, a.attname
                  FROM pg_class cl
                  JOIN pg_namespace n ON n.oid = cl.relnamespace
                  JOIN pg_attribute a ON a.attrelid = cl.oid
                 WHERE n.nspname = 'public' AND cl.relkind = 'r' AND cl.relname <> ?
                   AND a.attnum > 0 AND NOT a.attisdropped AND a.attgenerated = ''
                 ORDER BY cl.relname, a.attnum""";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, HISTORIAL_MIGRACIONES);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    tablas.computeIfAbsent(rs.getString(1), k -> new ArrayList<>()).add(rs.getString(2));
                }
            }
        }
        List<Tabla> lista = new ArrayList<>();
        tablas.forEach((nombre, cols) -> lista.add(new Tabla(nombre, List.copyOf(cols))));
        return lista;
    }

    /** Valores de las secuencias del esquema public. */
    public static List<Secuencia> secuencias(Connection c) throws SQLException {
        List<String> nombres = new ArrayList<>();
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT cl.relname FROM pg_class cl JOIN pg_namespace n "
                     + "ON n.oid = cl.relnamespace WHERE n.nspname = 'public' AND cl.relkind = 'S' ORDER BY 1")) {
            while (rs.next()) nombres.add(rs.getString(1));
        }
        List<Secuencia> lista = new ArrayList<>();
        for (String s : nombres) {
            try (Statement st = c.createStatement();
                 ResultSet rs = st.executeQuery("SELECT last_value, is_called FROM " + id(s))) {
                rs.next();
                lista.add(new Secuencia(s, rs.getLong(1), rs.getBoolean(2)));
            }
        }
        return lista;
    }

    private static CopyManager copia(Connection c) throws SQLException {
        return c.unwrap(PGConnection.class).getCopyAPI();
    }

    /** Escribe la tabla en CSV con encabezado; devuelve las filas escritas. No cierra el flujo. */
    public static long exportar(Connection c, String tabla, List<String> columnas, OutputStream destino)
            throws SQLException {
        String sql = "COPY (SELECT " + columnas(columnas) + " FROM " + id(tabla) + ") TO STDOUT WITH (FORMAT csv, HEADER)";
        try {
            return copia(c).copyOut(sql, destino);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Como {@link #exportar}, pero para abrir con una hoja de cálculo: los textos que empiezan como una fórmula salen
     * con un apóstrofo delante ({@link Neutralizar}). Solo para la exportación de datos; un respaldo usa
     * {@link #exportar} y guarda el valor exacto.
     */
    public static long exportarParaHoja(Connection c, String tabla, List<String> columnas, OutputStream destino)
            throws SQLException {
        Set<String> textos = new HashSet<>();
        try (PreparedStatement ps = c.prepareStatement("SELECT column_name FROM information_schema.columns "
                + "WHERE table_schema = 'public' AND table_name = ? "
                + "AND data_type IN ('text', 'character varying', 'character')")) {
            ps.setString(1, tabla);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) textos.add(rs.getString(1));
            }
        }
        List<String> expresiones = columnas.stream().map(col -> textos.contains(col)
                ? "CASE WHEN " + id(col) + " ~ '" + Neutralizar.REGEX_SQL + "' THEN '''' || " + id(col) + " ELSE "
                        + id(col) + " END AS " + id(col)
                : id(col)).toList();
        String sql = "COPY (SELECT " + String.join(", ", expresiones) + " FROM " + id(tabla)
                + ") TO STDOUT WITH (FORMAT csv, HEADER)";
        try {
            return copia(c).copyOut(sql, destino);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Carga un CSV con encabezado en la tabla; devuelve las filas cargadas. Lee el flujo hasta su fin. */
    public static long importar(Connection c, String tabla, List<String> columnas, InputStream origen)
            throws SQLException {
        String sql = "COPY " + id(tabla) + " (" + columnas(columnas) + ") FROM STDIN WITH (FORMAT csv, HEADER)";
        try {
            return copia(c).copyIn(sql, origen);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static long contar(Connection c, String tabla) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery("SELECT count(*) FROM " + id(tabla))) {
            rs.next();
            return rs.getLong(1);
        }
    }

    /**
     * Vacía las tablas (las semillas que dejaron las migraciones) antes de cargar un respaldo. La variable de sesión
     * {@code app.restaurando_empresa} permite vaciar la auditoría, que fuera de la restauración rechaza el TRUNCATE.
     */
    public static void vaciar(Connection c, Collection<String> tablas) throws SQLException {
        if (tablas.isEmpty()) return;
        try (Statement st = c.createStatement()) {
            st.execute("SET app.restaurando_empresa = 'on'");
            try {
                st.execute("TRUNCATE " + String.join(", ", tablas.stream().map(TablasBase::id).toList())
                        + " RESTART IDENTITY CASCADE");
            } finally {
                try {
                    st.execute("RESET app.restaurando_empresa");
                } catch (SQLException e) {
                    // Transacción abortada: al deshacerse, también se deshace el SET.
                }
            }
        }
    }

    public static void fijarSecuencia(Connection c, Secuencia s) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT setval(?::regclass, ?, ?)")) {
            ps.setString(1, id(s.nombre()));
            ps.setLong(2, s.valor());
            ps.setBoolean(3, s.llamada());
            ps.execute();
        }
    }

    /**
     * Orden de carga: cada tabla después de las que referencia por clave foránea. Las referencias a sí misma no
     * cuentan, porque PostgreSQL las valida al terminar cada {@code COPY}. Un ciclo entre tablas distintas no tiene
     * orden posible y se informa como error.
     */
    public static List<String> ordenCarga(Connection c, Collection<String> tablas) throws SQLException {
        Set<String> incluidas = new TreeSet<>(tablas);
        Map<String, Set<String>> depende = new HashMap<>();
        incluidas.forEach(t -> depende.put(t, new HashSet<>()));
        String sql = """
                SELECT hija.relname, madre.relname
                  FROM pg_constraint co
                  JOIN pg_class hija ON hija.oid = co.conrelid
                  JOIN pg_class madre ON madre.oid = co.confrelid
                  JOIN pg_namespace n ON n.oid = hija.relnamespace
                 WHERE co.contype = 'f' AND n.nspname = 'public'""";
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                String hija = rs.getString(1);
                String madre = rs.getString(2);
                if (!hija.equals(madre) && incluidas.contains(hija) && incluidas.contains(madre)) {
                    depende.get(hija).add(madre);
                }
            }
        }
        List<String> orden = new ArrayList<>();
        Set<String> hechas = new HashSet<>();
        Deque<String> listas = new ArrayDeque<>();
        boolean avanzo = true;
        while (orden.size() < incluidas.size() && avanzo) {
            avanzo = false;
            for (String t : incluidas) {
                if (!hechas.contains(t) && hechas.containsAll(depende.get(t))) {
                    listas.add(t);
                }
            }
            while (!listas.isEmpty()) {
                String t = listas.poll();
                if (hechas.add(t)) {
                    orden.add(t);
                    avanzo = true;
                }
            }
        }
        if (orden.size() < incluidas.size()) {
            List<String> ciclo = incluidas.stream().filter(t -> !hechas.contains(t)).toList();
            throw new IllegalStateException("Claves foráneas en ciclo entre las tablas " + ciclo);
        }
        return orden;
    }
}
