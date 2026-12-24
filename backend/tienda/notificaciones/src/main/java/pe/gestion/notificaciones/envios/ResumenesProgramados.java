package pe.gestion.notificaciones.envios;

import java.time.LocalDateTime;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import pe.gestion.compartido.tiempo.Fechas;

/** Cada 15 minutos procesa los resúmenes de las empresas cuya hora ya pasó. Se desactiva en las pruebas. */
@Component
@ConditionalOnProperty(name = "app.notificaciones.programado", havingValue = "true", matchIfMissing = true)
class ResumenesProgramados {

    private final ResumenesServicio resumenes;

    ResumenesProgramados(ResumenesServicio resumenes) {
        this.resumenes = resumenes;
    }

    @Scheduled(cron = "0 */15 * * * *", zone = "America/Lima")
    void procesar() {
        resumenes.procesar(LocalDateTime.now(Fechas.ZONA));
    }
}
