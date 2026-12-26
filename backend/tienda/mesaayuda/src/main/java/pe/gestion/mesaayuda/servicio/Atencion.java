package pe.gestion.mesaayuda.servicio;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.PedidosWebConsulta;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.mesaayuda.canales.CanalMensajeria;
import pe.gestion.mesaayuda.datos.MesaAyuda;
import pe.gestion.mesaayuda.datos.MesaAyuda.Adjunto;
import pe.gestion.mesaayuda.datos.MesaAyuda.Canal;
import pe.gestion.mesaayuda.datos.MesaAyuda.Config;
import pe.gestion.mesaayuda.datos.MesaAyuda.Contacto;
import pe.gestion.mesaayuda.datos.MesaAyuda.Conversacion;
import pe.gestion.mesaayuda.datos.MesaAyuda.ConversacionEvento;
import pe.gestion.mesaayuda.datos.MesaAyuda.Mensaje;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.AdjuntoRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.ContactoRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.ConversacionEventoRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.ConversacionRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.MensajeRepositorio;
import pe.gestion.ventas.VentasApi;

/**
 * Núcleo de la atención, común a todos los canales:
 * <ul>
 *   <li>registra los mensajes entrantes en la conversación viva del contacto (o en una nueva), sin duplicarlos;</li>
 *   <li>envía los mensajes automáticos de bienvenida y fuera de horario;</li>
 *   <li>vincula la conversación con el pedido web mencionado;</li>
 *   <li>crea los mensajes salientes, que se envían después del commit, y aplica sus estados de entrega.</li>
 * </ul>
 */
@Service
public class Atencion {

    private static final Logger LOG = LoggerFactory.getLogger(Atencion.class);
    static final Pattern PEDIDO = Pattern.compile("(?i)\\bWEB-\\d{6}\\b");

    /** Un saliente por enviar después del commit. */
    public record MensajePorEnviar(UUID empresaId, UUID mensajeId) {}

    /** Un adjunto entrante por descargar después del commit. */
    public record AdjuntoPorDescargar(UUID empresaId, UUID adjuntoId) {}

    /** Datos de un adjunto entrante: el id del proveedor, su tipo declarado y su nombre. */
    public record Media(String mediaId, String mime, String nombre) {}

    private final ContactoRepositorio contactos;
    private final ConversacionRepositorio conversaciones;
    private final MensajeRepositorio mensajes;
    private final AdjuntoRepositorio adjuntos;
    private final ConversacionEventoRepositorio eventos;
    private final ConfiguracionAtencion configuracion;
    private final ObjectProvider<PedidosWebConsulta> pedidosWeb;
    private final VentasApi ventas;
    private final TicketsServicio tickets;
    private final ApplicationEventPublisher publicador;

    Atencion(ContactoRepositorio contactos, ConversacionRepositorio conversaciones, MensajeRepositorio mensajes,
             AdjuntoRepositorio adjuntos, ConversacionEventoRepositorio eventos, ConfiguracionAtencion configuracion,
             ObjectProvider<PedidosWebConsulta> pedidosWeb, VentasApi ventas, TicketsServicio tickets,
             ApplicationEventPublisher publicador) {
        this.contactos = contactos;
        this.conversaciones = conversaciones;
        this.mensajes = mensajes;
        this.adjuntos = adjuntos;
        this.eventos = eventos;
        this.configuracion = configuracion;
        this.pedidosWeb = pedidosWeb;
        this.ventas = ventas;
        this.tickets = tickets;
        this.publicador = publicador;
    }

    // ---------- Entrantes ----------

    /** Registra un mensaje de WhatsApp; un mensaje repetido (mismo id externo) se ignora. */
    @Transactional
    public Optional<Mensaje> registrarWhatsApp(Canal canal, CanalMensajeria.Entrante e) {
        if (e.idExterno() != null && mensajes.findByCanalIdAndIdExterno(canal.id, e.idExterno()).isPresent()) {
            return Optional.empty();
        }
        String telefono = Telefonos.normalizar(e.telefono());
        if (telefono == null) {
            LOG.info("Mensaje de WhatsApp con un remitente sin teléfono válido: se ignora");
            return Optional.empty();
        }
        Optional<Contacto> existente = contactos.findByTelefono(telefono);
        Contacto contacto = existente.orElseGet(() -> nuevoContacto(e.nombre(), telefono));
        Media media = e.mediaId() == null ? null : new Media(e.mediaId(), e.mime(), e.nombreArchivo());
        return Optional.of(entrante(contacto, existente.isEmpty(), canal, e.tipo(), e.texto(), e.idExterno(),
                e.momento(), media, null));
    }

