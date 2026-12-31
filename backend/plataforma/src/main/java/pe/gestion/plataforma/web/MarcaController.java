package pe.gestion.plataforma.web;

import java.io.IOException;
import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.compartido.archivos.RespuestaImagen;
import pe.gestion.plataforma.marca.MarcaEmpresas;
import pe.gestion.plataforma.marca.MarcaEmpresas.Logo;
import pe.gestion.plataforma.marca.MarcaEmpresas.MarcaGuardada;
import pe.gestion.plataforma.marca.MarcaEmpresas.MarcaPropia;
import pe.gestion.plataforma.marca.MarcaEmpresas.MarcaVisible;

/** Marca de las empresas: la ven sus usuarios y la configuran los operadores. */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Marca de la empresa")
class MarcaController {

    private static final String DE_EMPRESA = "/plataforma/empresas/{empresaId}/marca";

    record MarcaSolicitud(String nombreComercial) {}

    private final MarcaEmpresas marcas;

    MarcaController(MarcaEmpresas marcas) {
        this.marcas = marcas;
    }

    // ---- Usuarios de la empresa ----

    @GetMapping("/marca")
    @Operation(summary = "Nombre, logo y pie que debe mostrar la aplicación según el plan de la empresa")
    public MarcaVisible visible() {
        return marcas.visible();
    }

    @GetMapping("/marca/logo")
    @Operation(summary = "Logo de la empresa; 404 si no tiene o si su plan es de prueba")
    public ResponseEntity<byte[]> logoVisible() {
        return imagen(marcas.logoVisible());
    }

    // ---- Empresas de la persona, haya elegido una o no ----

    @GetMapping("/mis-empresas/{empresaId}/marca")
    @Operation(summary = "Nombre y logo de una empresa propia, para reconocerla al elegir; 404 si no es suya")
    public MarcaPropia propia(@PathVariable UUID empresaId) {
        return marcas.propia(empresaId);
    }

    @GetMapping("/mis-empresas/{empresaId}/marca/logo")
    @Operation(summary = "Logo de una empresa propia; 404 si no es suya, no tiene o su plan es de prueba")
    public ResponseEntity<byte[]> logoPropio(@PathVariable UUID empresaId) {
        return imagen(marcas.logoPropio(empresaId));
    }

    // ---- Operadores ----

    @GetMapping(DE_EMPRESA)
    @PreAuthorize(RolesOperador.TODOS)
    @Operation(summary = "Marca guardada de una empresa, se muestre o no")
    public MarcaGuardada consultar(@PathVariable UUID empresaId) {
        return marcas.consultar(empresaId);
    }

    @PutMapping(DE_EMPRESA)
    @PreAuthorize(RolesOperador.VENTAS)
    @Operation(summary = "Cambia el nombre comercial (nulo lo quita); 409 PLAN_SIN_MARCA con plan de prueba")
    public MarcaGuardada cambiarNombre(@PathVariable UUID empresaId, @RequestBody MarcaSolicitud s) {
        return marcas.cambiarNombre(empresaId, s.nombreComercial());
    }

    @GetMapping(DE_EMPRESA + "/logo")
    @PreAuthorize(RolesOperador.TODOS)
    @Operation(summary = "Logo guardado de una empresa")
    public ResponseEntity<byte[]> logo(@PathVariable UUID empresaId) {
        return imagen(marcas.logo(empresaId));
    }

    @PutMapping(path = DE_EMPRESA + "/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(RolesOperador.VENTAS)
    @Operation(summary = "Sube el logo: JPEG, PNG o WebP de hasta 1 MB; 409 PLAN_SIN_MARCA con plan de prueba")
    public MarcaGuardada cambiarLogo(@PathVariable UUID empresaId, @RequestParam("archivo") MultipartFile archivo)
            throws IOException {
        return marcas.cambiarLogo(empresaId, archivo.getBytes());
    }

    @DeleteMapping(DE_EMPRESA + "/logo")
    @PreAuthorize(RolesOperador.VENTAS)
    @Operation(summary = "Quita el logo, con cualquier plan")
    public MarcaGuardada quitarLogo(@PathVariable UUID empresaId) {
        return marcas.quitarLogo(empresaId);
    }

    private static ResponseEntity<byte[]> imagen(Logo l) {
        return RespuestaImagen.revalidada(l.tipo(), l.sha256(), l.contenido());
    }
}
