package pe.gestion.plataforma.respaldos;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import jakarta.annotation.PreDestroy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Tareas programadas de respaldos, restauraciones, exportaciones y bajas (desactivables para pruebas). Al arrancar,
 * retoma lo que quedó a medias. El ejecutor de la cola corre en hilos propios ({@code app.respaldos.hilos}), para que un
 * respaldo largo no detenga las tareas programadas del resto de la aplicación.
 */
@Component
@ConditionalOnProperty(name = "app.respaldos.programado", havingValue = "true", matchIfMissing = true)
class RespaldosProgramados {

    private static final Logger log = LoggerFactory.getLogger(RespaldosProgramados.class);

    private final RespaldosServicio respaldos;
    private final RestauracionesServicio restauraciones;
    private final ExportacionesServicio exportaciones;
    private final BajasServicio bajas;
    private final long intervaloMs;
    private final int hilos;
    private final ScheduledExecutorService ejecutor;

    RespaldosProgramados(RespaldosServicio respaldos, RestauracionesServicio restauraciones,
                         ExportacionesServicio exportaciones, BajasServicio bajas,
                         @Value("${app.respaldos.intervalo-ms:30000}") long intervaloMs,
                         @Value("${app.respaldos.hilos:1}") int hilos) {
        this.respaldos = respaldos;
        this.restauraciones = restauraciones;
        this.exportaciones = exportaciones;
        this.bajas = bajas;
        this.intervaloMs = Math.max(1000, intervaloMs);
        this.hilos = Math.max(1, Math.min(hilos, 8));
        AtomicInteger n = new AtomicInteger();
        this.ejecutor = Executors.newScheduledThreadPool(this.hilos, r -> {
            Thread t = new Thread(r, "respaldos-" + n.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
    }

    @EventListener(ApplicationReadyEvent.class)
    void reanudar() {
        respaldos.reanudar();
        restauraciones.reanudar();
        exportaciones.reanudar();
        for (int i = 0; i < hilos; i++) {
            ejecutor.scheduleWithFixedDelay(this::ejecutar, 30_000, intervaloMs, TimeUnit.MILLISECONDS);
        }
    }

    @PreDestroy
    void detener() {
        ejecutor.shutdownNow();
    }

    /**
     * Una vuelta del ejecutor: primero las restauraciones (la empresa espera en mantenimiento), luego una exportación y
     * un respaldo a la vez, revisando las restauraciones entre uno y otro, hasta vaciar las colas.
     */
    void ejecutar() {
        try {
            boolean hubo;
            do {
                hubo = restauraciones.ejecutarPendientes() > 0;
                hubo |= exportaciones.ejecutarSiguiente().isPresent();
                hubo |= respaldos.ejecutarSiguiente().isPresent();
            } while (hubo && !Thread.currentThread().isInterrupted());
        } catch (RuntimeException | Error e) {
            // Sin capturarlo, el ejecutor dejaría de programar las vueltas siguientes.
            log.error("Falló el ejecutor de respaldos", e);
        }
    }

    @Scheduled(cron = "0 20 0 * * *", zone = "America/Lima")
    void bajasNocturnas() {
        LocalDate hoy = LocalDate.now(RespaldosServicio.LIMA);
        bajas.bajasAutomaticas(hoy);
        bajas.eliminarVencidas(hoy);
    }

    @Scheduled(cron = "0 0 2 * * *", zone = "America/Lima")
    void encolarNocturno() {
        respaldos.encolarNocturno(LocalDate.now(RespaldosServicio.LIMA), null);
    }

    @Scheduled(cron = "0 0 4 * * *", zone = "America/Lima")
    void limpiar() {
        respaldos.retener(LocalDate.now(RespaldosServicio.LIMA));
        restauraciones.limpiarAnteriores(OffsetDateTime.now());
        exportaciones.limpiar(OffsetDateTime.now());
    }
}
