package pe.gestion.mesaayuda.servicio;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import pe.gestion.compartido.api.EmpresaActual;
import pe.gestion.compartido.api.UsuariosEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.mesaayuda.datos.MesaAyuda;
import pe.gestion.mesaayuda.datos.MesaAyuda.Adjunto;
import pe.gestion.mesaayuda.datos.MesaAyuda.Canal;
import pe.gestion.mesaayuda.datos.MesaAyuda.Contacto;
import pe.gestion.mesaayuda.datos.MesaAyuda.Conversacion;
import pe.gestion.mesaayuda.datos.MesaAyuda.ConversacionEtiqueta;
import pe.gestion.mesaayuda.datos.MesaAyuda.ConversacionEtiquetaId;
import pe.gestion.mesaayuda.datos.MesaAyuda.Etiqueta;
import pe.gestion.mesaayuda.datos.MesaAyuda.Mensaje;
import pe.gestion.mesaayuda.datos.MesaAyuda.Plantilla;
import pe.gestion.mesaayuda.datos.MesaAyuda.RespuestaRapida;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.AdjuntoRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.CanalRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.ContactoRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.ConversacionEtiquetaRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.ConversacionEventoRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.ConversacionRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.EtiquetaRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.MensajeRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.PlantillaRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.RespuestaRapidaRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.TicketRepositorio;

/**
 * Bandeja de conversaciones ({@code MESA_AYUDA:ATENDER}; con {@code MESA_AYUDA:SUPERVISAR} se ven y se operan todas):
 * <ul>
 *   <li>quien atiende ve las conversaciones sin asignar y las suyas; las más antiguas sin respuesta van primero;</li>
 *   <li>tomar una conversación ya asignada responde 409 {@code CONVERSACION_ASIGNADA}; el supervisor reasigna;</li>
 *   <li>responder una conversación sin asignar la asigna a quien responde;</li>
 *   <li>en WhatsApp, fuera de la ventana de 24 horas solo se envían plantillas (422 {@code VENTANA_CERRADA}).</li>
 * </ul>
 */
@Service
public class ConversacionesServicio {

    static final int MAX_TEXTO = 4096;
    static final int LIMITE = 100;

    public record Filtro(String estado, String canal, UUID asignadoA, Boolean sinAsignar, UUID etiquetaId,
                         String texto, OffsetDateTime cambiosDesde) {}

    /** {@code telefonoSinVerificar}: el que escribió un visitante del chat web; no identifica al contacto. */
    public record ContactoResumen(UUID id, String nombre, String telefono, UUID clienteId, boolean anonimizado,
                                  String telefonoSinVerificar) {}

    public record UltimoMensaje(String direccion, String tipo, String texto, OffsetDateTime fecha) {}

    public record ConversacionResumen(UUID id, String estado, String canal, ContactoResumen contacto, UUID asignadoA,
                                      String asignado, UltimoMensaje ultimoMensaje, OffsetDateTime ultimoEntranteEn,
                                      OffsetDateTime ventanaHasta, boolean ventanaAbierta, String pedidoRef,
                                      List<String> etiquetas, boolean fueraDeHorario, OffsetDateTime primerMensajeEn,
                                      OffsetDateTime actualizadoEn) {}

    /** {@code minutosEspera}: desde cuántos minutos sin respuesta se destaca una conversación (de la configuración). */
    public record Bandeja(List<ConversacionResumen> conversaciones, OffsetDateTime hasta, int minutosEspera) {}

    public record AdjuntoVista(UUID id, String tipo, String nombre, Long tamano, String estado, String error) {}

    public record MensajeVista(UUID id, long secuencia, String direccion, String tipo, String texto, String plantilla,
                               List<String> parametros, String estado, String error, UUID usuarioId, String usuario,
                               boolean automatico, OffsetDateTime fecha, List<AdjuntoVista> adjuntos) {}

    public record EventoVista(String tipo, String detalle, UUID usuarioId, String usuario, OffsetDateTime fecha) {}

