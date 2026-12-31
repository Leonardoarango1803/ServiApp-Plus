package pe.gestion.compartido.persistencia;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Conexión al servidor PostgreSQL que aloja la base de control y las bases de empresa.
 *
 * @param urlPlantilla       URL JDBC con el marcador {bd}, p. ej. jdbc:postgresql://localhost:5432/{bd}
 * @param baseControl        nombre de la base de control
 * @param baseMantenimiento  base usada para crear otras bases (normalmente postgres)
 * @param maxPoolPorEmpresa  conexiones máximas por empresa
 * @param maxPoolsAbiertos   pools de empresa abiertos a la vez
 * @param inactividadPool    tiempo sin uso tras el cual se cierra el pool de una empresa
 * @param esperaBloqueo      tiempo máximo que una operación de empresa espera a otra; 0 lo quita
 */
@ConfigurationProperties("app.bd")
public record PropiedadesBd(
        @DefaultValue("jdbc:postgresql://localhost:5432/{bd}") String urlPlantilla,
        @DefaultValue("postgres") String usuario,
        @DefaultValue("") String clave,
        @DefaultValue("plataforma_control") String baseControl,
        @DefaultValue("postgres") String baseMantenimiento,
        @DefaultValue("10") int maxPoolControl,
        @DefaultValue("5") int maxPoolPorEmpresa,
        @DefaultValue("200") int maxPoolsAbiertos,
        @DefaultValue("10m") Duration inactividadPool,
        @DefaultValue("10s") Duration esperaBloqueo) {

    public String url(String nombreBd) {
        return urlPlantilla.replace("{bd}", nombreBd);
    }
}
