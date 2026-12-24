package pe.gestion.plataforma.empresas;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import pe.gestion.plataforma.implementacion.ImplementacionEmpresas;

/** Atiende la cola de aprovisionamiento y corre el proceso de las 00:10 (desactivable para pruebas). */
@Component
@ConditionalOnProperty(name = "app.aprovisionamiento.programado", havingValue = "true", matchIfMissing = true)
class AprovisionadorProgramado {

    private final Aprovisionador aprovisionador;
    private final CicloVidaEmpresas cicloVida;
    private final ImplementacionEmpresas implementacion;

    AprovisionadorProgramado(Aprovisionador aprovisionador, CicloVidaEmpresas cicloVida,
                             ImplementacionEmpresas implementacion) {
        this.aprovisionador = aprovisionador;
        this.cicloVida = cicloVida;
        this.implementacion = implementacion;
    }

    @Scheduled(fixedDelayString = "${app.aprovisionamiento.intervalo-ms:5000}")
    void atenderCola() {
        aprovisionador.procesarPendientes();
    }

    @Scheduled(cron = "0 10 0 * * *", zone = "America/Lima")
    void vencerSuscripciones() {
        try {
            cicloVida.vencer();
        } finally {
            implementacion.recalcularEnCurso();
        }
    }
}
