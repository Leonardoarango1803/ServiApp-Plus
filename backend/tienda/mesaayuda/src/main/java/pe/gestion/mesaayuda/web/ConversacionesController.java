package pe.gestion.mesaayuda.web;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.mesaayuda.servicio.Adjuntos;
import pe.gestion.mesaayuda.servicio.ContactosServicio;
import pe.gestion.mesaayuda.servicio.ContactosServicio.Ficha;
import pe.gestion.mesaayuda.servicio.ContactosServicio.VinculoCliente;
import pe.gestion.mesaayuda.servicio.ConversacionesServicio;
import pe.gestion.mesaayuda.servicio.ConversacionesServicio.Bandeja;
import pe.gestion.mesaayuda.servicio.ConversacionesServicio.ConversacionDetalle;
import pe.gestion.mesaayuda.servicio.ConversacionesServicio.Filtro;
import pe.gestion.mesaayuda.servicio.ConversacionesServicio.MensajeVista;
import pe.gestion.mesaayuda.servicio.ConversacionesServicio.Respuesta;

/**
 * Bandeja de conversaciones, contactos y adjuntos ({@code MESA_AYUDA:ATENDER}; con {@code MESA_AYUDA:SUPERVISAR} se
 * ven y operan todas, se reasigna y se anonimiza).
 */
@RestController
@RequestMapping("/api/v1/mesa-ayuda")
@RequiereModulo(Modulos.MESA_AYUDA)
@PreAuthorize("hasAnyAuthority('MESA_AYUDA:ATENDER', 'MESA_AYUDA:SUPERVISAR')")
@Tag(name = "Mesa de ayuda")
class ConversacionesController {

    record AsignacionSolicitud(UUID usuarioId) {}

    record EstadoSolicitud(String estado) {}

    record NotaSolicitud(String texto) {}

    private final ConversacionesServicio conversaciones;
    private final ContactosServicio contactos;

    ConversacionesController(ConversacionesServicio conversaciones, ContactosServicio contactos) {
        this.conversaciones = conversaciones;
        this.contactos = contactos;
    }

    @GetMapping("/conversaciones")
    @Operation(summary = "Bandeja: sin asignar y propias (todas con SUPERVISAR); las más antiguas sin respuesta "
            + "primero. Con cambiosDesde devuelve solo las que cambiaron y un 'hasta' para la siguiente consulta")
    public Bandeja bandeja(@RequestParam(required = false) String estado,
                           @RequestParam(required = false) String canal,
                           @RequestParam(required = false) UUID asignadoA,
                           @RequestParam(required = false) Boolean sinAsignar,
                           @RequestParam(required = false) UUID etiquetaId,
                           @RequestParam(required = false) String texto,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
                           OffsetDateTime cambiosDesde) {
        return conversaciones.bandeja(new Filtro(estado, canal, asignadoA, sinAsignar, etiquetaId, texto,
                cambiosDesde));
    }

    @GetMapping("/conversaciones/{conversacionId}")
    @Operation(summary = "Conversación con sus mensajes, notas, historial y tickets")
    public ConversacionDetalle detalle(@PathVariable UUID conversacionId) {
        return conversaciones.detalle(conversacionId);
    }

    @PostMapping("/conversaciones/{conversacionId}/asignacion")
    @Operation(summary = "Toma la conversación (sin usuario) o la asigna a otro usuario (SUPERVISAR); "
            + "409 CONVERSACION_ASIGNADA")
    public ConversacionDetalle asignar(@PathVariable UUID conversacionId,
                                       @RequestBody(required = false) AsignacionSolicitud s) {
        return conversaciones.asignar(conversacionId, s == null ? null : s.usuarioId());
    }

    @PatchMapping("/conversaciones/{conversacionId}/estado")
    @Operation(summary = "Cambia el estado: ABIERTA, PENDIENTE o RESUELTA")
    public ConversacionDetalle estado(@PathVariable UUID conversacionId, @RequestBody EstadoSolicitud s) {
        return conversaciones.cambiarEstado(conversacionId, s == null ? null : s.estado());
    }