    /**
     * Contacto propio de un chat web: el teléfono que escribió el visitante queda sin verificar, sin vínculo con un
     * cliente y sin identificar al contacto (cambio proteger-reversion-chat-y-avisos).
     */
    public Contacto contactoDeChat(String nombre, String telefonoDeclarado) {
        Contacto c = new Contacto();
        c.nombre = nombre(nombre, "Visitante");
        c.telefonoDeclarado = telefonoDeclarado;
        return contactos.saveAndFlush(c);
    }

    private static String nombre(String nombre, String siFalta) {
        return nombre == null || nombre.isBlank() ? siFalta
                : (nombre.trim().length() > 120 ? nombre.trim().substring(0, 120) : nombre.trim());
    }

    /** Contacto nuevo con su teléfono, vinculado al cliente de ventas si hay exactamente uno con ese teléfono. */
    public Contacto nuevoContacto(String nombre, String telefono) {
        Contacto c = new Contacto();
        c.nombre = nombre(nombre, telefono == null ? "Visitante" : telefono);
        c.telefono = telefono;
        if (telefono != null) {
            List<VentasApi.ClienteContacto> clientes = ventas.clientesPorTelefono(telefono);
            if (clientes.size() == 1) {
                c.clienteId = clientes.get(0).id();
            }
        }
        return contactos.saveAndFlush(c);
    }

    /**
     * Registra un mensaje entrante en la conversación viva del contacto en el canal, o en una nueva. Si se da
     * {@code conversacion}, usa esa (chat web). Envía los automáticos y vincula el pedido mencionado.
     */
    Mensaje entrante(Contacto contacto, boolean contactoNuevo, Canal canal, String tipo, String texto,
                     String idExterno, OffsetDateTime momento, Media media, Conversacion conversacion) {
        OffsetDateTime ahora = OffsetDateTime.now();
        Conversacion conv = conversacion != null ? conversacion : conversacionPara(contacto, canal, momento);
        if (MesaAyuda.PENDIENTE.equals(conv.estado)) {
            conv.estado = MesaAyuda.ABIERTA;
            conv.pendienteDesde = null;
            evento(conv.id, "ESTADO", "PENDIENTE → ABIERTA: mensaje del cliente", null);
        }
        if (conv.ultimoEntranteEn == null || momento.isAfter(conv.ultimoEntranteEn)) {
            conv.ultimoEntranteEn = momento;
            if (MesaAyuda.WHATSAPP.equals(canal.tipo)) {
                conv.ventanaHasta = momento.plusHours(24);
            }
        }
        conv.ultimaActividad = ahora;
        conv.actualizadoEn = ahora;

        Mensaje m = new Mensaje();
        m.conversacionId = conv.id;
        m.canalId = canal.id;
        m.direccion = MesaAyuda.ENTRANTE;
        m.tipo = tipo;
        m.texto = texto;
        m.idExterno = idExterno;
        m.creadoEn = momento;
        m.actualizadoEn = ahora;
        m = mensajes.saveAndFlush(m);
        if (media != null) {
            Adjunto a = new Adjunto();
            a.mensajeId = m.id;
            a.mediaId = media.mediaId();
            a.tipo = media.mime();
            a.nombre = media.nombre();
            a.estado = MesaAyuda.A_PENDIENTE;
            adjuntos.save(a);
            publicador.publishEvent(new AdjuntoPorDescargar(ContextoEmpresa.requerida(), a.id));
        }
        vincularPedido(conv, texto);
        automaticos(conv, canal, contactoNuevo, momento);
        conversaciones.save(conv);
        return m;
    }

    private Conversacion conversacionPara(Contacto contacto, Canal canal, OffsetDateTime momento) {
        Optional<Conversacion> viva = conversaciones.viva(contacto.id, canal.id)
                .flatMap(c -> conversaciones.paraActualizar(c.id));
        if (viva.isPresent()) {
            return viva.get();
        }
        Conversacion c = new Conversacion();
        c.contactoId = contacto.id;
        c.canalId = canal.id;
        c.primerMensajeEn = momento;
        c.fueraDeHorario = !configuracion.abierto(momento);
        c = conversaciones.saveAndFlush(c);
        evento(c.id, "CREADA", "Conversación nueva por " + canal.tipo, null);
        return c;
    }

    private void vincularPedido(Conversacion conv, String texto) {
        if (texto == null) return;
        PedidosWebConsulta consulta = pedidosWeb.getIfAvailable();
        if (consulta == null) return;
        Matcher m = PEDIDO.matcher(texto);
        while (m.find()) {
            Optional<PedidosWebConsulta.PedidoResumen> p = consulta.porNumero(m.group().toUpperCase());
            if (p.isPresent()) {
                if (!p.get().numero().equals(conv.pedidoRef)) {
                    conv.pedidoRef = p.get().numero();
                    evento(conv.id, "PEDIDO_VINCULADO", p.get().numero(), null);
                }
                return;
            }
        }
    }