    public record TicketBreve(UUID id, String numero, String asunto, String estado, String prioridad) {}

    public record ConversacionDetalle(ConversacionResumen conversacion, List<MensajeVista> mensajes,
                                      List<EventoVista> historial, List<TicketBreve> tickets,
                                      OffsetDateTime primeraRespuestaEn, OffsetDateTime resueltaEn,
                                      boolean cierreAutomatico) {}

    public record Respuesta(String texto, String respuestaRapida, String plantilla, String idioma,
                            List<String> parametros) {}

    private final ConversacionRepositorio conversaciones;
    private final ContactoRepositorio contactos;
    private final CanalRepositorio canales;
    private final MensajeRepositorio mensajes;
    private final AdjuntoRepositorio adjuntos;
    private final ConversacionEventoRepositorio eventos;
    private final EtiquetaRepositorio etiquetas;
    private final ConversacionEtiquetaRepositorio etiquetadas;
    private final RespuestaRapidaRepositorio respuestas;
    private final PlantillaRepositorio plantillas;
    private final TicketRepositorio tickets;
    private final Atencion atencion;
    private final Adjuntos archivos;
    private final UsuariosEmpresa usuarios;
    private final EmpresaActual empresa;

    @PersistenceContext
    private EntityManager em;

    ConversacionesServicio(ConversacionRepositorio conversaciones, ContactoRepositorio contactos,
                           CanalRepositorio canales, MensajeRepositorio mensajes, AdjuntoRepositorio adjuntos,
                           ConversacionEventoRepositorio eventos, EtiquetaRepositorio etiquetas,
                           ConversacionEtiquetaRepositorio etiquetadas, RespuestaRapidaRepositorio respuestas,
                           PlantillaRepositorio plantillas, TicketRepositorio tickets, Atencion atencion,
                           Adjuntos archivos, UsuariosEmpresa usuarios, EmpresaActual empresa) {
        this.conversaciones = conversaciones;
        this.contactos = contactos;
        this.canales = canales;
        this.mensajes = mensajes;
        this.adjuntos = adjuntos;
        this.eventos = eventos;
        this.etiquetas = etiquetas;
        this.etiquetadas = etiquetadas;
        this.respuestas = respuestas;
        this.plantillas = plantillas;
        this.tickets = tickets;
        this.atencion = atencion;
        this.archivos = archivos;
        this.usuarios = usuarios;
        this.empresa = empresa;
    }

    // ---------- Consultas ----------

