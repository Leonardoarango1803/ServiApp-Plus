package pe.gestion.mesaayuda.servicio;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.AccesoModulo;
import pe.gestion.compartido.api.ChatAtencion;
import pe.gestion.compartido.archivos.Imagenes;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.mesaayuda.datos.MesaAyuda;
import pe.gestion.mesaayuda.datos.MesaAyuda.Canal;
import pe.gestion.mesaayuda.datos.MesaAyuda.Config;
import pe.gestion.mesaayuda.datos.MesaAyuda.Contacto;
import pe.gestion.mesaayuda.datos.MesaAyuda.Conversacion;
import pe.gestion.mesaayuda.datos.MesaAyuda.Mensaje;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.CanalRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.ContactoRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.ConversacionRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.MensajeRepositorio;

/**
 * Chat web de la tienda pública. El token de la conversación se entrega una sola vez y se guarda solo su hash; vence
 * después de 30 días sin actividad. El visitante ve sus mensajes y las respuestas de la tienda, nunca las notas
 * internas ni quién atendió. Las respuestas de la tienda quedan ENTREGADO y pasan a LEIDO cuando el visitante las
 * consulta.
 */
@Service
public class ChatAtencionServicio implements ChatAtencion {

    static final int MAX_TEXTO = 1000;
    /** Plazo para repetir el inicio con la misma clave: el de un reintento del cliente. */
    static final java.time.Duration PLAZO_REPETICION = java.time.Duration.ofMinutes(10);
    static final int DIAS_VIGENCIA = 30;
    static final int LIMITE = 100;
    public static final String VISITANTE = "VISITANTE";
    public static final String TIENDA = "TIENDA";

    private static final SecureRandom AZAR = new SecureRandom();

    private final CanalRepositorio canales;
    private final ContactoRepositorio contactos;
    private final ConversacionRepositorio conversaciones;
    private final MensajeRepositorio mensajes;
    private final ConfiguracionAtencion configuracion;
    private final AccesoModulo modulos;
    private final Atencion atencion;

