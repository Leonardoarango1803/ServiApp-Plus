package pe.gestion.pagos.servicio;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.CobrosEnLinea;
import pe.gestion.pagos.datos.RepositoriosPagos.CobroRepositorio;

/**
 * Consulta a la pasarela los cobros {@code CREADO} o {@code PENDIENTE} sin cambios por más de 5 minutos y los cobros
 * abiertos ya vencidos; los vencidos sin pago aprobado quedan {@code EXPIRADO}.
 */
@Service
public class ConsultaCobros {

    private static final Logger LOG = LoggerFactory.getLogger(ConsultaCobros.class);

    private final CobroRepositorio cobros;
    private final CobrosServicio servicio;

    ConsultaCobros(CobroRepositorio cobros, CobrosServicio servicio) {
        this.cobros = cobros;
        this.servicio = servicio;
    }

    /** Procesa los cobros de la empresa actual; devuelve cuántos consultó. */
    public int procesar(OffsetDateTime ahora) {
        List<UUID> ids = porConsultar(ahora);
        for (UUID id : ids) {
            try {
                servicio.aplicar(id, CobrosServicio.PROCESO, ahora);
            } catch (RuntimeException e) {
                LOG.warn("No se pudo consultar el cobro {}: {}", id, e.getMessage());
            }
        }
        return ids.size();
    }

    @Transactional(readOnly = true)
    List<UUID> porConsultar(OffsetDateTime ahora) {
        return cobros.porConsultar(List.of(CobrosEnLinea.CREADO, CobrosEnLinea.PENDIENTE), ahora.minusMinutes(5),
                List.copyOf(CobrosServicio.ABIERTOS), ahora);
    }
}