    @Transactional(readOnly = true)
    public Bandeja bandeja(Filtro f) {
        Filtro filtro = f == null ? new Filtro(null, null, null, null, null, null, null) : f;
        OffsetDateTime hasta = OffsetDateTime.now().minusSeconds(1);
        StringBuilder sql = new StringBuilder("SELECT c.id FROM conversacion c "
                + "JOIN contacto_atencion ct ON ct.id = c.contacto_id JOIN canal_atencion ca ON ca.id = c.canal_id "
                + "WHERE 1 = 1");
        Map<String, Object> p = new HashMap<>();
        if (!Permisos.supervisa()) {
            sql.append(" AND (c.asignado_a IS NULL OR c.asignado_a = :yo)");
            p.put("yo", UsuarioActual.requerido());
        }
        if (filtro.estado() != null && !"TODAS".equals(filtro.estado())) {
            if (!List.of(MesaAyuda.ABIERTA, MesaAyuda.PENDIENTE, MesaAyuda.RESUELTA).contains(filtro.estado())) {
                throw ErrorNegocio.validacion("estado", "El estado es ABIERTA, PENDIENTE, RESUELTA o TODAS");
            }
            sql.append(" AND c.estado = :estado");
            p.put("estado", filtro.estado());
        } else if (filtro.estado() == null && filtro.cambiosDesde() == null) {
            sql.append(" AND c.estado <> 'RESUELTA'");
        }
        if (filtro.canal() != null) {
            sql.append(" AND ca.tipo = :canal");
            p.put("canal", filtro.canal());
        }
        if (Boolean.TRUE.equals(filtro.sinAsignar())) {
            sql.append(" AND c.asignado_a IS NULL");
        } else if (filtro.asignadoA() != null) {
            sql.append(" AND c.asignado_a = :asignado");
            p.put("asignado", filtro.asignadoA());
        }
        if (filtro.etiquetaId() != null) {
            sql.append(" AND EXISTS (SELECT 1 FROM conversacion_etiqueta ce WHERE ce.conversacion_id = c.id "
                    + "AND ce.etiqueta_id = :etiqueta)");
            p.put("etiqueta", filtro.etiquetaId());
        }
        if (filtro.texto() != null && !filtro.texto().isBlank()) {
            sql.append(" AND (lower(ct.nombre) LIKE :q OR ct.telefono LIKE :q OR lower(coalesce(c.pedido_ref, '')) "
                    + "LIKE :q OR EXISTS (SELECT 1 FROM mensaje_atencion m WHERE m.conversacion_id = c.id "
                    + "AND lower(m.texto) LIKE :q))");
            p.put("q", "%" + filtro.texto().trim().toLowerCase(Locale.ROOT).replace("%", "\\%").replace("_", "\\_")
                    + "%");
        }
        if (filtro.cambiosDesde() != null) {
            sql.append(" AND c.actualizado_en > :desde");
            p.put("desde", filtro.cambiosDesde());
        }
        sql.append(" ORDER BY CASE WHEN c.estado = 'ABIERTA' THEN 0 ELSE 1 END, "
                + "CASE WHEN c.estado = 'ABIERTA' THEN c.ultimo_entrante_en END ASC NULLS LAST, c.actualizado_en DESC "
                + "LIMIT " + LIMITE);
        Query q = em.createNativeQuery(sql.toString(), UUID.class);
        p.forEach(q::setParameter);
        @SuppressWarnings("unchecked")
        List<UUID> ids = q.getResultList();
        Map<UUID, Conversacion> porId = conversaciones.findAllById(ids).stream()
                .collect(Collectors.toMap(c -> c.id, Function.identity()));
        List<Conversacion> orden = ids.stream().map(porId::get).toList();
        int minutos = em.createQuery("select c.minutosEspera from MAConfig c", Integer.class).getResultStream()
                .findFirst().orElse(30);
        return new Bandeja(resumenes(orden), hasta, minutos);
    }

    @Transactional(readOnly = true)
    public ConversacionDetalle detalle(UUID id) {
        Conversacion c = visible(id);
        Map<UUID, String> nombres = nombres();
        List<Mensaje> ms = mensajes.findByConversacionIdOrderBySecuenciaAsc(c.id);
        Map<UUID, List<Adjunto>> adj = adjuntos.findByMensajeIdIn(ms.stream().map(m -> m.id).toList()).stream()
                .collect(Collectors.groupingBy(a -> a.mensajeId));
        List<MensajeVista> mv = ms.stream().map(m -> mensaje(m, adj.getOrDefault(m.id, List.of()), nombres)).toList();
        List<EventoVista> ev = eventos.findByConversacionIdOrderByCreadoEnAsc(c.id).stream()
                .map(e -> new EventoVista(e.tipo, e.detalle, e.usuarioId,
                        e.usuarioId == null ? null : nombres.get(e.usuarioId), e.creadoEn)).toList();
        List<TicketBreve> tk = em.createQuery("select t from MATicket t where t.conversacionId = ?1 order by t.creadoEn",
                        MesaAyuda.Ticket.class).setParameter(1, c.id).getResultList().stream()
                .filter(TicketsServicio::visible)
                .map(t -> new TicketBreve(t.id, TicketsServicio.numero(t.numero), t.asunto, t.estado, t.prioridad))
                .toList();
        return new ConversacionDetalle(resumenes(List.of(c)).get(0), mv, ev, tk, c.primeraRespuestaEn, c.resueltaEn,
                c.cierreAutomatico);
    }

