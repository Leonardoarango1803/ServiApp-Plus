package pe.gestion.pagos.servicio;

import java.time.OffsetDateTime;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import pe.gestion.compartido.api.EmpresasActivas;
import pe.gestion.compartido.contexto.ContextoEmpresa;

/**
 * Cada minuto, para cada empresa activa, consulta los cobros sin respuesta y expira los vencidos. No exige el módulo:
 * los cobros en curso de una empresa que lo dejó siguen llegando a su estado final.
 */
@Component
@ConditionalOnProperty(name = "app.pagos.programado", havingValue = "true", matchIfMissing = true)
class CobrosProgramados {

    private static final Logger LOG = LoggerFactory.getLogger(CobrosProgramados.class);

    private final ConsultaCobros consulta;
    private final ReembolsosServicio reembolsos;
    private final EmpresasActivas empresas;

    CobrosProgramados(ConsultaCobros consulta, ReembolsosServicio reembolsos, EmpresasActivas empresas) {
        this.reembolsos = reembolsos;
        this.consulta = consulta;
        this.empresas = empresas;
    }

    @Scheduled(cron = "0 * * * * *", zone = "America/Lima")
    void consultar() {
        for (UUID id : empresas.activas()) {
            try {
                ContextoEmpresa.ejecutarComo(id, () -> {
                    consulta.procesar(OffsetDateTime.now());
                    reembolsos.revisarPendientes(OffsetDateTime.now());
                });
            } catch (RuntimeException e) {
                LOG.warn("No se pudieron consultar los cobros en línea de la empresa {}: {}", id, e.getMessage());
            }
        }
    }
}
