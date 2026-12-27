package pe.gestion.compartido.persistencia;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.RemovalCause;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import com.zaxxer.hikari.metrics.MetricsTrackerFactory;

/**
 * Pools de conexiones por empresa: se crean al primer uso, son pequeños y se cierran
 * tras un periodo de inactividad o al superar el máximo de pools abiertos. Si hay un {@link MetricsTrackerFactory} de
 * Hikari (lo aporta {@code plataforma} con Micrometer), cada pool publica sus métricas con su nombre
 * ({@code empresa-<id>}) y las retira al cerrarse; este módulo no depende de Micrometer.
 */
public class FuentesDatosEmpresa {

    private static final Logger log = LoggerFactory.getLogger(FuentesDatosEmpresa.class);

    /** Inicio del nombre de los pools de empresa. */
    static final String PREFIJO_POOL = "empresa-";

    private final PropiedadesBd propiedades;
    private final ObjectProvider<ResolutorBaseDatos> resolutor;
    private final Cache<UUID, HikariDataSource> pools;
    private final ObjectProvider<MetricsTrackerFactory> metricas;

    /** Estado del pool abierto de una empresa: conexiones activas, ociosas, totales y máximo. */
    public record EstadoPool(int activas, int ociosas, int total, int maximo) {}

    public FuentesDatosEmpresa(PropiedadesBd propiedades, ObjectProvider<ResolutorBaseDatos> resolutor) {
        this(propiedades, resolutor, null);
    }

    public FuentesDatosEmpresa(PropiedadesBd propiedades, ObjectProvider<ResolutorBaseDatos> resolutor,
                               ObjectProvider<MetricsTrackerFactory> metricas) {
        this.propiedades = propiedades;
        this.resolutor = resolutor;
        this.metricas = metricas;
        this.pools = Caffeine.newBuilder()
                .maximumSize(propiedades.maxPoolsAbiertos())
                .expireAfterAccess(propiedades.inactividadPool())
                .executor(Runnable::run)
                .removalListener((UUID id, HikariDataSource ds, RemovalCause causa) -> {
                    if (ds != null) {
                        log.debug("Cerrando pool de la empresa {} ({})", id, causa);
                        ds.close();
                    }
                })
                .build();
    }

    public DataSource de(UUID empresaId) {
        return pools.get(empresaId, id -> crearPool(resolutor.getObject().nombreBaseDatos(id),
                propiedades.maxPoolPorEmpresa(), PREFIJO_POOL + id, propiedades.esperaBloqueo()));
    }

    public void cerrar(UUID empresaId) {
        pools.invalidate(empresaId);
    }

    /** Estado del pool de la empresa si está abierto; no lo abre. */
    public Optional<EstadoPool> estadoPool(UUID empresaId) {
        HikariDataSource ds = pools.getIfPresent(empresaId);
        if (ds == null || ds.isClosed()) return Optional.empty();
        HikariPoolMXBean pool = ds.getHikariPoolMXBean();
        if (pool == null) return Optional.empty();
        return Optional.of(new EstadoPool(pool.getActiveConnections(), pool.getIdleConnections(),
                pool.getTotalConnections(), ds.getMaximumPoolSize()));
    }

    /**
     * Comprueba que la base de la empresa responde, con una conexión directa y tiempos de espera cortos: no usa ni
     * abre su pool, así que no espera el tiempo de conexión del pool ni lo deja abierto.
     */
    public boolean responde(UUID empresaId, int segundos) {
        String nombreBd = resolutor.getObject().nombreBaseDatos(empresaId);
        AdministradorBasesDatos.validarNombre(nombreBd);
        Properties p = new Properties();
        p.setProperty("user", propiedades.usuario());
        p.setProperty("password", propiedades.clave() == null ? "" : propiedades.clave());
        p.setProperty("connectTimeout", String.valueOf(segundos));
        p.setProperty("loginTimeout", String.valueOf(segundos));
        p.setProperty("socketTimeout", String.valueOf(segundos));
        try (Connection c = DriverManager.getConnection(propiedades.url(nombreBd), p)) {
            return c.isValid(segundos);
        } catch (SQLException e) {
            log.debug("La base de la empresa {} no responde: {}", empresaId, e.getMessage());
            return false;
        }
    }

    /** Pool sin límite de espera de bloqueos: control, migraciones y restauraciones. */
    public HikariDataSource crearPool(String nombreBd, int maximo, String nombrePool) {
        return crearPool(nombreBd, maximo, nombrePool, Duration.ZERO);
    }

    private HikariDataSource crearPool(String nombreBd, int maximo, String nombrePool, Duration esperaBloqueo) {
        AdministradorBasesDatos.validarNombre(nombreBd);
        HikariConfig cfg = new HikariConfig();
        cfg.setJdbcUrl(propiedades.url(nombreBd));
        cfg.setUsername(propiedades.usuario());
        cfg.setPassword(propiedades.clave());
        cfg.setMaximumPoolSize(maximo);
        cfg.setMinimumIdle(0);
        cfg.setIdleTimeout(60_000);
        cfg.setPoolName(nombrePool);
        cfg.setAutoCommit(true);
        if (esperaBloqueo.isPositive()) {
            cfg.setConnectionInitSql("SET lock_timeout = " + esperaBloqueo.toMillis());
        }
        MetricsTrackerFactory fabrica = metricas == null ? null : metricas.getIfAvailable();
        if (fabrica != null) cfg.setMetricsTrackerFactory(fabrica);
        return new HikariDataSource(cfg);
    }
}
