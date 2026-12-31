package pe.gestion.mesaayuda.servicio;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import pe.gestion.compartido.persistencia.EsperaBloqueos;
import pe.gestion.mesaayuda.datos.MesaAyuda;
import pe.gestion.mesaayuda.datos.MesaAyuda.Conversacion;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.AdjuntoRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.ConversacionRepositorio;

/**
 * Proceso periódico de la mesa de ayuda en la empresa actual:
 * <ul>
 *   <li>resuelve las conversaciones PENDIENTE sin mensajes del cliente durante los días configurados, con cierre
 *   automático;</li>
 *   <li>marca los plazos incumplidos de los tickets y cierra los resueltos hace 7 días;</li>
 *   <li>reintenta la descarga de los adjuntos entrantes pendientes o fallidos, hasta 3 intentos.</li>
 * </ul>
 * Las pruebas lo invocan con una hora simulada.
 */
@Service
public class ProcesosAtencion {

    private static final Logger LOG = LoggerFactory.getLogger(ProcesosAtencion.class);
    private static final int MAXIMO_OCUPADAS = 3;

    public record Resultado(int conversacionesResueltas, int ticketsActualizados, int adjuntosReintentados) {}

    private final ConversacionRepositorio conversaciones;
    private final AdjuntoRepositorio adjuntos;
    private final ConfiguracionAtencion configuracion;
    private final TicketsServicio tickets;
    private final Atencion atencion;
    private final Envios envios;
    private final TransactionTemplate tx;

    ProcesosAtencion(ConversacionRepositorio conversaciones, AdjuntoRepositorio adjuntos,
                     ConfiguracionAtencion configuracion, TicketsServicio tickets, Atencion atencion, Envios envios,
                     PlatformTransactionManager transacciones) {
        this.conversaciones = conversaciones;
        this.adjuntos = adjuntos;
        this.configuracion = configuracion;
        this.tickets = tickets;
        this.atencion = atencion;
        this.envios = envios;
        this.tx = new TransactionTemplate(transacciones);
    }

    public Resultado procesar(OffsetDateTime ahora) {
        int resueltas = cerrarPendientes(ahora);
        Integer actualizados = tx.execute(s -> tickets.procesar(ahora));
        List<UUID> porDescargar = tx.execute(s -> adjuntos.porDescargar());
        for (UUID id : porDescargar) {
            envios.descargar(id);
        }
        return new Resultado(resueltas, actualizados == null ? 0 : actualizados,
                porDescargar.size());
    }

    /**
     * Cada conversación va en su transacción: una ocupada por otra operación queda para la próxima vuelta sin deshacer
     * las demás. Con varias ocupadas se detiene, para no demorar a las otras empresas.
     */
    private int cerrarPendientes(OffsetDateTime ahora) {
        int dias = tx.execute(s -> configuracion.actual().diasCierre);
        int n = 0;
        int ocupadas = 0;
        for (UUID id : conversaciones.pendientesAntesDe(ahora.minusDays(dias))) {
            try {
                if (Boolean.TRUE.equals(tx.execute(s -> cerrar(id, dias, ahora)))) n++;
            } catch (RuntimeException e) {
                if (!EsperaBloqueos.ocupado(e)) throw e;
                LOG.warn("Conversación {} ocupada: su cierre queda para la próxima vuelta", id);
                if (++ocupadas >= MAXIMO_OCUPADAS) break;
            }
        }
        return n;
    }

    private boolean cerrar(UUID id, int dias, OffsetDateTime ahora) {
        Conversacion c = conversaciones.paraActualizar(id).orElse(null);
        if (c == null || !MesaAyuda.PENDIENTE.equals(c.estado)) return false;
        c.estado = MesaAyuda.RESUELTA;
        c.resueltaEn = ahora;
        c.cierreAutomatico = true;
        c.pendienteDesde = null;
        c.actualizadoEn = ahora;
        conversaciones.save(c);
        atencion.evento(c.id, "ESTADO", "PENDIENTE → RESUELTA: cierre automático tras " + dias + " días sin "
                + "respuesta del cliente", null);
        return true;
    }
}
