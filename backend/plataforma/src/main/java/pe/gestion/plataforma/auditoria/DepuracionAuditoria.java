package pe.gestion.plataforma.auditoria;

import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

import org.hibernate.Session;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.plataforma.control.Empresa;
import pe.gestion.plataforma.control.ParametroGlobal;
import pe.gestion.plataforma.control.Repositorios.EmpresaRepositorio;
import pe.gestion.plataforma.control.Repositorios.ParametroGlobalRepositorio;
import pe.gestion.plataforma.empresas.EstadoEmpresas;

/**
 * Depuración de la auditoría por antigüedad: borra en cada empresa con la base disponible los registros con más meses
 * que el parámetro global protegido {@code AUDITORIA_RETENCION_MESES}. Borra en lotes de {@value #LOTE}, cada uno en su
 * transacción con {@code app.depurando_auditoria = 'on'}, la única forma en que la base permite borrar. Si una empresa
 * falla, queda en el log y se sigue con las demás.
 */
@Service
public class DepuracionAuditoria {

    private static final Logger log = LoggerFactory.getLogger(DepuracionAuditoria.class);

    public static final String PARAMETRO = "AUDITORIA_RETENCION_MESES";
    static final int LOTE = 5_000;
    private static final int MESES_POR_DEFECTO = 12;
    private static final int MESES_MINIMOS = 3;
    private static final int MESES_MAXIMOS = 60;
    /** Estados en los que la empresa conserva su base: la auditoría sigue sujeta a la retención. */
    private static final EnumSet<Empresa.Estado> CON_BASE = EnumSet.of(Empresa.Estado.ACTIVA,
            Empresa.Estado.VENCIDA, Empresa.Estado.SUSPENDIDA, Empresa.Estado.DADA_DE_BAJA);
    private static final String BORRAR_LOTE = "DELETE FROM auditoria WHERE id IN "
            + "(SELECT id FROM auditoria WHERE fecha < ? ORDER BY fecha LIMIT " + LOTE + ")";

    /** Resultado de una vuelta de depuración. */
    public record Resultado(int meses, int empresas, long borrados, List<UUID> fallidas) {}

    private final EmpresaRepositorio empresas;
    private final EstadoEmpresas estados;
    private final ParametroGlobalRepositorio globales;
    private final TransactionTemplate txNueva;

    @PersistenceContext
    private EntityManager em;

    DepuracionAuditoria(EmpresaRepositorio empresas, EstadoEmpresas estados, ParametroGlobalRepositorio globales,
                        PlatformTransactionManager transactionManager) {
        this.empresas = empresas;
        this.estados = estados;
        this.globales = globales;
        this.txNueva = new TransactionTemplate(transactionManager);
        this.txNueva.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Meses de retención vigentes: el parámetro global, dentro de su rango; 12 si no está definido. */
    public int mesesRetencion() {
        int meses = globales.findById(PARAMETRO).map(ParametroGlobal::getValor).map(v -> {
            try {
                return Integer.parseInt(v.trim());
            } catch (NumberFormatException e) {
                log.warn("El parámetro {} no es un entero ('{}'): se usan {} meses", PARAMETRO, v, MESES_POR_DEFECTO);
                return MESES_POR_DEFECTO;
            }
        }).orElse(MESES_POR_DEFECTO);
        return Math.max(MESES_MINIMOS, Math.min(MESES_MAXIMOS, meses));
    }

    /** Depura todas las empresas con base disponible. */
    public Resultado depurar() {
        int meses = mesesRetencion();
        OffsetDateTime limite = OffsetDateTime.now(Fechas.ZONA).minusMonths(meses);
        List<UUID> ids = empresas.findByEstadoIn(CON_BASE).stream().map(Empresa::getId)
                .filter(id -> estados.de(id).filter(v -> !v.noDisponible()).isPresent())
                .toList();
        long total = 0;
        List<UUID> fallidas = new java.util.ArrayList<>();
        for (UUID id : ids) {
            try {
                long borrados = depurar(id, limite);
                total += borrados;
                if (borrados > 0) {
                    log.info("Auditoría de la empresa {}: {} registros de más de {} meses borrados", id, borrados,
                            meses);
                }
            } catch (RuntimeException e) {
                fallidas.add(id);
                log.warn("No se pudo depurar la auditoría de la empresa {}: {}", id, e.getMessage());
            }
        }
        return new Resultado(meses, ids.size(), total, List.copyOf(fallidas));
    }

    /** Borra en lotes los registros de la empresa anteriores al límite. Devuelve cuántos borró. */
    long depurar(UUID empresaId, OffsetDateTime limite) {
        return ContextoEmpresa.ejecutarComo(empresaId, () -> {
            long total = 0;
            int borrados;
            do {
                borrados = txNueva.execute(tx -> borrarLote(limite));
                total += borrados;
            } while (borrados >= LOTE);
            return total;
        });
    }

    private int borrarLote(OffsetDateTime limite) {
        return em.unwrap(Session.class).doReturningWork(con -> {
            try (PreparedStatement marca = con.prepareStatement(
                    "SELECT set_config('app.depurando_auditoria', 'on', true)")) {
                marca.execute();
            }
            try (PreparedStatement borrar = con.prepareStatement(BORRAR_LOTE)) {
                borrar.setTimestamp(1, Timestamp.from(limite.toInstant()));
                return borrar.executeUpdate();
            }
        });
    }

    /** Corre la depuración cada día a las 03:30 de Lima (desactivable con {@code app.auditoria.programado}). */
    @Component
    @ConditionalOnProperty(name = "app.auditoria.programado", havingValue = "true", matchIfMissing = true)
    static class Programada {

        private final DepuracionAuditoria depuracion;

        Programada(DepuracionAuditoria depuracion) {
            this.depuracion = depuracion;
        }

        @Scheduled(cron = "0 30 3 * * *", zone = "America/Lima")
        void depurar() {
            try {
                Resultado r = depuracion.depurar();
                log.info("Depuración de la auditoría: {} empresas, {} registros borrados, {} con error", r.empresas(),
                        r.borrados(), r.fallidas().size());
            } catch (RuntimeException e) {
                log.error("Falló la depuración de la auditoría", e);
            }
        }
    }
}