    /** Bienvenida al primer mensaje de un contacto y aviso fuera de horario (uno cada 12 horas por conversación). */
    private void automaticos(Conversacion conv, Canal canal, boolean contactoNuevo, OffsetDateTime momento) {
        if (MesaAyuda.WHATSAPP.equals(canal.tipo)
                && (conv.ventanaHasta == null || !conv.ventanaHasta.isAfter(OffsetDateTime.now()))) {
            return;
        }
        Config cfg = configuracion.actual();
        if (contactoNuevo && cfg.mensajeBienvenida != null) {
            saliente(conv, canal, MesaAyuda.TEXTO, cfg.mensajeBienvenida, null, null, null, true);
            evento(conv.id, "AUTOMATICO", "Mensaje de bienvenida", null);
        }
        if (cfg.mensajeFuera != null && !configuracion.abierto(momento)
                && (conv.fueraHorarioEnviadoEn == null || conv.fueraHorarioEnviadoEn.isBefore(momento.minusHours(12)))) {
            conv.fueraHorarioEnviadoEn = momento;
            saliente(conv, canal, MesaAyuda.TEXTO, cfg.mensajeFuera, null, null, null, true);
            evento(conv.id, "AUTOMATICO", "Mensaje fuera de horario", null);
        }
    }

    // ---------- Salientes ----------

    /**
     * Crea un mensaje saliente. En WhatsApp queda PENDIENTE y se envía después del commit; en el chat web queda
     * ENTREGADO. Una respuesta de una persona (no automática) marca la primera respuesta, pasa la conversación a
     * PENDIENTE y cuenta como primera respuesta de sus tickets.
     */
    Mensaje saliente(Conversacion conv, Canal canal, String tipo, String texto, String plantilla, List<String> parametros,
                     UUID usuarioId, boolean automatico) {
        OffsetDateTime ahora = OffsetDateTime.now();
        Mensaje m = new Mensaje();
        m.conversacionId = conv.id;
        m.canalId = canal.id;
        m.direccion = MesaAyuda.SALIENTE;
        m.tipo = tipo;
        m.texto = texto;
        m.plantilla = plantilla;
        m.parametros = parametros == null ? null : List.copyOf(parametros);
        m.usuarioId = usuarioId;
        m.automatico = automatico;
        boolean externo = MesaAyuda.WHATSAPP.equals(canal.tipo);
        m.estado = externo ? MesaAyuda.M_PENDIENTE : MesaAyuda.M_ENTREGADO;
        m = mensajes.saveAndFlush(m);
        if (!automatico) {
            if (conv.primeraRespuestaEn == null) {
                conv.primeraRespuestaEn = ahora;
                conv.primeraRespuestaPor = usuarioId;
            }
            if (MesaAyuda.ABIERTA.equals(conv.estado)) {
                conv.estado = MesaAyuda.PENDIENTE;
                conv.pendienteDesde = ahora;
            }
            tickets.respuestaEnConversacion(conv.id, ahora);
        }
        conv.ultimaActividad = ahora;
        conv.actualizadoEn = ahora;
        if (externo) {
            publicador.publishEvent(new MensajePorEnviar(ContextoEmpresa.requerida(), m.id));
        }
        return m;
    }

    /** Vuelve a encolar el envío de un mensaje (reintento de un FALLIDO). */
    void reencolar(Mensaje m) {
        publicador.publishEvent(new MensajePorEnviar(ContextoEmpresa.requerida(), m.id));
    }

    /** Aplica un estado de entrega sin retroceder: ENVIADO, ENTREGADO, LEIDO; FALLIDO registra el error. */
    @Transactional
    public void aplicarEstado(Canal canal, CanalMensajeria.EstadoEntrega e) {
        mensajes.findByCanalIdAndIdExterno(canal.id, e.idExterno()).ifPresent(m -> {
            if (MesaAyuda.orden(e.estado()) <= MesaAyuda.orden(m.estado)) {
                return;
            }
            m.estado = e.estado();
            if (MesaAyuda.M_FALLIDO.equals(e.estado())) {
                m.error = e.error() == null ? "WhatsApp no pudo entregar el mensaje" : e.error();
            }
            m.actualizadoEn = OffsetDateTime.now();
            mensajes.save(m);
            conversaciones.findById(m.conversacionId).ifPresent(c -> {
                c.actualizadoEn = OffsetDateTime.now();
                conversaciones.save(c);
            });
        });
    }

    void evento(UUID conversacionId, String tipo, String detalle, UUID usuarioId) {
        eventos.save(new ConversacionEvento(conversacionId, tipo, detalle, usuarioId));
    }
}
