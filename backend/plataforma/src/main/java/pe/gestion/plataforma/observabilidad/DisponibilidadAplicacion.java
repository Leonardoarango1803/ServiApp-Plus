package pe.gestion.plataforma.observabilidad;

import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.availability.ApplicationAvailabilityBean;
import org.springframework.boot.availability.AvailabilityChangeEvent;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * Disponibilidad de la aplicación (reemplaza a la de Spring Boot) que puede retener el tráfico: mientras está
 * retenida, ignora el {@code ACCEPTING_TRAFFIC} que Spring Boot publica al quedar lista. La migración inicial de las
 * empresas la retiene ({@code REFUSING_TRAFFIC}) y la libera ({@code ACCEPTING_TRAFFIC}) al terminar, así la sonda de
 * disponibilidad no responde lista antes de tiempo, sin importar el orden de los avisos.
 */
@Component
public class DisponibilidadAplicacion extends ApplicationAvailabilityBean {

    private static final Logger log = LoggerFactory.getLogger(DisponibilidadAplicacion.class);

    private final ApplicationEventPublisher eventos;
    private final AtomicBoolean retenida = new AtomicBoolean();

    public DisponibilidadAplicacion(ApplicationEventPublisher eventos) {
        this.eventos = eventos;
    }

    /** Deja de aceptar tráfico hasta {@link #liberar()}. */
    public void retener() {
        retenida.set(true);
        AvailabilityChangeEvent.publish(eventos, this, ReadinessState.REFUSING_TRAFFIC);
    }

    /** Vuelve a aceptar tráfico. */
    public void liberar() {
        retenida.set(false);
        AvailabilityChangeEvent.publish(eventos, this, ReadinessState.ACCEPTING_TRAFFIC);
    }

    public boolean retenida() {
        return retenida.get();
    }

    @Override
    public void onApplicationEvent(AvailabilityChangeEvent<?> evento) {
        if (evento.getState() == ReadinessState.ACCEPTING_TRAFFIC && retenida.get()) {
            log.info("La instancia sigue sin aceptar tráfico hasta terminar la migración inicial de las empresas");
            return;
        }
        super.onApplicationEvent(evento);
    }
}
