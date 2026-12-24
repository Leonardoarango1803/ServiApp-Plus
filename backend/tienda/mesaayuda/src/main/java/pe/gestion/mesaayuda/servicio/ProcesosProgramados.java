package pe.gestion.mesaayuda.servicio;

import java.time.OffsetDateTime;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import pe.gestion.compartido.api.AccesoModulo;
import pe.gestion.compartido.api.EmpresasActivas;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.seguridad.Modulos;

/** Cada minuto, para cada empresa activa con la mesa de ayuda, corre {@link ProcesosAtencion}. */
@Component
@ConditionalOnProperty(name = "app.mesa-ayuda.programado", havingValue = "true", matchIfMissing = true)
class ProcesosProgramados {

    private static final Logger LOG = LoggerFactory.getLogger(ProcesosProgramados.class);

    private final ProcesosAtencion procesos;
    private final EmpresasActivas empresas;
    private final AccesoModulo modulos;

    ProcesosProgramados(ProcesosAtencion procesos, EmpresasActivas empresas, AccesoModulo modulos) {
        this.procesos = procesos;
        this.empresas = empresas;
        this.modulos = modulos;
    }

    @Scheduled(cron = "0 * * * * *", zone = "America/Lima")
    void procesar() {
        for (UUID id : empresas.activas()) {
            try {
                ContextoEmpresa.ejecutarComo(id, () -> {
                    if (modulos.activo(Modulos.MESA_AYUDA)) {
                        procesos.procesar(OffsetDateTime.now());
                    }
                });
            } catch (RuntimeException e) {
                LOG.warn("No se pudo procesar la mesa de ayuda de la empresa {}: {}", id, e.getMessage());
            }
        }
    }
}