    // ---------- Asignación y estado ----------

    /**
     * Sin usuario (o con el propio) toma la conversación: 409 {@code CONVERSACION_ASIGNADA} si ya es de otro. Con otro
     * usuario la asigna o reasigna, y exige {@code MESA_AYUDA:SUPERVISAR}.
     */
    @Transactional
    public ConversacionDetalle asignar(UUID id, UUID usuarioId) {
        UUID yo = UsuarioActual.requerido();
        Conversacion previa = conversaciones.findById(id)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No existe la conversación " + id));
        if (usuarioId == null || usuarioId.equals(yo)) {
            if (yo.equals(previa.asignadoA)) return detalle(id);
            if (previa.asignadoA != null && !Permisos.supervisa()) throw asignada();
            if (previa.asignadoA == null) {
                if (conversaciones.tomar(id, yo, OffsetDateTime.now()) == 0) throw asignada();
                atencion.evento(id, "ASIGNACION", "Tomada por " + nombre(yo), yo);
                return detalle(id);
            }
            usuarioId = yo;
        } else if (!Permisos.supervisa()) {
            throw ErrorNegocio.accesoDenegado("PERMISO_DENEGADO",
                    "Asignar una conversación a otro usuario requiere MESA_AYUDA:SUPERVISAR");
        }
        UUID destino = usuarioId;
        boolean atiende = usuarios.activos().stream().anyMatch(u -> u.id().equals(destino)
                && (u.permisos().contains(Permisos.ATENDER) || u.permisos().contains(Permisos.SUPERVISAR)));
        if (!atiende) {
            throw ErrorNegocio.validacion("usuarioId", "El usuario no atiende en la mesa de ayuda");
        }
        Conversacion c = conversaciones.paraActualizar(id).orElseThrow();
        if (destino.equals(c.asignadoA)) return detalle(id);
        String detalle = (c.asignadoA == null ? "Asignada a " : "Reasignada de " + nombre(c.asignadoA) + " a ")
                + nombre(destino);
        c.asignadoA = destino;
        c.actualizadoEn = OffsetDateTime.now();
        conversaciones.save(c);
        atencion.evento(id, "ASIGNACION", detalle, yo);
        return detalle(id);
    }

