package pe.gestion.facturacion.servicio;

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
 * Cada minuto (hora de Lima), para cada empresa activa, corre el ciclo de facturación
 * ({@link ProcesamientoComprobantes#procesar}): envíos y reintentos, marca de fuera de plazo, tickets y resumen diario.
 * Una empresa que falla no detiene a las demás. No exige el módulo: lo ya emitido sigue hasta su estado final. Se
 * apaga con {@code app.facturacion.programado=false}.
 */
@Component
@ConditionalOnProperty(name = "app.facturacion.programado", havingValue = "true", matchIfMissing = true)
class ComprobantesProgramados {

    private static final Logger LOG = LoggerFactory.getLogger(ComprobantesProgramados.class);

    private final ProcesamientoComprobantes procesamiento;
    private final EmpresasActivas empresas;

    ComprobantesProgramados(ProcesamientoComprobantes procesamiento, EmpresasActivas empresas) {
        this.procesamiento = procesamiento;
        this.empresas = empresas;
    }

    @Scheduled(cron = "0 * * * * *", zone = "America/Lima")
    void ejecutar() {
        ejecutar(OffsetDateTime.now());
    }

    void ejecutar(OffsetDateTime ahora) {
        for (UUID id : empresas.activas()) {
            try {
                ContextoEmpresa.ejecutarComo(id, () -> procesamiento.procesar(ahora));
            } catch (RuntimeException e) {
                LOG.warn("No se pudo procesar la facturación de la empresa {}: {}", id, e.getMessage());
            }
        }
    }
}
