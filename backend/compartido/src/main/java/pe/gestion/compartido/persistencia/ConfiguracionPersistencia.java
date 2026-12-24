package pe.gestion.compartido.persistencia;

import java.util.HashMap;
import java.util.Map;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.hibernate.cfg.AvailableSettings;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.context.annotation.Primary;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.metrics.MetricsTrackerFactory;

import jakarta.persistence.EntityManagerFactory;

/**
 * Dos unidades de persistencia:
 * <ul>
 *   <li><b>control</b>: base central de la plataforma (empresas, planes, identidades).</li>
 *   <li><b>empresa</b> (primaria): una base por empresa, elegida en cada sesión de Hibernate
 *       según {@link pe.gestion.compartido.contexto.ContextoEmpresa}.</li>
 * </ul>
 * Cada módulo coloca sus entidades de control en el subpaquete {@code control} y las de
 * empresa en el subpaquete {@code datos}.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PropiedadesBd.class)
@EnableTransactionManagement
public class ConfiguracionPersistencia {

    public static final String TX_CONTROL = "controlTx";
    public static final String EMF_CONTROL = "controlEntityManagerFactory";

    static final String[] PAQUETES_CONTROL = {
            "pe.gestion.auth.control",
            "pe.gestion.plataforma.control"
    };

    static final String[] PAQUETES_EMPRESA = {
            "pe.gestion.auth.datos",
            "pe.gestion.plataforma.datos",
            "pe.gestion.catalogo.datos",
            "pe.gestion.almacenes.datos",
            "pe.gestion.inventario.datos",
            "pe.gestion.ventas.datos",
            "pe.gestion.personal.datos",
            "pe.gestion.caja.datos",
            "pe.gestion.compras.datos", "pe.gestion.finanzas.datos",
            "pe.gestion.notificaciones.datos", "pe.gestion.precios.datos", "pe.gestion.simuladores.datos", "pe.gestion.reportes.datos", "pe.gestion.tiendaweb.datos",
            "pe.gestion.pagos.datos", "pe.gestion.mesaayuda.datos", "pe.gestion.facturacion.datos"
    };

    @Bean
    AdministradorBasesDatos administradorBasesDatos(PropiedadesBd propiedades) {
        return new AdministradorBasesDatos(propiedades);
    }

    @Bean
    FuentesDatosEmpresa fuentesDatosEmpresa(PropiedadesBd propiedades, ObjectProvider<ResolutorBaseDatos> resolutor,
                                            ObjectProvider<MetricsTrackerFactory> metricas) {
        return new FuentesDatosEmpresa(propiedades, resolutor, metricas);
    }

    /** Único DataSource registrado como bean: la base de control. */
    @Bean(destroyMethod = "close")
    @Primary
    HikariDataSource dataSource(PropiedadesBd propiedades, AdministradorBasesDatos administrador,
                                FuentesDatosEmpresa fuentes) {
        administrador.crearSiNoExiste(propiedades.baseControl());
        return fuentes.crearPool(propiedades.baseControl(), propiedades.maxPoolControl(), "control");
    }

    @Bean
    Flyway flywayControl(DataSource dataSource) {
        Flyway flyway = Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/control")
                .load();
        flyway.migrate();
        return flyway;
    }

    private static Map<String, Object> propiedadesHibernate() {
        Map<String, Object> p = new HashMap<>();
        p.put(AvailableSettings.DIALECT, "org.hibernate.dialect.PostgreSQLDialect");
        p.put(AvailableSettings.PHYSICAL_NAMING_STRATEGY,
                "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy");
        p.put(AvailableSettings.JDBC_TIME_ZONE, "UTC");
        p.put(AvailableSettings.HBM2DDL_AUTO, "none");
        return p;
    }

    @Bean(name = EMF_CONTROL)
    @DependsOn("flywayControl")
    LocalContainerEntityManagerFactoryBean controlEntityManagerFactory(DataSource dataSource) {
        LocalContainerEntityManagerFactoryBean emf = new LocalContainerEntityManagerFactoryBean();
        emf.setPersistenceUnitName("control");
        emf.setDataSource(dataSource);
        emf.setPackagesToScan(PAQUETES_CONTROL);
        emf.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        emf.setJpaDialect(new DialectoJpa());
        emf.setJpaPropertyMap(propiedadesHibernate());
        return emf;
    }

    @Bean(name = TX_CONTROL)
    PlatformTransactionManager controlTx(@Qualifier(EMF_CONTROL) EntityManagerFactory emf) {
        return new JpaTransactionManager(emf);
    }

    @Bean
    ResolutorEmpresaActual resolutorEmpresaActual() {
        return new ResolutorEmpresaActual();
    }

    @Bean
    ProveedorConexionesEmpresa proveedorConexionesEmpresa(DataSource dataSource, FuentesDatosEmpresa fuentes) {
        return new ProveedorConexionesEmpresa(dataSource, fuentes);
    }

    @Bean
    @Primary
    LocalContainerEntityManagerFactoryBean entityManagerFactory(ProveedorConexionesEmpresa proveedor,
                                                                ResolutorEmpresaActual resolutor) {
        LocalContainerEntityManagerFactoryBean emf = new LocalContainerEntityManagerFactoryBean();
        emf.setPersistenceUnitName("empresa");
        emf.setPackagesToScan(PAQUETES_EMPRESA);
        emf.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        emf.setJpaDialect(new DialectoJpa());
        Map<String, Object> p = propiedadesHibernate();
        p.put(AvailableSettings.MULTI_TENANT_CONNECTION_PROVIDER, proveedor);
        p.put(AvailableSettings.MULTI_TENANT_IDENTIFIER_RESOLVER, resolutor);
        p.put("hibernate.boot.allow_jdbc_metadata_access", false);
        emf.setJpaPropertyMap(p);
        return emf;
    }

    @Bean
    @Primary
    PlatformTransactionManager transactionManager(@Qualifier("entityManagerFactory") EntityManagerFactory emf) {
        return new JpaTransactionManager(emf);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableJpaRepositories(
            basePackages = {"pe.gestion.auth.control", "pe.gestion.plataforma.control"},
            entityManagerFactoryRef = EMF_CONTROL,
            transactionManagerRef = TX_CONTROL,
            considerNestedRepositories = true)
    static class RepositoriosControl {
    }

    @Configuration(proxyBeanMethods = false)
    @EnableJpaRepositories(
            basePackages = {"pe.gestion.auth.datos", "pe.gestion.plataforma.datos", "pe.gestion.catalogo.datos",
                    "pe.gestion.almacenes.datos", "pe.gestion.inventario.datos", "pe.gestion.ventas.datos",
                    "pe.gestion.personal.datos", "pe.gestion.caja.datos", "pe.gestion.compras.datos",
                    "pe.gestion.finanzas.datos", "pe.gestion.notificaciones.datos",
                    "pe.gestion.precios.datos", "pe.gestion.simuladores.datos", "pe.gestion.reportes.datos", "pe.gestion.tiendaweb.datos",
                    "pe.gestion.pagos.datos", "pe.gestion.mesaayuda.datos", "pe.gestion.facturacion.datos"},
            entityManagerFactoryRef = "entityManagerFactory",
            transactionManagerRef = "transactionManager",
            considerNestedRepositories = true)
    static class RepositoriosEmpresa {
    }
}
