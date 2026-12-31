package pe.gestion.mesaayuda.servicio;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import pe.gestion.compartido.api.ListasValores;
import pe.gestion.compartido.api.PedidosWebConsulta;
import pe.gestion.compartido.api.UsuariosEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.mesaayuda.datos.MesaAyuda.Contacto;
import pe.gestion.mesaayuda.datos.MesaAyuda.Conversacion;
import pe.gestion.mesaayuda.datos.MesaAyuda.Plazo;
import pe.gestion.mesaayuda.datos.MesaAyuda.Ticket;
import pe.gestion.mesaayuda.datos.MesaAyuda.TicketEvento;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.ConfigRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.ContactoRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.ConversacionRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.TicketEventoRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.TicketRepositorio;
import pe.gestion.ventas.VentasApi;

/**
 * Tickets de atención ({@code MESA_AYUDA:ATENDER}) con número {@code TK-000001} sin huecos, categoría de la lista
 * {@code CATEGORIA_TICKET}, prioridad, responsable, estados y plazos (SLA) en horas corridas desde la creación:
 * <ul>
 *   <li>el tiempo en {@code EN_ESPERA} corre el plazo de resolución; el de primera respuesta no se pausa;</li>
 *   <li>la primera respuesta es el primer mensaje no automático al contacto en la conversación vinculada después de
 *   crear el ticket, o el primer paso a {@code EN_PROCESO}, lo que ocurra antes;</li>
 *   <li>un plazo incumplido queda incumplido aunque después se resuelva.</li>
 * </ul>
 * Sin {@code MESA_AYUDA:SUPERVISAR}, cada quien ve y cambia sus tickets y los que no tienen responsable (cambio
 * limitar-casos-por-responsable): la regla está en {@link #visible(Ticket)} y vale en la lista, en las operaciones por
 * id, en la ficha del contacto y en la conversación.
 */
@Service
public class TicketsServicio {

    public static final String NUEVO = "NUEVO";
    public static final String EN_PROCESO = "EN_PROCESO";
    public static final String EN_ESPERA = "EN_ESPERA";
    public static final String RESUELTO = "RESUELTO";
    public static final String CERRADO = "CERRADO";
    static final Set<String> ABIERTOS = Set.of(NUEVO, EN_PROCESO, EN_ESPERA);
    static final int DIAS_CIERRE = 7;

    private static final Map<String, Set<String>> TRANSICIONES = Map.of(
            NUEVO, Set.of(EN_PROCESO, EN_ESPERA, RESUELTO),
            EN_PROCESO, Set.of(EN_ESPERA, RESUELTO),
            EN_ESPERA, Set.of(EN_PROCESO, RESUELTO),
            RESUELTO, Set.of(EN_PROCESO, CERRADO),
            CERRADO, Set.of());

    public record Solicitud(String asunto, String descripcion, UUID contactoId, UUID conversacionId, String categoria,
                            String prioridad, UUID responsableId, String pedidoRef, UUID ventaId) {}

    public record Cambio(String prioridad, UUID responsableId, String categoria, Boolean sinResponsable) {}

    public record ContactoResumen(UUID id, String nombre, String telefono) {}

    public record EventoVista(String tipo, String anterior, String nuevo, String detalle, UUID usuarioId,
                              String usuario, OffsetDateTime fecha) {}

    public record TicketVista(UUID id, String numero, String asunto, String descripcion, ContactoResumen contacto,
                              UUID conversacionId, String categoria, String prioridad, String estado,
                              UUID responsableId, String responsable, String pedidoRef, UUID ventaId, String solucion,
                              OffsetDateTime creadoEn, OffsetDateTime vencePrimeraRespuesta,
                              OffsetDateTime venceResolucion, OffsetDateTime primeraRespuestaEn,
                              Boolean cumplePrimeraRespuesta, Boolean cumpleResolucion, boolean vencido,
                              boolean pausado, OffsetDateTime resueltoEn, OffsetDateTime cerradoEn,
                              List<EventoVista> eventos) {}

