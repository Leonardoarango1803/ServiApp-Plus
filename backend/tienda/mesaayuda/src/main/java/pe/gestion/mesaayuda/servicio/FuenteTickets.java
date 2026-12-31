package pe.gestion.mesaayuda.servicio;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.FuenteVencimientos;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.mesaayuda.datos.MesaAyuda.Contacto;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.ContactoRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.TicketRepositorio;

/** Fuente de la bandeja de avisos: tickets abiertos con la fecha de Lima de su vencimiento de resolución. */
@Component
@Order(95)
class FuenteTickets implements FuenteVencimientos {

    private final TicketRepositorio tickets;
    private final ContactoRepositorio contactos;

    FuenteTickets(TicketRepositorio tickets, ContactoRepositorio contactos) {
        this.tickets = tickets;
        this.contactos = contactos;
    }

    @Override public String fuente() { return TICKET_ATENCION; }
    @Override public String modulo() { return Modulos.MESA_AYUDA; }
    @Override public Set<String> permisos() { return Set.of(Permisos.ATENDER, Permisos.SUPERVISAR); }
    /** El aviso de un ticket con responsable llega a esa persona y a quien supervisa. */
    @Override public String permisoTodos() { return Permisos.SUPERVISAR; }

    @Override
    @Transactional(readOnly = true)
    public List<Vencimiento> pendientes(LocalDate hasta) {
        OffsetDateTime ahora = OffsetDateTime.now();
        Map<UUID, String> nombres = new HashMap<>();
        return tickets.abiertos().stream()
                .map(t -> new Object[] {t, TicketsServicio.venceResolucion(t, ahora).atZoneSameInstant(Fechas.ZONA)
                        .toLocalDate()})
                .filter(x -> !((LocalDate) x[1]).isAfter(hasta))
                .sorted((a, b) -> ((LocalDate) a[1]).compareTo((LocalDate) b[1]))
                .map(x -> {
                    var t = (pe.gestion.mesaayuda.datos.MesaAyuda.Ticket) x[0];
                    String contacto = nombres.computeIfAbsent(t.contactoId,
                            id -> contactos.findById(id).map((Contacto c) -> c.nombre).orElse(null));
                    return new Vencimiento(t.id, TicketsServicio.numero(t.numero) + " · " + t.asunto, contacto, null,
                            (LocalDate) x[1], null, t.responsableId);
                }).toList();
    }
}
