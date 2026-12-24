package pe.gestion.compras.web;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compras.servicio.AdjuntosServicio;
import pe.gestion.compras.servicio.AdjuntosServicio.AdjuntoVista;

/**
 * Fotos y documentos de pedidos, compras y recepciones. Adjuntar y quitar requieren el permiso con que se registra
 * el documento: ANOTAR o GESTIONAR para pedidos, GESTIONAR para compras, RECIBIR o GESTIONAR para recepciones.
 * Rutas: {@code /compras/pedidos/{pedidoId}/adjuntos}, {@code /compras/recepciones/{recepcionId}/adjuntos} y
 * {@code /compras/{compraId}/adjuntos}.
 */
@RestController
@RequestMapping({"/api/v1/compras/{tipo:pedidos|recepciones}/{documentoId}/adjuntos", "/api/v1/compras/{documentoId}/adjuntos"})
@RequiereModulo(Modulos.COMPRAS)
@Tag(name = "Adjuntos de compras")
class AdjuntosController {

    private final AdjuntosServicio adjuntos;

    AdjuntosController(AdjuntosServicio adjuntos) {
        this.adjuntos = adjuntos;
    }

    /** Sin tramo de tipo, la ruta es la de una compra: {@code /compras/{compraId}/adjuntos}. */
    private static String tipo(String tipo) {
        return tipo == null ? "compras" : tipo;
    }

    private static void exigir(String tipo, boolean escritura) {
        String entidad = AdjuntosServicio.entidad(tipo);
        List<String> requeridos = switch (entidad) {
            case "PEDIDO" -> escritura ? List.of("COMPRAS:ANOTAR", "COMPRAS:GESTIONAR")
                    : List.of("COMPRAS:ANOTAR", "COMPRAS:GESTIONAR", "COMPRAS:VER");
            case AdjuntosServicio.COMPRA -> escritura ? List.of("COMPRAS:GESTIONAR")
                    : List.of("COMPRAS:GESTIONAR", "COMPRAS:VER");
            default -> escritura ? List.of("COMPRAS:RECIBIR", "COMPRAS:GESTIONAR")
                    : List.of("COMPRAS:RECIBIR", "COMPRAS:GESTIONAR", "COMPRAS:APROBAR", "COMPRAS:VER");
        };
        Set<String> permisos = UsuarioActual.permisos();
        if (requeridos.stream().noneMatch(permisos::contains)) {
            throw ErrorNegocio.accesoDenegado("PERMISO_REQUERIDO", "Requiere uno de los permisos " + requeridos);
        }
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Adjunta una foto o documento (JPG, PNG, WEBP o PDF de hasta 5 MB)")
    public AdjuntoVista adjuntar(@PathVariable(required = false) String tipo, @PathVariable("documentoId") UUID id,
                                 @RequestParam("archivo") MultipartFile archivo,
                                 @RequestParam(required = false) String descripcion) throws IOException {
        exigir(tipo(tipo), true);
        return adjuntos.adjuntar(tipo(tipo), id, new AdjuntosServicio.Archivo(archivo.getOriginalFilename(),
                archivo.getContentType(), archivo.getBytes()), descripcion);
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public List<AdjuntoVista> listar(@PathVariable(required = false) String tipo, @PathVariable("documentoId") UUID id) {
        exigir(tipo(tipo), false);
        return adjuntos.listar(tipo(tipo), id);
    }

    @GetMapping("/{adjuntoId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<byte[]> descargar(@PathVariable(required = false) String tipo, @PathVariable("documentoId") UUID id,
                                            @PathVariable UUID adjuntoId) {
        exigir(tipo(tipo), false);
        AdjuntosServicio.Archivo a = adjuntos.descargar(tipo(tipo), id, adjuntoId);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(a.tipoContenido()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(a.nombre(), StandardCharsets.UTF_8).build().toString())
                .body(a.contenido());
    }

    @DeleteMapping("/{adjuntoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("isAuthenticated()")
    public void quitar(@PathVariable(required = false) String tipo, @PathVariable("documentoId") UUID id, @PathVariable UUID adjuntoId) {
        exigir(tipo(tipo), true);
        adjuntos.quitar(tipo(tipo), id, adjuntoId);
    }
}