    public record Filtro(String estado, String categoria, String prioridad, UUID responsableId, UUID contactoId,
                         Boolean vencidos, Boolean mios, String texto) {}

    private final TicketRepositorio tickets;
    private final TicketEventoRepositorio eventos;
    private final ContactoRepositorio contactos;
    private final ConversacionRepositorio conversaciones;
    private final ConfigRepositorio config;
    private final ListasValores listas;
    private final UsuariosEmpresa usuarios;
    private final VentasApi ventas;
    private final ObjectProvider<PedidosWebConsulta> pedidosWeb;

    @PersistenceContext
    private EntityManager em;

    TicketsServicio(TicketRepositorio tickets, TicketEventoRepositorio eventos, ContactoRepositorio contactos,
                    ConversacionRepositorio conversaciones, ConfigRepositorio config, ListasValores listas,
                    UsuariosEmpresa usuarios, VentasApi ventas, ObjectProvider<PedidosWebConsulta> pedidosWeb) {
        this.tickets = tickets;
        this.eventos = eventos;
        this.contactos = contactos;
        this.conversaciones = conversaciones;
        this.config = config;
        this.listas = listas;
        this.usuarios = usuarios;
        this.ventas = ventas;
        this.pedidosWeb = pedidosWeb;
    }

    public static String numero(long n) {
        return String.format("TK-%06d", n);
    }

    @Transactional
    public TicketVista crear(Solicitud s) {
        if (s == null) throw ErrorNegocio.validacion("asunto", "Indique el ticket");
        String asunto = texto(s.asunto(), 150, "asunto", true);
        String descripcion = texto(s.descripcion(), 4000, "descripcion", false);
        UUID contactoId = s.contactoId();
        Conversacion conv = null;
        if (s.conversacionId() != null) {
            // Con la conversación bloqueada, para que no cambie de responsable entre la revisión y la creación.
            conv = conversaciones.paraActualizar(s.conversacionId())
                    .orElseThrow(() -> ErrorNegocio.noEncontrado("No existe la conversación " + s.conversacionId()));
            // Crear desde una conversación pide poder verla: la respuesta trae el nombre y el teléfono del contacto.
            if (!Permisos.supervisa() && conv.asignadoA != null && !conv.asignadoA.equals(UsuarioActual.requerido())) {
                throw ErrorNegocio.accesoDenegado("CONVERSACION_DE_OTRO_USUARIO",
                        "La conversación está asignada a otro usuario");
            }
            if (contactoId != null && !contactoId.equals(conv.contactoId)) {
                throw ErrorNegocio.validacion("contactoId", "El contacto no es el de la conversación");
            }
            contactoId = conv.contactoId;
        }
        if (contactoId == null) throw ErrorNegocio.validacion("contactoId", "Indique el contacto o la conversación");
        UUID cid = contactoId;
        contactos.findById(cid).orElseThrow(() -> ErrorNegocio.noEncontrado("No existe el contacto " + cid));
        String categoria = categoria(s.categoria());
        String prioridad = prioridad(s.prioridad());
        Ticket t = new Ticket();
        t.numero = siguienteNumero();
        t.asunto = asunto;
        t.descripcion = descripcion;
        t.contactoId = contactoId;
        t.conversacionId = conv == null ? null : conv.id;
        t.categoria = categoria;
        t.prioridad = prioridad;
        t.responsableId = s.responsableId() == null ? null : responsable(s.responsableId());
        t.pedidoRef = pedido(s.pedidoRef(), conv);
        if (s.ventaId() != null) {
            ventas.estadoVenta(s.ventaId())
                    .orElseThrow(() -> ErrorNegocio.validacion("ventaId", "No existe la venta " + s.ventaId()));
            t.ventaId = s.ventaId();
        }
        t.creadoPor = UsuarioActual.id().orElse(null);
        t.creadoEn = OffsetDateTime.now();
        plazos(t);
        t = tickets.saveAndFlush(t);
        evento(t, "CREADO", null, NUEVO, numero(t.numero));
        return vista(t, true);
    }

