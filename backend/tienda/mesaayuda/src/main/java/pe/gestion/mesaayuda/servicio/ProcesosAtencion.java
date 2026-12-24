package pe.gestion.mesaayuda.servicio;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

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
        Integer resueltas = tx.execute(s -> cerrarPendientes(ahora));
        Integer actualizados = tx.execute(s -> tickets.procesar(ahora));
        List<UUID> porDescargar = tx.execute(s -> adjuntos.porDescargar());
        for (UUID id : porDescargar) {
            envios.descargar(id);
        }
        return new Resultado(resueltas == null ? 0 : resueltas, actualizados == null ? 0 : actualizados,
                porDescargar.size());
    }

    private int cerrarPendientes(OffsetDateTime ahora) {
        int dias = configuracion.actual().diasCierre;
        int n = 0;
        for (UUID id : conversaciones.pendientesAntesDe(ahora.minusDays(dias))) {
            Conversacion c = conversaciones.paraActualizar(id).orElse(null);
            if (c == null || !MesaAyuda.PENDIENTE.equals(c.estado)) continue;
            c.estado = MesaAyuda.RESUELTA;
            c.resueltaEn = ahora;
            c.cierreAutomatico = true;
            c.pendienteDesde = null;
            c.actualizadoEn = ahora;
            conversaciones.save(c);
            atencion.evento(c.id, "ESTADO", "PENDIENTE → RESUELTA: cierre automático tras " + dias + " días sin "
                    + "respuesta del cliente", null);
            n++;
        }
        return n;
    }
}
