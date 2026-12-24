package pe.gestion.mesaayuda.web;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.mesaayuda.servicio.TicketsServicio;
import pe.gestion.mesaayuda.servicio.TicketsServicio.Cambio;
import pe.gestion.mesaayuda.servicio.TicketsServicio.Filtro;
import pe.gestion.mesaayuda.servicio.TicketsServicio.Solicitud;
import pe.gestion.mesaayuda.servicio.TicketsServicio.TicketVista;

/** Tickets de atención con su plazo (SLA), estados, historial y comentarios ({@code MESA_AYUDA:ATENDER}). */
@RestController
@RequestMapping("/api/v1/tickets")
@RequiereModulo(Modulos.MESA_AYUDA)
@PreAuthorize("hasAnyAuthority('MESA_AYUDA:ATENDER', 'MESA_AYUDA:SUPERVISAR')")
@Tag(name = "Mesa de ayuda")
class TicketsController {

    record EstadoSolicitud(String estado, String solucion) {}

    record ComentarioSolicitud(String texto) {}

    private final TicketsServicio tickets;

    TicketsController(TicketsServicio tickets) {
        this.tickets = tickets;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Crea un ticket TK-000001 desde una conversación o a mano, con sus plazos por prioridad")
    public TicketVista crear(@RequestBody Solicitud s) {
        return tickets.crear(s);
    }

    @GetMapping
    @Operation(summary = "Tickets con filtros; los vencidos primero. mios=true: los propios")
    public List<TicketVista> listar(@RequestParam(required = false) String estado,
                                    @RequestParam(required = false) String categoria,
                                    @RequestParam(required = false) String prioridad,
                                    @RequestParam(required = false) UUID responsableId,
                                    @RequestParam(required = false) UUID contactoId,
                                    @RequestParam(required = false) Boolean vencidos,
                                    @RequestParam(required = false) Boolean mios,
                                    @RequestParam(required = false) String texto) {
        return tickets.listar(new Filtro(estado, categoria, prioridad, responsableId, contactoId, vencidos, mios,
                texto));
    }

    @GetMapping("/{ticketId}")
    @Operation(summary = "Ticket con su historial y comentarios")
    public TicketVista obtener(@PathVariable UUID ticketId) {
        return tickets.obtener(ticketId);
    }

    @PatchMapping("/{ticketId}/estado")
    @Operation(summary = "Cambia el estado; resolver exige la solución; 409 TICKET_CERRADO o TRANSICION_INVALIDA")
    public TicketVista estado(@PathVariable UUID ticketId, @RequestBody EstadoSolicitud s) {
        return tickets.cambiarEstado(ticketId, s == null ? null : s.estado(), s == null ? null : s.solucion());
    }

    @PatchMapping("/{ticketId}")
    @Operation(summary = "Cambia la prioridad (recalcula los plazos), el responsable o la categoría")
    public TicketVista actualizar(@PathVariable UUID ticketId, @RequestBody Cambio c) {
        return tickets.actualizar(ticketId, c);
    }

    @PostMapping("/{ticketId}/comentarios")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Agrega un comentario interno, que nunca se envía al cliente")
    public TicketVista comentar(@PathVariable UUID ticketId, @RequestBody ComentarioSolicitud s) {
        return tickets.comentar(ticketId, s == null ? null : s.texto());
    }
}