    @Transactional(readOnly = true)
    public List<TicketVista> listar(Filtro f) {
        Filtro filtro = f == null ? new Filtro(null, null, null, null, null, null, null, null) : f;
        OffsetDateTime ahora = OffsetDateTime.now();
        UUID yo = UsuarioActual.id().orElse(null);
        String q = filtro.texto() == null || filtro.texto().isBlank() ? null
                : filtro.texto().trim().toLowerCase(Locale.ROOT);
        Map<UUID, Contacto> cache = new HashMap<>();
        // La regla de acceso va en la consulta: aplicada después del tope, a quien atiende le faltarían casos propios.
        boolean todosLosCasos = Permisos.supervisa();
        var consulta = em.createQuery("select t from MATicket t"
                + (todosLosCasos ? "" : " where t.responsableId is null or t.responsableId = :yo")
                + " order by t.creadoEn desc", Ticket.class);
        if (!todosLosCasos) consulta.setParameter("yo", UsuarioActual.requerido());
        List<Ticket> todos = consulta.setMaxResults(2000).getResultList();
        List<Ticket> r = new ArrayList<>();
        for (Ticket t : todos) {
            if (filtro.estado() != null && !filtro.estado().equals(t.estado)) continue;
            if (filtro.categoria() != null && !filtro.categoria().equals(t.categoria)) continue;
            if (filtro.prioridad() != null && !filtro.prioridad().equals(t.prioridad)) continue;
            if (filtro.responsableId() != null && !filtro.responsableId().equals(t.responsableId)) continue;
            if (Boolean.TRUE.equals(filtro.mios()) && (yo == null || !yo.equals(t.responsableId))) continue;
            if (filtro.contactoId() != null && !filtro.contactoId().equals(t.contactoId)) continue;
            if (Boolean.TRUE.equals(filtro.vencidos()) && !vencido(t, ahora)) continue;
            if (q != null) {
                Contacto c = cache.computeIfAbsent(t.contactoId, id -> contactos.findById(id).orElse(null));
                String texto = (numero(t.numero) + " " + t.asunto + " " + (t.descripcion == null ? "" : t.descripcion)
                        + " " + (c == null ? "" : c.nombre + " " + (c.telefono == null ? "" : c.telefono)))
                        .toLowerCase(Locale.ROOT);
                if (!texto.contains(q)) continue;
            }
            r.add(t);
        }
        r.sort(Comparator.comparing((Ticket t) -> !vencido(t, ahora))
                .thenComparing(t -> t.creadoEn, Comparator.reverseOrder()));
        Map<UUID, String> nombres = nombres();
        return r.stream().limit(500).map(t -> vista(t, false, nombres, ahora)).toList();
    }

    @Transactional(readOnly = true)
    public TicketVista obtener(UUID id) {
        return vista(accesible(requerido(id)), true);
    }

