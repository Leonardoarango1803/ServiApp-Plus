package pe.gestion.mesaayuda.servicio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import pe.gestion.compartido.api.AccesoModulo;
import pe.gestion.compartido.api.PedidosWebConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.mesaayuda.datos.MesaAyuda;
import pe.gestion.mesaayuda.datos.MesaAyuda.Adjunto;
import pe.gestion.mesaayuda.datos.MesaAyuda.Contacto;
import pe.gestion.mesaayuda.datos.MesaAyuda.Conversacion;
import pe.gestion.mesaayuda.datos.MesaAyuda.Mensaje;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.AdjuntoRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.ContactoRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.ConversacionRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.MensajeRepositorio;
import pe.gestion.ventas.VentasApi;

/**
 * Contactos de la mesa de ayuda: su ficha (conversaciones, tickets, ventas y saldo del cliente vinculado, pedidos web
 * de su teléfono), el vínculo manual con un cliente y la anonimización irreversible.
 */
@Service
public class ContactosServicio {

    public static final String ANONIMIZADO = "Contacto anonimizado";

    public record ConversacionBreve(UUID id, String estado, String canal, OffsetDateTime primerMensajeEn,
                                    OffsetDateTime resueltaEn, String pedidoRef) {}

    public record ClienteFicha(VentasApi.ClienteContacto cliente, BigDecimal saldo,
                               List<VentasApi.VentaResumen> ultimasVentas) {}

    public record Ficha(UUID id, String nombre, String telefono, boolean anonimizado, ClienteFicha cliente,
                        List<VentasApi.ClienteContacto> clientesSugeridos, List<ConversacionBreve> conversaciones,
                        List<TicketsServicio.TicketVista> tickets, List<PedidosWebConsulta.PedidoResumen> pedidos,
                        OffsetDateTime creadoEn, String telefonoSinVerificar, ContactoBreve mismoTelefono) {}

    /** Contacto con el teléfono verificado que un visitante del chat escribió: se sugiere, no se liga. */
    public record ContactoBreve(UUID id, String nombre) {}

    /** Vincular: {@code clienteId}; desvincular: {@code clienteId} nulo; crear: los datos del cliente nuevo. */
    public record VinculoCliente(UUID clienteId, String tipoDocumento, String numeroDocumento, String nombre) {}

    /** Archivos por borrar después del commit de una anonimización. */
    public record ArchivosPorBorrar(List<String> rutas) {}

    private final ContactoRepositorio contactos;
    private final ConversacionRepositorio conversaciones;
    private final MensajeRepositorio mensajes;
    private final AdjuntoRepositorio adjuntos;
    private final TicketsServicio tickets;
    private final VentasApi ventas;
    private final ObjectProvider<PedidosWebConsulta> pedidosWeb;
    private final AccesoModulo modulos;
    private final Atencion atencion;
    private final Adjuntos archivos;
    private final ApplicationEventPublisher publicador;
    private final pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.CanalRepositorio canales;

    ContactosServicio(ContactoRepositorio contactos, ConversacionRepositorio conversaciones,
                      MensajeRepositorio mensajes, AdjuntoRepositorio adjuntos, TicketsServicio tickets,
                      VentasApi ventas, ObjectProvider<PedidosWebConsulta> pedidosWeb, AccesoModulo modulos,
                      Atencion atencion, Adjuntos archivos, ApplicationEventPublisher publicador,
                      pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.CanalRepositorio canales) {
        this.contactos = contactos;
        this.conversaciones = conversaciones;
        this.mensajes = mensajes;
        this.adjuntos = adjuntos;
        this.tickets = tickets;
        this.ventas = ventas;
        this.pedidosWeb = pedidosWeb;
        this.modulos = modulos;
        this.atencion = atencion;
        this.archivos = archivos;
        this.publicador = publicador;
        this.canales = canales;
    }

    @Transactional(readOnly = true)
    public Ficha ficha(UUID id) {
        Contacto c = requerido(id);
        ClienteFicha cliente = null;
        if (c.clienteId != null) {
            cliente = ventas.resumenCliente(c.clienteId)
                    .map(r -> new ClienteFicha(r.cliente(), r.saldo(), r.ultimasVentas())).orElse(null);
        }
        // Los clientes solo se sugieren: también por el teléfono sin verificar, porque decide un usuario.
        String telSugerencia = c.telefono != null ? c.telefono : c.telefonoDeclarado;
        List<VentasApi.ClienteContacto> sugeridos = c.clienteId == null && telSugerencia != null
                ? ventas.clientesPorTelefono(telSugerencia) : List.of();
        ContactoBreve mismoTelefono = c.telefonoDeclarado == null ? null
                : contactos.findByTelefono(c.telefonoDeclarado).filter(x -> !x.id.equals(c.id))
                        .map(x -> new ContactoBreve(x.id, x.nombre)).orElse(null);
        java.util.Map<UUID, String> tipos = new java.util.HashMap<>();
        canales.findAll().forEach(ca -> tipos.put(ca.id, ca.tipo));
        List<ConversacionBreve> convs = conversaciones.findByContactoIdOrderByPrimerMensajeEnDesc(c.id).stream()
                .map(x -> new ConversacionBreve(x.id, x.estado, tipos.get(x.canalId), x.primerMensajeEn, x.resueltaEn,
                        x.pedidoRef)).toList();
        List<PedidosWebConsulta.PedidoResumen> pedidos = List.of();
        PedidosWebConsulta consulta = pedidosWeb.getIfAvailable();
        if (consulta != null && c.telefono != null
                && modulos.activo(Modulos.TIENDA_WEB)) {
            pedidos = consulta.porTelefono(c.telefono, 10);
        }
        // Los pedidos web salen solo del teléfono verificado.
        return new Ficha(c.id, c.nombre, c.telefono, c.anonimizado, cliente, sugeridos, convs,
                tickets.deContacto(c.id), pedidos, c.creadoEn, c.telefonoDeclarado, mismoTelefono);
    }

