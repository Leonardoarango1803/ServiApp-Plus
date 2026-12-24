package pe.gestion.plataforma.empresas;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.zaxxer.hikari.HikariDataSource;

import pe.gestion.compartido.persistencia.ConfiguracionPersistencia;
import pe.gestion.compartido.persistencia.FuentesDatosEmpresa;
import pe.gestion.plataforma.control.Empresa;
import pe.gestion.plataforma.control.EmpresaEsquema;
import pe.gestion.plataforma.control.Repositorios.EmpresaEsquemaRepositorio;
import pe.gestion.plataforma.control.Repositorios.EmpresaRepositorio;
import pe.gestion.plataforma.modulos.SincronizadorModulos;
import pe.gestion.plataforma.observabilidad.DisponibilidadAplicacion;

/**
 * Aplica las migraciones {@code db/empresa} a las bases de empresa. Cada empresa se migra
 * aislada: si una falla queda marcada (y fuera de servicio) sin afectar a las demás.
 */
@Component
public class MigradorEmpresas {

    public static final String UBICACION = "classpath:db/empresa";
    private static final Logger log = LoggerFactory.getLogger(MigradorEmpresas.class);

    public record Resultado(UUID empresaId, boolean exito, String detalle) {}

    private final FuentesDatosEmpresa fuentes;
    private final EmpresaRepositorio empresas;
    private final EmpresaEsquemaRepositorio esquemas;
    private final EstadoEmpresas estados;
    private final TransactionTemplate txControl;
    private final int concurrencia;
    private final boolean alArrancar;
    private final SincronizadorModulos sincronizador;
    private final DisponibilidadAplicacion disponibilidad;

    MigradorEmpresas(FuentesDatosEmpresa fuentes, EmpresaRepositorio empresas, EmpresaEsquemaRepositorio esquemas,
                     EstadoEmpresas estados,
                     @Qualifier(ConfiguracionPersistencia.TX_CONTROL) PlatformTransactionManager txControl,
                     @Value("${app.aprovisionamiento.concurrencia-migraciones:4}") int concurrencia,
                     @Value("${app.aprovisionamiento.migrar-al-arrancar:true}") boolean alArrancar,
                     SincronizadorModulos sincronizador, DisponibilidadAplicacion disponibilidad) {
        this.sincronizador = sincronizador;
        this.disponibilidad = disponibilidad;
        this.fuentes = fuentes;
        this.empresas = empresas;
        this.esquemas = esquemas;
        this.estados = estados;
        this.txControl = new TransactionTemplate(txControl);
        this.concurrencia = Math.max(1, concurrencia);
        this.alArrancar = alArrancar;
    }

    /** Migra la base de una empresa; registra el resultado y relanza el error si falla. */
    public String migrar(UUID empresaId, String nombreBd) {
        try (HikariDataSource ds = fuentes.crearPool(nombreBd, 2, "migracion-" + empresaId)) {
            Flyway flyway = Flyway.configure().dataSource(ds).locations(UBICACION).load();
            flyway.migrate();
            MigrationInfo actual = flyway.info().current();
            String version = actual == null ? null : actual.getVersion().getVersion();
            registrar(empresaId, version, null);
            resincronizar(empresaId);
            return version;
        } catch (RuntimeException e) {
            registrar(empresaId, null, mensaje(e));
            throw e;
        }
    }

    /**
     * Tras migrar una empresa ya aprovisionada, vuelve a proyectar sus módulos y los permisos del Administrador: así
     * recibe los permisos nuevos de un módulo que ya tenía contratado. Durante el aprovisionamiento no hace nada,
     * porque el aprovisionador sincroniza al terminar.
     */
    private void resincronizar(UUID empresaId) {
        boolean aprovisionada = empresas.findById(empresaId).map(e -> e.getEstado() != Empresa.Estado.PENDIENTE
                && e.getEstado() != Empresa.Estado.ERROR_APROVISIONAMIENTO).orElse(false);
        if (!aprovisionada) {
            return;
        }
        try {
            sincronizador.sincronizar(empresaId);
        } catch (RuntimeException e) {
            log.warn("No se pudieron resincronizar los módulos de la empresa {}: {}", empresaId, e.getMessage());
        }
    }

    private void registrar(UUID empresaId, String version, String error) {
        txControl.executeWithoutResult(s -> {
            EmpresaEsquema esquema = esquemas.findById(empresaId).orElseGet(() -> new EmpresaEsquema(empresaId));
            if (error == null) esquema.exito(version); else esquema.fallo(error);
            esquemas.save(esquema);
        });
        estados.invalidar(empresaId);
    }

    static String mensaje(Throwable e) {
        String m = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        return m.length() > 2000 ? m.substring(0, 2000) : m;
    }

    /** Migra todas las empresas operables con concurrencia limitada. */
    public List<Resultado> migrarTodas() {
        List<Empresa> lista = empresas.findByEstadoIn(List.of(Empresa.Estado.ACTIVA, Empresa.Estado.VENCIDA,
                Empresa.Estado.SUSPENDIDA, Empresa.Estado.DADA_DE_BAJA));
        List<Resultado> resultados = new ArrayList<>();
        try (ExecutorService ejecutor = Executors.newFixedThreadPool(concurrencia)) {
            List<Future<Resultado>> futuros = new ArrayList<>();
            for (Empresa e : lista) {
                futuros.add(ejecutor.submit(() -> {
                    try {
                        return new Resultado(e.getId(), true, migrar(e.getId(), e.getNombreBd()));
                    } catch (RuntimeException ex) {
                        log.error("Falló la migración de la empresa {}: {}", e.getId(), ex.getMessage());
                        return new Resultado(e.getId(), false, mensaje(ex));
                    }
                }));
            }
            for (Future<Resultado> f : futuros) {
                try {
                    resultados.add(f.get());
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    log.error("Error inesperado migrando empresas", ex);
                }
            }
        }
        return resultados;
    }

    /**
     * Migra las empresas al arrancar, en segundo plano. Mientras tanto la instancia no acepta tráfico (la sonda de
     * disponibilidad responde 503); al terminar, con o sin empresas fallidas, vuelve a aceptarlo.
     */
    @EventListener(ApplicationReadyEvent.class)
    void migrarAlArrancar() {
        if (alArrancar) {
            disponibilidad.retener();
            Thread.ofVirtual().name("migrador-empresas").start(() -> {
                try {
                    List<Resultado> r = migrarTodas();
                    log.info("Migración de empresas al arrancar: {} total, {} fallidas", r.size(),
                            r.stream().filter(x -> !x.exito()).count());
                } catch (RuntimeException e) {
                    log.error("Falló la migración de empresas al arrancar", e);
                } finally {
                    disponibilidad.liberar();
                }
            });
        }
    }
}