    @Transactional
    public TicketVista cambiarEstado(UUID id, String estado, String solucion) {
        Ticket t = paraActualizar(id);
        if (estado == null || !TRANSICIONES.containsKey(estado)) {
            throw ErrorNegocio.validacion("estado", "El estado es NUEVO, EN_PROCESO, EN_ESPERA, RESUELTO o CERRADO");
        }
        if (CERRADO.equals(t.estado)) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "TICKET_CERRADO", "El ticket está cerrado y no cambia");
        }
        if (estado.equals(t.estado)) return vista(t, true);
        if (!TRANSICIONES.get(t.estado).contains(estado)) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "TRANSICION_INVALIDA",
                    "El ticket no puede pasar de " + t.estado + " a " + estado);
        }
        OffsetDateTime ahora = OffsetDateTime.now();
        if (RESUELTO.equals(estado)) {
            if (solucion == null || solucion.isBlank()) {
                throw ErrorNegocio.validacion("solucion", "Escriba la solución para resolver el ticket");
            }
            t.solucion = texto(solucion, 4000, "solucion", true);
        }
        String anterior = t.estado;
        reanudar(t, ahora);
        if (EN_ESPERA.equals(estado)) {
            t.pausadoDesde = ahora;
        }
        if (EN_PROCESO.equals(estado)) {
            respondido(t, ahora);
            if (RESUELTO.equals(anterior)) {
                t.resueltoEn = null;
                if (!Boolean.FALSE.equals(t.cumpleResolucion)) t.cumpleResolucion = null;
            }
        }
        if (RESUELTO.equals(estado)) {
            t.resueltoEn = ahora;
            if (!Boolean.FALSE.equals(t.cumpleResolucion)) t.cumpleResolucion = !ahora.isAfter(t.venceResolucion);
        }
        if (CERRADO.equals(estado)) {
            t.cerradoEn = ahora;
        }
        t.estado = estado;
        t.actualizadoEn = ahora;
        evento(t, "ESTADO", anterior, estado, RESUELTO.equals(estado) ? t.solucion : null);
        return vista(tickets.save(t), true);
    }

    @Transactional
    public TicketVista actualizar(UUID id, Cambio c) {
        Ticket t = paraActualizar(id);
        if (CERRADO.equals(t.estado)) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "TICKET_CERRADO", "El ticket está cerrado y no cambia");
        }
        if (c == null) throw ErrorNegocio.validacion("ticket", "Indique el cambio");
        if (c.prioridad() != null && !c.prioridad().equals(t.prioridad)) {
            String nueva = prioridad(c.prioridad());
            evento(t, "PRIORIDAD", t.prioridad, nueva, null);
            t.prioridad = nueva;
            plazos(t);
        }
        if (c.categoria() != null && !c.categoria().equals(t.categoria)) {
            String nueva = categoria(c.categoria());
            evento(t, "CATEGORIA", t.categoria, nueva, null);
            t.categoria = nueva;
        }
        if (Boolean.TRUE.equals(c.sinResponsable()) && t.responsableId != null) {
            evento(t, "RESPONSABLE", nombre(t.responsableId), null, null);
            t.responsableId = null;
        } else if (c.responsableId() != null && !c.responsableId().equals(t.responsableId)) {
            UUID nuevo = responsable(c.responsableId());
            evento(t, "RESPONSABLE", t.responsableId == null ? null : nombre(t.responsableId), nombre(nuevo), null);
            t.responsableId = nuevo;
        }
        t.actualizadoEn = OffsetDateTime.now();
        return vista(tickets.save(t), true);
    }

    @Transactional
    public TicketVista comentar(UUID id, String texto) {
        Ticket t = paraActualizar(id);
        evento(t, "COMENTARIO", null, null, texto(texto, 4000, "texto", true));
        t.actualizadoEn = OffsetDateTime.now();
        return vista(tickets.save(t), true);
    }

    /** Un mensaje no automático al contacto en la conversación: primera respuesta de sus tickets abiertos. */
    @Transactional
    public void respuestaEnConversacion(UUID conversacionId, OffsetDateTime momento) {
        for (Ticket t : tickets.sinPrimeraRespuesta(conversacionId)) {
            if (!t.creadoEn.isAfter(momento)) {
                respondido(t, momento);
                tickets.save(t);
            }
        }
    }

    /**
     * Proceso periódico: marca como incumplidos los plazos vencidos sin cumplir y cierra los tickets resueltos hace 7
     * días. Devuelve cuántos tickets cambió.
     */
    @Transactional
    public int procesar(OffsetDateTime ahora) {
        int cambios = 0;
        for (Ticket t : tickets.abiertos()) {
            boolean cambio = false;
            if (t.primeraRespuestaEn == null && t.cumplePrimeraRespuesta == null
                    && t.vencePrimeraRespuesta.isBefore(ahora)) {
                t.cumplePrimeraRespuesta = false;
                evento(t, "PLAZO_INCUMPLIDO", null, null, "Primera respuesta");
                cambio = true;
            }
            if (t.cumpleResolucion == null && venceResolucion(t, ahora).isBefore(ahora)) {
                t.cumpleResolucion = false;
                evento(t, "PLAZO_INCUMPLIDO", null, null, "Resolución");
                cambio = true;
            }
            if (cambio) {
                tickets.save(t);
                cambios++;
            }
        }
        for (UUID id : tickets.resueltosAntesDe(ahora.minusDays(DIAS_CIERRE))) {
            Ticket t = tickets.paraActualizar(id).orElseThrow();
            t.estado = CERRADO;
            t.cerradoEn = ahora;
            t.actualizadoEn = ahora;
            eventos.save(new TicketEvento(t.id, "ESTADO", RESUELTO, CERRADO, "Cierre automático", null));
            tickets.save(t);
            cambios++;
        }
        return cambios;
    }

    // ---------- Para la bandeja de avisos y otros ----------

    /** Vence la resolución, contando la espera en curso. */
    static OffsetDateTime venceResolucion(Ticket t, OffsetDateTime ahora) {
        if (t.pausadoDesde == null) return t.venceResolucion;
        return t.venceResolucion.plus(Duration.between(t.pausadoDesde, ahora.isAfter(t.pausadoDesde) ? ahora
                : t.pausadoDesde));
    }

    /** Abierto con algún plazo vencido: la primera respuesta sin dar o la resolución. */
    static boolean vencido(Ticket t, OffsetDateTime ahora) {
        if (!ABIERTOS.contains(t.estado)) return false;
        return (t.primeraRespuestaEn == null && t.vencePrimeraRespuesta.isBefore(ahora))
                || venceResolucion(t, ahora).isBefore(ahora);
    }

    @Transactional(readOnly = true)
    public List<TicketVista> deContacto(UUID contactoId) {
        Map<UUID, String> nombres = nombres();
        OffsetDateTime ahora = OffsetDateTime.now();
        return tickets.findByContactoIdOrderByCreadoEnDesc(contactoId).stream().filter(TicketsServicio::visible)
                .map(t -> vista(t, false, nombres, ahora)).toList();
    }

    /** Lo ve su responsable, cualquiera que atienda si no tiene, y quien supervisa. Haberlo creado no cuenta. */
    static boolean visible(Ticket t) {
        return t.responsableId == null || Permisos.supervisa()
                || t.responsableId.equals(UsuarioActual.id().orElse(null));
    }

    // ---------- Internos ----------

    private void plazos(Ticket t) {
        Plazo p = config.actual().plazo(t.prioridad);
        t.vencePrimeraRespuesta = t.creadoEn.plusHours(p.primeraRespuesta());
        t.venceResolucion = t.creadoEn.plusHours(p.resolucion()).plusSeconds(t.pausaAcumuladaSeg);
    }

    /** Si estaba en espera, suma la espera a la pausa y corre el vencimiento de resolución. */
    private static void reanudar(Ticket t, OffsetDateTime ahora) {
        if (t.pausadoDesde == null) return;
        long seg = Math.max(0, Duration.between(t.pausadoDesde, ahora).getSeconds());
        t.pausaAcumuladaSeg += seg;
        t.venceResolucion = t.venceResolucion.plusSeconds(seg);
        t.pausadoDesde = null;
    }

    private static void respondido(Ticket t, OffsetDateTime momento) {
        if (t.primeraRespuestaEn != null) return;
        t.primeraRespuestaEn = momento;
        if (!Boolean.FALSE.equals(t.cumplePrimeraRespuesta)) {
            t.cumplePrimeraRespuesta = !momento.isAfter(t.vencePrimeraRespuesta);
        }
    }

    private long siguienteNumero() {
        Object v = em.createNativeQuery("UPDATE secuencia_ticket SET ultimo = ultimo + 1 WHERE id = 1 RETURNING ultimo")
                .getSingleResult();
        return ((Number) v).longValue();
    }

    private String categoria(String codigo) {
        if (codigo == null || codigo.isBlank()) throw ErrorNegocio.validacion("categoria", "Indique la categoría");
        return listas.activoRequerido(ListasValores.CATEGORIA_TICKET, codigo, "categoria").codigo();
    }

    private static String prioridad(String p) {
        if (p == null || !ConfiguracionAtencion.PRIORIDADES.contains(p)) {
            throw ErrorNegocio.validacion("prioridad", "La prioridad es BAJA, MEDIA, ALTA o URGENTE");
        }
        return p;
    }

    private UUID responsable(UUID id) {
        boolean puede = usuarios.activos().stream().anyMatch(u -> u.id().equals(id)
                && (u.permisos().contains(Permisos.ATENDER) || u.permisos().contains(Permisos.SUPERVISAR)));
        if (!puede) {
            throw ErrorNegocio.validacion("responsableId", "El responsable debe ser un usuario activo de la mesa de ayuda");
        }
        return id;
    }

    private String pedido(String ref, Conversacion conv) {
        if (ref == null || ref.isBlank()) return conv == null ? null : conv.pedidoRef;
        PedidosWebConsulta consulta = pedidosWeb.getIfAvailable();
        String numero = ref.trim().toUpperCase(Locale.ROOT);
        if (consulta == null || consulta.porNumero(numero).isEmpty()) {
            throw ErrorNegocio.validacion("pedidoRef", "No existe el pedido " + numero);
        }
        return numero;
    }

    private static String texto(String v, int max, String campo, boolean obligatorio) {
        String t = v == null ? "" : v.trim();
        if (t.isEmpty()) {
            if (obligatorio) throw ErrorNegocio.validacion(campo, "El campo " + campo + " es obligatorio");
            return null;
        }
        if (t.length() > max) throw ErrorNegocio.validacion(campo, "Hasta " + max + " caracteres");
        return t;
    }

    private void evento(Ticket t, String tipo, String anterior, String nuevo, String detalle) {
        eventos.save(new TicketEvento(t.id, tipo, anterior, nuevo, detalle, UsuarioActual.id().orElse(null)));
    }

    private Ticket requerido(UUID id) {
        return tickets.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("No existe el ticket " + id));
    }

    /** Con la fila bloqueada: si dos toman a la vez un ticket libre, el segundo ya lo ve con responsable. */
    private Ticket paraActualizar(UUID id) {
        return accesible(tickets.paraActualizar(id)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No existe el ticket " + id)));
    }

    private static Ticket accesible(Ticket t) {
        if (!visible(t)) {
            throw ErrorNegocio.accesoDenegado("TICKET_DE_OTRO_USUARIO", "El ticket está a cargo de otro usuario");
        }
        return t;
    }

    private Map<UUID, String> nombres() {
        Map<UUID, String> m = new HashMap<>();
        usuarios.activos().forEach(u -> m.put(u.id(), u.nombre()));
        return m;
    }

    private String nombre(UUID usuarioId) {
        return usuarioId == null ? null : nombres().getOrDefault(usuarioId, usuarioId.toString());
    }

    private TicketVista vista(Ticket t, boolean conEventos) {
        return vista(t, conEventos, nombres(), OffsetDateTime.now());
    }

    private TicketVista vista(Ticket t, boolean conEventos, Map<UUID, String> nombres, OffsetDateTime ahora) {
        Contacto c = contactos.findById(t.contactoId).orElse(null);
        List<EventoVista> evs = !conEventos ? List.of() : eventos.findByTicketIdOrderByCreadoEnAsc(t.id).stream()
                .map(e -> new EventoVista(e.tipo, e.anterior, e.nuevo, e.detalle, e.usuarioId,
                        e.usuarioId == null ? null : nombres.get(e.usuarioId), e.creadoEn)).toList();
        return new TicketVista(t.id, numero(t.numero), t.asunto, t.descripcion,
                c == null ? null : new ContactoResumen(c.id, c.nombre, c.telefono), t.conversacionId, t.categoria,
                t.prioridad, t.estado, t.responsableId, t.responsableId == null ? null : nombres.get(t.responsableId),
                t.pedidoRef, t.ventaId, t.solucion, t.creadoEn, t.vencePrimeraRespuesta, venceResolucion(t, ahora),
                t.primeraRespuestaEn, t.cumplePrimeraRespuesta, t.cumpleResolucion, vencido(t, ahora),
                t.pausadoDesde != null, t.resueltoEn, t.cerradoEn, evs);
    }
}