    /** Vincula el contacto con un cliente existente, lo desvincula o crea el cliente con el teléfono del contacto. */
    @Transactional
    public Ficha vincularCliente(UUID id, VinculoCliente v) {
        Contacto c = contactos.paraActualizar(id)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No existe el contacto " + id));
        if (c.anonimizado) {
            throw ErrorNegocio.regla("CONTACTO_ANONIMIZADO", "El contacto está anonimizado");
        }
        UUID anterior = c.clienteId;
        String detalle;
        if (v != null && v.clienteId() != null) {
            VentasApi.ResumenCliente r = ventas.resumenCliente(v.clienteId())
                    .orElseThrow(() -> ErrorNegocio.validacion("clienteId", "No existe el cliente " + v.clienteId()));
            c.clienteId = r.cliente().id();
            detalle = "Vinculado al cliente " + r.cliente().nombre();
        } else if (v != null && v.numeroDocumento() != null) {
            VentasApi.ClienteContacto nuevo = ventas.crearCliente(v.tipoDocumento(), v.numeroDocumento(),
                    v.nombre() == null || v.nombre().isBlank() ? c.nombre : v.nombre(), c.telefono);
            c.clienteId = nuevo.id();
            detalle = "Cliente creado y vinculado: " + nuevo.nombre();
        } else {
            c.clienteId = null;
            detalle = "Desvinculado del cliente";
        }
        if (java.util.Objects.equals(anterior, c.clienteId)) {
            return ficha(id);
        }
        c.actualizadoEn = OffsetDateTime.now();
        contactos.save(c);
        for (Conversacion conv : conversaciones.findByContactoIdOrderByPrimerMensajeEnDesc(c.id)) {
            if (!MesaAyuda.RESUELTA.equals(conv.estado)) {
                atencion.evento(conv.id, "CLIENTE", detalle, UsuarioActual.id().orElse(null));
                conv.actualizadoEn = OffsetDateTime.now();
                conversaciones.save(conv);
            }
        }
        return ficha(id);
    }

    /**
     * Borra de forma irreversible el nombre, el teléfono, el texto de los mensajes y los adjuntos del contacto, y sus
     * vínculos con cliente y pedidos. Conserva las fechas, los estados y los canales, así que las métricas no cambian.
     */
    @Transactional
    public Ficha anonimizar(UUID id) {
        Contacto c = contactos.paraActualizar(id)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No existe el contacto " + id));
        if (c.anonimizado) {
            return ficha(id);
        }
        List<UUID> convs = conversaciones.findByContactoIdOrderByPrimerMensajeEnDesc(c.id).stream().map(x -> x.id)
                .toList();
        List<String> rutas = new ArrayList<>();
        OffsetDateTime ahora = OffsetDateTime.now();
        if (!convs.isEmpty()) {
            List<Mensaje> ms = mensajes.deConversaciones(convs);
            for (Adjunto a : adjuntos.findByMensajeIdIn(ms.stream().map(m -> m.id).toList())) {
                if (a.ruta != null) rutas.add(a.ruta);
                a.ruta = null;
                a.nombre = null;
                a.mediaId = null;
                a.sha256 = null;
                a.error = null;
                a.estado = MesaAyuda.A_BORRADO;
                adjuntos.save(a);
            }
            for (Mensaje m : ms) {
                m.texto = null;
                m.parametros = null;
                if (MesaAyuda.M_FALLIDO.equals(m.estado)) m.error = null;
                m.actualizadoEn = ahora;
                mensajes.save(m);
            }
            for (Conversacion conv : conversaciones.findAllById(convs)) {
                conv.pedidoRef = null;
                conv.actualizadoEn = ahora;
                conversaciones.save(conv);
                atencion.evento(conv.id, "ANONIMIZACION", "Datos del contacto borrados",
                        UsuarioActual.id().orElse(null));
            }
        }
        c.nombre = ANONIMIZADO;
        c.telefono = null;
        c.telefonoDeclarado = null;
        c.clienteId = null;
        c.anonimizado = true;
        c.actualizadoEn = ahora;
        contactos.save(c);
        if (!rutas.isEmpty()) {
            publicador.publishEvent(new ArchivosPorBorrar(rutas));
        }
        return ficha(id);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void alAnonimizar(ArchivosPorBorrar e) {
        e.rutas().forEach(archivos::eliminar);
    }

    private Contacto requerido(UUID id) {
        return contactos.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("No existe el contacto " + id));
    }
}