    @PostMapping(path = "/conversaciones/{conversacionId}/mensajes", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Responde con texto, una respuesta rápida o una plantilla; 422 VENTANA_CERRADA, "
            + "422 VARIABLE_SIN_VALOR")
    public MensajeVista responder(@PathVariable UUID conversacionId, @RequestBody Respuesta r) {
        return conversaciones.responder(conversacionId, r);
    }

    @PostMapping(path = "/conversaciones/{conversacionId}/mensajes", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Responde con un adjunto: JPEG o PNG hasta 5 MB, o PDF hasta 10 MB")
    public MensajeVista responderAdjunto(@PathVariable UUID conversacionId,
                                         @RequestPart("archivo") MultipartFile archivo,
                                         @RequestParam(required = false) String leyenda) throws IOException {
        if (archivo == null || archivo.isEmpty()) throw ErrorNegocio.validacion("archivo", "Adjunte un archivo");
        return conversaciones.responderAdjunto(conversacionId, archivo.getBytes(), archivo.getOriginalFilename(),
                leyenda);
    }

    @PostMapping("/conversaciones/{conversacionId}/mensajes/{mensajeId}/reintento")
    @Operation(summary = "Vuelve a enviar un mensaje FALLIDO")
    public MensajeVista reintentar(@PathVariable UUID conversacionId, @PathVariable UUID mensajeId) {
        return conversaciones.reintentar(conversacionId, mensajeId);
    }

    @PostMapping("/conversaciones/{conversacionId}/notas")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Agrega una nota interna, que nunca se envía al cliente")
    public MensajeVista nota(@PathVariable UUID conversacionId, @RequestBody NotaSolicitud s) {
        return conversaciones.nota(conversacionId, s == null ? null : s.texto());
    }

    @PutMapping("/conversaciones/{conversacionId}/etiquetas/{etiquetaId}")
    @Operation(summary = "Pone una etiqueta a la conversación")
    public ConversacionDetalle etiquetar(@PathVariable UUID conversacionId, @PathVariable UUID etiquetaId) {
        return conversaciones.etiquetar(conversacionId, etiquetaId, true);
    }

    @DeleteMapping("/conversaciones/{conversacionId}/etiquetas/{etiquetaId}")
    @Operation(summary = "Quita una etiqueta de la conversación")
    public ConversacionDetalle desetiquetar(@PathVariable UUID conversacionId, @PathVariable UUID etiquetaId) {
        return conversaciones.etiquetar(conversacionId, etiquetaId, false);
    }

    @GetMapping("/contactos/{contactoId}")
    @Operation(summary = "Ficha del contacto: conversaciones, tickets, ventas y saldo del cliente, pedidos web")
    public Ficha ficha(@PathVariable UUID contactoId) {
        return contactos.ficha(contactoId);
    }

    @PutMapping("/contactos/{contactoId}/cliente")
    @Operation(summary = "Vincula el contacto con un cliente (clienteId), lo desvincula (vacío) o crea el cliente "
            + "con su documento")
    public Ficha cliente(@PathVariable UUID contactoId, @RequestBody(required = false) VinculoCliente v) {
        return contactos.vincularCliente(contactoId, v);
    }

    @PostMapping("/contactos/{contactoId}/anonimizacion")
    @PreAuthorize("hasAuthority('MESA_AYUDA:SUPERVISAR')")
    @Operation(summary = "Borra de forma irreversible los datos personales del contacto, sus mensajes y adjuntos")
    public Ficha anonimizar(@PathVariable UUID contactoId) {
        return contactos.anonimizar(contactoId);
    }

    @GetMapping("/adjuntos/{adjuntoId}")
    @Operation(summary = "Descarga un adjunto de una conversación visible")
    public ResponseEntity<byte[]> adjunto(@PathVariable UUID adjuntoId) {
        Adjuntos.Archivo a = conversaciones.adjunto(adjuntoId);
        byte[] contenido = conversaciones.contenido(a);
        MediaType tipo;
        try {
            tipo = MediaType.parseMediaType(a.tipo() == null ? "application/octet-stream" : a.tipo());
        } catch (RuntimeException e) {
            tipo = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok().contentType(tipo)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(adjuntoId + extension(a.ruta())).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(contenido);
    }

    private static String extension(String ruta) {
        int i = ruta == null ? -1 : ruta.lastIndexOf('.');
        return i < 0 ? "" : ruta.substring(i);
    }
}
