package pe.gestion.catalogo.web;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import pe.gestion.catalogo.FotosApi.FotoArchivo;
import pe.gestion.catalogo.servicio.FotosServicio;
import pe.gestion.catalogo.servicio.FotosServicio.FotoVista;
import pe.gestion.compartido.archivos.RespuestaImagen;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;

/** Fotos de un producto (módulo INVENTARIO). */
@RestController
@RequestMapping("/api/v1/productos/{productoId}/fotos")
@RequiereModulo(Modulos.INVENTARIO)
@Tag(name = "Catálogo de productos")
class FotosController {

    record OrdenSolicitud(@NotNull List<UUID> fotos) {}

    private final FotosServicio fotos;

    FotosController(FotosServicio fotos) {
        this.fotos = fotos;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('INVENTARIO:VER', 'VENTAS:CREAR')")
    @Operation(summary = "Fotos del producto en orden; la primera es la principal")
    public List<FotoVista> listar(@PathVariable UUID productoId) {
        return fotos.listar(productoId);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('INVENTARIO:EDITAR')")
    @Operation(summary = "Sube una foto JPEG, PNG o WebP de hasta 2 MB (de 200 a 4000 px por lado); hasta 5 por producto")
    public FotoVista subir(@PathVariable UUID productoId, @RequestParam("archivo") MultipartFile archivo)
            throws IOException {
        return fotos.subir(productoId, archivo.getBytes());
    }

    @PutMapping("/orden")
    @PreAuthorize("hasAuthority('INVENTARIO:EDITAR')")
    @Operation(summary = "Ordena las fotos del producto; la primera queda como principal")
    public List<FotoVista> ordenar(@PathVariable UUID productoId, @Valid @RequestBody OrdenSolicitud s) {
        return fotos.ordenar(productoId, s.fotos());
    }

    @DeleteMapping("/{fotoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('INVENTARIO:EDITAR')")
    @Operation(summary = "Elimina una foto; las demás se reordenan")
    public void eliminar(@PathVariable UUID productoId, @PathVariable UUID fotoId) {
        fotos.eliminar(productoId, fotoId);
    }

    @GetMapping("/{fotoId}")
    @PreAuthorize("hasAnyAuthority('INVENTARIO:VER', 'VENTAS:CREAR')")
    @Operation(summary = "Imagen de la foto")
    public ResponseEntity<byte[]> contenido(@PathVariable UUID productoId, @PathVariable UUID fotoId) {
        FotoArchivo a = fotos.descargar(productoId, fotoId);
        return RespuestaImagen.de(a.info().tipo(), a.info().sha256(), a.contenido(), false);
    }
}