    ChatAtencionServicio(CanalRepositorio canales, ContactoRepositorio contactos,
                         ConversacionRepositorio conversaciones, MensajeRepositorio mensajes,
                         ConfiguracionAtencion configuracion, AccesoModulo modulos, Atencion atencion) {
        this.canales = canales;
        this.contactos = contactos;
        this.conversaciones = conversaciones;
        this.mensajes = mensajes;
        this.configuracion = configuracion;
        this.modulos = modulos;
        this.atencion = atencion;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean disponible() {
        return modulos.activo(Modulos.MESA_AYUDA) && configuracion.actual().chatHabilitado
                && canales.findFirstByTipoAndActivoTrue(MesaAyuda.CHAT_WEB).isPresent();
    }

    @Override
    @Transactional(readOnly = true)
    public String saludo() {
        return configuracion.actual().chatSaludo;
    }

    @Override
    @Transactional
    public Inicio iniciar(String nombre, String telefono, String texto, String idempotencia, String ipHash) {
        Canal canal = canal();
        String n = nombre == null ? "" : nombre.trim();
        if (n.isEmpty() || n.length() > 120) {
            throw ErrorNegocio.validacion("nombre", "Escriba su nombre (hasta 120 caracteres)");
        }
        String t = texto(texto);
        String tel = null;
        if (telefono != null && !telefono.isBlank()) {
            tel = Telefonos.normalizar(telefono);
            if (tel == null) throw ErrorNegocio.validacion("telefono", "El teléfono no es válido");
        }
        String clave = idempotencia == null || idempotencia.isBlank() ? null : hash("idem:" + idempotencia.trim());
        String huella = huella(ipHash, n, tel, t);
        if (clave != null) {
            Optional<Conversacion> previa = conversaciones.findByIdempotencia(clave);
            if (previa.isPresent()) {
                // Solo el visitante que creó el chat, en el plazo de un reintento, recibe un token nuevo. Se revisa
                // antes que CHAT_TERMINADO para no decirle a un tercero si el chat de esa clave terminó.
                Conversacion p = previa.get();
                if (p.huellaInicio == null || !p.huellaInicio.equals(huella)
                        || p.creadoEn.isBefore(OffsetDateTime.now().minus(PLAZO_REPETICION))) {
                    throw ErrorNegocio.conflicto("La clave ya se usó en otro chat: inicie uno nuevo con otra clave");
                }
                return reemitir(p);
            }
        }
        Optional<Contacto> existente = tel == null ? Optional.empty() : contactos.findByTelefono(tel);
        Contacto contacto = existente.orElse(null);
        if (contacto == null) {
            contacto = atencion.nuevoContacto(n, tel);
        }
        // Un chat nuevo de un contacto que ya tenía uno abierto lo reemplaza: el token anterior queda sin valor y la
        // conversación anterior se resuelve, para que un tercero que conozca el teléfono no lea esa conversación.
        Optional<Conversacion> viva = conversaciones.viva(contacto.id, canal.id)
                .flatMap(c -> conversaciones.paraActualizar(c.id));
        OffsetDateTime ahora = OffsetDateTime.now();
        if (viva.isPresent()) {
            Conversacion anterior = viva.get();
            anterior.estado = MesaAyuda.RESUELTA;
            anterior.resueltaEn = ahora;
            anterior.cierreAutomatico = true;
            anterior.pendienteDesde = null;
            anterior.tokenChatHash = null;
            anterior.actualizadoEn = ahora;
            conversaciones.saveAndFlush(anterior);
            atencion.evento(anterior.id, "ESTADO", "Resuelta: el visitante inició un chat nuevo", null);
        }
        Conversacion conv = new Conversacion();
        conv.contactoId = contacto.id;
        conv.canalId = canal.id;
        conv.primerMensajeEn = ahora;
        conv.fueraDeHorario = !configuracion.abierto(ahora);
        conv.idempotencia = clave;
        conv.ipHash = ipHash;
        conv.huellaInicio = huella;
        String token = token();
        conv.tokenChatHash = hash(token);
        try {
            conv = conversaciones.saveAndFlush(conv);
        } catch (DataIntegrityViolationException e) {
            throw new ErrorNegocio(org.springframework.http.HttpStatus.CONFLICT, "CHAT_EN_CURSO",
                    "Ya se está iniciando este chat: reintente");
        }
        atencion.evento(conv.id, "CREADA", "Conversación nueva por CHAT_WEB", null);
        atencion.entrante(contacto, existente.isEmpty(), canal, MesaAyuda.TEXTO, t, null, ahora, null, conv);
        return new Inicio(conv.id, token, configuracion.actual().chatSaludo, visibles(conv, 0));
    }

    @Override
    @Transactional
    public MensajeChat enviar(String token, String texto) {
        String t = texto(texto);
        Conversacion conv = vigente(token, true);
        Canal canal = canal();
        Contacto contacto = contactos.findById(conv.contactoId).orElseThrow();
        OffsetDateTime ahora = OffsetDateTime.now();
        if (MesaAyuda.RESUELTA.equals(conv.estado)) {
            // El visitante vuelve a escribir en una conversación resuelta: se abre otra y el token pasa a ella.
            String hashToken = conv.tokenChatHash;
            conv.tokenChatHash = null;
            conversaciones.saveAndFlush(conv);
            Conversacion nueva = new Conversacion();
            nueva.contactoId = contacto.id;
            nueva.canalId = canal.id;
            nueva.primerMensajeEn = ahora;
            nueva.fueraDeHorario = !configuracion.abierto(ahora);
            nueva.ipHash = conv.ipHash;
            nueva.tokenChatHash = hashToken;
            try {
                conv = conversaciones.saveAndFlush(nueva);
            } catch (DataIntegrityViolationException e) {
                throw tokenInvalido();
            }
            atencion.evento(conv.id, "CREADA", "Conversación nueva por CHAT_WEB", null);
        }
        Mensaje m = atencion.entrante(contacto, false, canal, MesaAyuda.TEXTO, t, null, ahora, null, conv);
        return new MensajeChat(m.secuencia == null ? 0 : m.secuencia, VISITANTE, m.texto, m.creadoEn);
    }

    @Override
    @Transactional
    public Mensajes mensajes(String token, long despuesDe) {
        Conversacion conv = vigente(token, false);
        List<MensajeChat> lista = visibles(conv, Math.max(0, despuesDe));
        long ultima = lista.isEmpty() ? Math.max(0, despuesDe) : lista.get(lista.size() - 1).secuencia();
        conv.ultimaActividad = OffsetDateTime.now();
        conversaciones.save(conv);
        return new Mensajes(lista, ultima);
    }

    @Override
    @Transactional(readOnly = true)
    public UUID conversacion(String token) {
        return porToken(token).id;
    }

    /** Mensajes visibles después de la secuencia; las respuestas de la tienda vistas pasan a LEIDO. */
    private List<MensajeChat> visibles(Conversacion conv, long despuesDe) {
        List<Mensaje> ms = mensajes.visiblesDespuesDe(conv.id, despuesDe);
        if (ms.size() > LIMITE) ms = ms.subList(0, LIMITE);
        boolean leidos = false;
        OffsetDateTime ahora = OffsetDateTime.now();
        for (Mensaje m : ms) {
            if (MesaAyuda.SALIENTE.equals(m.direccion) && MesaAyuda.M_ENTREGADO.equals(m.estado)) {
                m.estado = MesaAyuda.M_LEIDO;
                m.actualizadoEn = ahora;
                mensajes.save(m);
                leidos = true;
            }
        }
        if (leidos) {
            conv.actualizadoEn = ahora;
        }
        return ms.stream().map(m -> new MensajeChat(m.secuencia, MesaAyuda.ENTRANTE.equals(m.direccion) ? VISITANTE
                : TIENDA, m.texto, m.creadoEn)).toList();
    }

    private Inicio reemitir(Conversacion conv) {
        Conversacion c = conversaciones.paraActualizar(conv.id).orElseThrow();
        if (MesaAyuda.RESUELTA.equals(c.estado) || c.tokenChatHash == null) {
            throw new ErrorNegocio(org.springframework.http.HttpStatus.CONFLICT, "CHAT_TERMINADO",
                    "El chat de esa solicitud ya terminó: inicie uno nuevo con otra clave");
        }
        String token = token();
        c.tokenChatHash = hash(token);
        c.ultimaActividad = OffsetDateTime.now();
        conversaciones.save(c);
        return new Inicio(c.id, token, configuracion.actual().chatSaludo, visibles(c, 0));
    }

    private Conversacion vigente(String token, boolean bloquear) {
        Conversacion c = porToken(token);
        if (bloquear) {
            c = conversaciones.paraActualizar(c.id).orElseThrow();
        }
        return c;
    }

    private Conversacion porToken(String token) {
        if (token == null || token.isBlank() || token.length() > 200) throw tokenInvalido();
        Conversacion c = conversaciones.findByTokenChatHash(hash(token.trim())).orElseThrow(
                ChatAtencionServicio::tokenInvalido);
        if (c.ultimaActividad.isBefore(OffsetDateTime.now().minusDays(DIAS_VIGENCIA))) {
            throw tokenInvalido();
        }
        Canal canal = canales.findById(c.canalId).orElseThrow();
        if (!MesaAyuda.CHAT_WEB.equals(canal.tipo)) throw tokenInvalido();
        return c;
    }

    private Canal canal() {
        Config cfg = configuracion.actual();
        if (!cfg.chatHabilitado || !modulos.activo(Modulos.MESA_AYUDA)) throw noDisponible();
        return canales.findFirstByTipoAndActivoTrue(MesaAyuda.CHAT_WEB).orElseThrow(ChatAtencionServicio::noDisponible);
    }

    private static String texto(String texto) {
        String t = texto == null ? "" : texto.trim();
        if (t.isEmpty() || t.length() > MAX_TEXTO) {
            throw ErrorNegocio.validacion("texto", "El mensaje tiene de 1 a " + MAX_TEXTO + " caracteres");
        }
        return t;
    }

    private static String token() {
        byte[] b = new byte[32];
        AZAR.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    /** Cada parte va con su largo delante, para que ningún texto pueda imitar el separador. */
    private static String huella(String ipHash, String nombre, String telefono, String texto) {
        StringBuilder b = new StringBuilder("inicio");
        for (String parte : new String[] {ipHash, nombre, telefono, texto}) {
            String v = parte == null ? "" : parte;
            b.append('|').append(v.length()).append(':').append(v);
        }
        return hash(b.toString());
    }

    static String hash(String valor) {
        return Imagenes.sha256(valor.getBytes(StandardCharsets.UTF_8));
    }

    private static ErrorNegocio tokenInvalido() {
        return new ErrorNegocio(org.springframework.http.HttpStatus.NOT_FOUND, "CHAT_NO_ENCONTRADO",
                "La conversación no existe o venció: inicie un chat nuevo");
    }

    static ErrorNegocio noDisponible() {
        return new ErrorNegocio(org.springframework.http.HttpStatus.NOT_FOUND, "CHAT_NO_DISPONIBLE",
                "El chat no está disponible en esta tienda");
    }
}
