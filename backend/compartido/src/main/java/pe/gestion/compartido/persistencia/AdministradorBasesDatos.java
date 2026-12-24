package pe.gestion.compartido.persistencia;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Crea y consulta bases de datos en el servidor PostgreSQL. */
public class AdministradorBasesDatos {

    private static final Logger log = LoggerFactory.getLogger(AdministradorBasesDatos.class);
    private static final Pattern NOMBRE_VALIDO = Pattern.compile("^[a-z][a-z0-9_]{2,62}$");

    private final PropiedadesBd propiedades;

    public AdministradorBasesDatos(PropiedadesBd propiedades) {
        this.propiedades = propiedades;
    }

    private Connection conexionMantenimiento() throws SQLException {
        return DriverManager.getConnection(propiedades.url(propiedades.baseMantenimiento()),
                propiedades.usuario(), propiedades.clave());
    }

    public static void validarNombre(String nombre) {
        if (nombre == null || !NOMBRE_VALIDO.matcher(nombre).matches()) {
            throw new IllegalArgumentException("Nombre de base de datos inválido: " + nombre);
        }
    }

    public boolean existe(String nombre) {
        validarNombre(nombre);
        try (Connection c = conexionMantenimiento();
             PreparedStatement ps = c.prepareStatement("SELECT 1 FROM pg_database WHERE datname = ?")) {
            ps.setString(1, nombre);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("No se pudo consultar la base " + nombre, e);
        }
    }

    /** Crea la base si no existe. Es idempotente. */
    public boolean crearSiNoExiste(String nombre) {
        validarNombre(nombre);
        if (existe(nombre)) {
            return false;
        }
        try (Connection c = conexionMantenimiento(); Statement st = c.createStatement()) {
            st.execute("CREATE DATABASE " + nombre + " ENCODING 'UTF8' TEMPLATE template0");
            log.info("Base de datos {} creada", nombre);
            return true;
        } catch (SQLException e) {
            if ("42P04".equals(e.getSQLState())) { // creada en paralelo
                return false;
            }
            throw new IllegalStateException("No se pudo crear la base " + nombre, e);
        }
    }

    /** Elimina la base aunque tenga conexiones abiertas (las corta). No falla si no existe. */
    public void eliminar(String nombre) {
        validarNombre(nombre);
        if (nombre.equals(propiedades.baseControl()) || nombre.equals(propiedades.baseMantenimiento())
                || nombre.startsWith("template")) {
            throw new IllegalArgumentException("No se elimina la base " + nombre);
        }
        try (Connection c = conexionMantenimiento(); Statement st = c.createStatement()) {
            st.execute("DROP DATABASE IF EXISTS " + nombre + " WITH (FORCE)");
            log.info("Base de datos {} eliminada", nombre);
        } catch (SQLException e) {
            throw new IllegalStateException("No se pudo eliminar la base " + nombre, e);
        }
    }

    /** URL JDBC de una base del servidor, con el usuario y la clave de la aplicación. */
    public Connection conectar(String nombre) throws SQLException {
        validarNombre(nombre);
        return DriverManager.getConnection(propiedades.url(nombre), propiedades.usuario(), propiedades.clave());
    }
}