    /** Cambia el estado: ABIERTA, PENDIENTE o RESUELTA. Una conversación resuelta ya no cambia (409). */
    @Transactional
    public ConversacionDetalle cambiarEstado(UUID id, String estado) {
        if (estado == null || !List.of(MesaAyuda.ABIERTA, MesaAyuda.PENDIENTE, MesaAyuda.RESUELTA).contains(estado)) {
            throw ErrorNegocio.validacion("estado", "El estado es ABIERTA, PENDIENTE o RESUELTA");
        }
        Conversacion c = paraOperar(id, false);
        if (MesaAyuda.RESUELTA.equals(c.estado)) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "CONVERSACION_RESUELTA",
                    "La conversación está resuelta: un mensaje nuevo del cliente abre otra");
        }
        if (estado.equals(c.estado)) return detalle(id);
        OffsetDateTime ahora = OffsetDateTime.now();
        String anterior = c.estado;
        c.estado = estado;
        c.pendienteDesde = MesaAyuda.PENDIENTE.equals(estado) ? ahora : null;
        if (MesaAyuda.RESUELTA.equals(estado)) {
            c.resueltaEn = ahora;
            c.resueltaPor = UsuarioActual.requerido();
        }
        c.actualizadoEn = ahora;
        conversaciones.save(c);
        atencion.evento(id, "ESTADO", anterior + " → " + estado, UsuarioActual.requerido());
        return detalle(id);
    }

    // ---------- Mensajes ----------

    /** Responde con texto, una respuesta rápida o una plantilla de WhatsApp. */
    @Transactional
    public MensajeVista responder(UUID id, Respuesta r) {
        if (r == null) throw ErrorNegocio.validacion("texto", "Indique la respuesta");
        int opciones = (r.texto() != null ? 1 : 0) + (r.respuestaRapida() != null ? 1 : 0)
                + (r.plantilla() != null ? 1 : 0);
        if (opciones != 1) {
            throw ErrorNegocio.validacion("texto", "Responda con texto, con una respuesta rápida o con una plantilla");
        }
        Conversacion c = paraOperar(id, true);
        noResuelta(c);
        Canal canal = canalActivo(c);
        UUID yo = UsuarioActual.requerido();
        Mensaje m;
        if (r.plantilla() != null) {
            if (!MesaAyuda.WHATSAPP.equals(canal.tipo)) {
                throw ErrorNegocio.validacion("plantilla", "Las plantillas son solo de WhatsApp");
            }
            String idioma = r.idioma() == null || r.idioma().isBlank() ? "es" : r.idioma().trim();
            Plantilla pl = plantillas.findByNombreAndIdioma(r.plantilla().trim(), idioma).filter(x -> x.activa)
                    .orElseThrow(() -> ErrorNegocio.validacion("plantilla",
                            "La plantilla " + r.plantilla() + " (" + idioma + ") no está registrada"));
            List<String> ps = r.parametros() == null ? List.of() : r.parametros();
            if (ps.size() != pl.parametros || ps.stream().anyMatch(x -> x == null || x.isBlank())) {
                throw ErrorNegocio.validacion("parametros", "La plantilla " + pl.nombre + " lleva " + pl.parametros
                        + " parámetros con valor");
            }
            m = atencion.saliente(c, canal, MesaAyuda.PLANTILLA, null, pl.nombre + "|" + pl.idioma, ps, yo, false);
        } else {
            String texto = r.texto() != null ? r.texto() : rapida(r.respuestaRapida(), c);
            if (texto.isBlank() || texto.length() > MAX_TEXTO) {
                throw ErrorNegocio.validacion("texto", "El texto tiene de 1 a " + MAX_TEXTO + " caracteres");
            }
            ventana(c, canal);
            m = atencion.saliente(c, canal, MesaAyuda.TEXTO, texto, null, null, yo, false);
        }
        conversaciones.save(c);
        return mensaje(m, List.of(), nombres());
    }

    /** Responde con un adjunto: imagen JPEG o PNG hasta 5 MB, o PDF hasta 10 MB. */
    @Transactional
    public MensajeVista responderAdjunto(UUID id, byte[] contenido, String nombre, String leyenda) {
        Conversacion c = paraOperar(id, true);
        noResuelta(c);
        Canal canal = canalActivo(c);
        ventana(c, canal);
        if (leyenda != null && leyenda.length() > 1024) {
            throw ErrorNegocio.validacion("leyenda", "La leyenda tiene hasta 1024 caracteres");
        }
        Adjuntos.Archivo a = archivos.saliente(contenido);
        Mensaje m = atencion.saliente(c, canal, a.tipoMensaje(), leyenda == null || leyenda.isBlank() ? null
                : leyenda.trim(), null, null, UsuarioActual.requerido(), false);
        Adjunto adj = new Adjunto();
        adj.mensajeId = m.id;
        adj.ruta = a.ruta();
        adj.tipo = a.tipo();
        adj.nombre = nombre == null || nombre.isBlank() ? null : nombreArchivo(nombre);
        adj.tamano = a.tamano();
        adj.sha256 = a.sha256();
        adj.estado = MesaAyuda.A_DESCARGADO;
        adjuntos.saveAndFlush(adj);
        conversaciones.save(c);
        return mensaje(m, List.of(adj), nombres());
    }

    /** Vuelve a enviar un mensaje FALLIDO. */
    @Transactional
    public MensajeVista reintentar(UUID id, UUID mensajeId) {
        Conversacion c = paraOperar(id, false);
        Mensaje m = mensajes.findById(mensajeId).filter(x -> x.conversacionId.equals(c.id))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No existe el mensaje " + mensajeId));
        if (!MesaAyuda.M_FALLIDO.equals(m.estado)) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "MENSAJE_NO_FALLIDO", "Solo se reintenta un mensaje fallido");
        }
        canalActivo(c);
        m.estado = MesaAyuda.M_PENDIENTE;
        m.error = null;
        m.actualizadoEn = OffsetDateTime.now();
        mensajes.save(m);
        c.actualizadoEn = m.actualizadoEn;
        conversaciones.save(c);
        atencion.reencolar(m);
        return mensaje(m, adjuntos.findByMensajeIdIn(List.of(m.id)), nombres());
    }

    /** Nota interna: nunca se envía al cliente. */
    @Transactional
    public MensajeVista nota(UUID id, String texto) {
        if (texto == null || texto.isBlank() || texto.length() > MAX_TEXTO) {
            throw ErrorNegocio.validacion("texto", "La nota tiene de 1 a " + MAX_TEXTO + " caracteres");
        }
        Conversacion c = paraOperar(id, false);
        Mensaje m = new Mensaje();
        m.conversacionId = c.id;
        m.canalId = c.canalId;
        m.direccion = MesaAyuda.NOTA;
        m.texto = texto.trim();
        m.usuarioId = UsuarioActual.requerido();
        m = mensajes.saveAndFlush(m);
        c.actualizadoEn = OffsetDateTime.now();
        conversaciones.save(c);
        return mensaje(m, List.of(), nombres());
    }

    @Transactional
    public ConversacionDetalle etiquetar(UUID id, UUID etiquetaId, boolean poner) {
        Conversacion c = paraOperar(id, false);
        Etiqueta e = etiquetas.findById(etiquetaId)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No existe la etiqueta " + etiquetaId));
        ConversacionEtiquetaId clave = new ConversacionEtiquetaId(c.id, e.id);
        boolean tiene = etiquetadas.existsById(clave);
        if (poner && !tiene) {
            if (!e.activa) throw ErrorNegocio.validacion("etiquetaId", "La etiqueta está inactiva");
            etiquetadas.save(new ConversacionEtiqueta(c.id, e.id));
            atencion.evento(c.id, "ETIQUETA", "+ " + e.nombre, UsuarioActual.requerido());
        } else if (!poner && tiene) {
            etiquetadas.deleteById(clave);
            atencion.evento(c.id, "ETIQUETA", "− " + e.nombre, UsuarioActual.requerido());
        } else {
            return detalle(id);
        }
        c.actualizadoEn = OffsetDateTime.now();
        conversaciones.save(c);
        return detalle(id);
    }

    /** Contenido de un adjunto para los usuarios de la mesa de ayuda. */
    @Transactional(readOnly = true)
    public Adjuntos.Archivo adjunto(UUID adjuntoId) {
        Adjunto a = adjuntos.findById(adjuntoId).filter(x -> x.ruta != null && MesaAyuda.A_DESCARGADO.equals(x.estado))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No existe el adjunto " + adjuntoId));
        Mensaje m = mensajes.findById(a.mensajeId).orElseThrow();
        visible(m.conversacionId);
        return new Adjuntos.Archivo(a.ruta, a.tipo, a.tamano == null ? 0 : a.tamano, a.sha256, null);
    }

    public byte[] contenido(Adjuntos.Archivo a) {
        byte[] b = archivos.abrir(a.ruta());
        if (b == null) throw ErrorNegocio.noEncontrado("El archivo del adjunto ya no existe");
        return b;
    }

    // ---------- Internos ----------

    private Conversacion visible(UUID id) {
        Conversacion c = conversaciones.findById(id)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No existe la conversación " + id));
        if (!Permisos.supervisa() && c.asignadoA != null && !c.asignadoA.equals(UsuarioActual.requerido())) {
            throw ErrorNegocio.accesoDenegado("CONVERSACION_DE_OTRO_USUARIO",
                    "La conversación está asignada a otro usuario");
        }
        return c;
    }

    /** Bloquea la conversación para operar; si {@code tomar} y está sin asignar, la toma primero. */
    private Conversacion paraOperar(UUID id, boolean tomar) {
        UUID yo = UsuarioActual.requerido();
        Conversacion previa = conversaciones.findById(id)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No existe la conversación " + id));
        if (tomar && previa.asignadoA == null && !MesaAyuda.RESUELTA.equals(previa.estado)) {
            if (conversaciones.tomar(id, yo, OffsetDateTime.now()) == 1) {
                atencion.evento(id, "ASIGNACION", "Tomada por " + nombre(yo) + " al responder", yo);
            }
        }
        Conversacion c = conversaciones.paraActualizar(id).orElseThrow();
        if (!Permisos.supervisa() && c.asignadoA != null && !c.asignadoA.equals(yo)) {
            if (tomar && previa.asignadoA == null) throw asignada();
            throw ErrorNegocio.accesoDenegado("CONVERSACION_DE_OTRO_USUARIO",
                    "La conversación está asignada a otro usuario");
        }
        return c;
    }

    private static void noResuelta(Conversacion c) {
        if (MesaAyuda.RESUELTA.equals(c.estado)) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "CONVERSACION_RESUELTA",
                    "La conversación está resuelta: responda en la conversación nueva del cliente");
        }
    }

    private Canal canalActivo(Conversacion c) {
        Canal canal = canales.findById(c.canalId).orElseThrow();
        if (!canal.activo || canal.eliminado) {
            throw ErrorNegocio.regla("CANAL_INACTIVO", "El canal " + canal.nombre + " está desactivado");
        }
        return canal;
    }

    private static void ventana(Conversacion c, Canal canal) {
        if (MesaAyuda.WHATSAPP.equals(canal.tipo)
                && (c.ventanaHasta == null || !c.ventanaHasta.isAfter(OffsetDateTime.now()))) {
            throw ErrorNegocio.regla("VENTANA_CERRADA", "Pasaron más de 24 horas desde el último mensaje del cliente: "
                    + "solo se puede responder con una plantilla aprobada").con("ventanaHasta", c.ventanaHasta);
        }
    }

    /** Texto de la respuesta rápida con sus variables reemplazadas; 422 VARIABLE_SIN_VALOR si falta una. */
    private String rapida(String atajo, Conversacion c) {
        String a = atajo.trim().startsWith("/") ? atajo.trim() : "/" + atajo.trim();
        RespuestaRapida r = respuestas.findByAtajoIgnoreCase(a).filter(x -> x.activa)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No existe la respuesta rápida " + a));
        Contacto contacto = contactos.findById(c.contactoId).orElseThrow();
        Map<String, String> valores = new HashMap<>();
        valores.put("nombre", contacto.anonimizado ? null : contacto.nombre);
        valores.put("tienda", empresa.datos().razonSocial());
        valores.put("pedido", c.pedidoRef);
        Matcher m = ConfiguracionAtencion.VARIABLE.matcher(r.texto);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String v = valores.get(m.group(1));
            if (v == null || v.isBlank()) {
                throw ErrorNegocio.regla("VARIABLE_SIN_VALOR", "La conversación no tiene valor para {" + m.group(1)
                        + "}").con("variable", m.group(1));
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(v));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static String nombreArchivo(String nombre) {
        String n = nombre.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
        return n.length() <= 200 ? n : n.substring(n.length() - 200);
    }

    private static ErrorNegocio asignada() {
        return new ErrorNegocio(HttpStatus.CONFLICT, "CONVERSACION_ASIGNADA",
                "La conversación ya está asignada a otro usuario");
    }

    private Map<UUID, String> nombres() {
        Map<UUID, String> m = new HashMap<>();
        usuarios.activos().forEach(u -> m.put(u.id(), u.nombre()));
        return m;
    }

    private String nombre(UUID id) {
        return nombres().getOrDefault(id, String.valueOf(id));
    }

    List<ConversacionResumen> resumenes(List<Conversacion> lista) {
        if (lista.isEmpty()) return List.of();
        List<UUID> ids = lista.stream().map(c -> c.id).toList();
        Map<UUID, Contacto> cts = contactos.findAllById(lista.stream().map(c -> c.contactoId).distinct().toList())
                .stream().collect(Collectors.toMap(c -> c.id, Function.identity()));
        Map<UUID, Canal> cas = canales.findAll().stream().collect(Collectors.toMap(c -> c.id, Function.identity()));
        Map<UUID, String> etq = etiquetas.findAll().stream().collect(Collectors.toMap(e -> e.id, e -> e.nombre));
        Map<UUID, List<String>> porConv = new HashMap<>();
        etiquetadas.findByConversacionIdIn(ids).forEach(ce -> porConv.computeIfAbsent(ce.conversacionId,
                k -> new ArrayList<>()).add(etq.get(ce.etiquetaId)));
        Map<UUID, UltimoMensaje> ultimos = new LinkedHashMap<>();
        @SuppressWarnings("unchecked")
        List<Object[]> filas = em.createNativeQuery("SELECT DISTINCT ON (conversacion_id) conversacion_id, direccion, "
                        + "tipo, texto, creado_en FROM mensaje_atencion WHERE conversacion_id IN (:ids) "
                        + "AND direccion <> 'NOTA' ORDER BY conversacion_id, secuencia DESC")
                .setParameter("ids", ids).getResultList();
        for (Object[] f : filas) {
            String texto = (String) f[3];
            ultimos.put((UUID) f[0], new UltimoMensaje((String) f[1], (String) f[2],
                    texto == null ? null : texto.length() <= 120 ? texto : texto.substring(0, 120) + "…",
                    fecha(f[4])));
        }
        Map<UUID, String> nombres = nombres();
        OffsetDateTime ahora = OffsetDateTime.now();
        List<ConversacionResumen> r = new ArrayList<>();
        for (Conversacion c : lista) {
            Contacto ct = cts.get(c.contactoId);
            Canal ca = cas.get(c.canalId);
            boolean ventana = !MesaAyuda.WHATSAPP.equals(ca.tipo)
                    || c.ventanaHasta != null && c.ventanaHasta.isAfter(ahora);
            r.add(new ConversacionResumen(c.id, c.estado, ca.tipo, new ContactoResumen(ct.id, ct.nombre, ct.telefono,
                    ct.clienteId, ct.anonimizado, ct.telefonoDeclarado), c.asignadoA, c.asignadoA == null ? null : nombres.get(c.asignadoA),
                    ultimos.get(c.id), c.ultimoEntranteEn, c.ventanaHasta, ventana, c.pedidoRef,
                    porConv.getOrDefault(c.id, List.of()), c.fueraDeHorario, c.primerMensajeEn, c.actualizadoEn));
        }
        return r;
    }

    static OffsetDateTime fecha(Object o) {
        if (o instanceof OffsetDateTime odt) return odt;
        if (o instanceof java.time.Instant i) return i.atOffset(java.time.ZoneOffset.UTC);
        if (o instanceof java.sql.Timestamp t) return t.toInstant().atOffset(java.time.ZoneOffset.UTC);
        return null;
    }

    private MensajeVista mensaje(Mensaje m, List<Adjunto> adj, Map<UUID, String> nombres) {
        String plantilla = m.plantilla == null ? null : m.plantilla.split("\\|", 2)[0];
        return new MensajeVista(m.id, m.secuencia == null ? 0 : m.secuencia, m.direccion, m.tipo, m.texto, plantilla,
                m.parametros, m.estado, m.error, m.usuarioId, m.usuarioId == null ? null : nombres.get(m.usuarioId),
                m.automatico, m.creadoEn, adj.stream().map(a -> new AdjuntoVista(a.id, a.tipo, a.nombre, a.tamano,
                a.estado, a.error)).toList());
    }

    Optional<Conversacion> buscar(UUID id) {
        return conversaciones.findById(id);
    }
}
