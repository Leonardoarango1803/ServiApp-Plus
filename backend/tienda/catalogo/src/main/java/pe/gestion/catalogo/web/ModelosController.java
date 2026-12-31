package pe.gestion.catalogo.web;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import pe.gestion.catalogo.CatalogoApi.AtributoInfo;
import pe.gestion.catalogo.CatalogoApi.ValorInfo;
import pe.gestion.catalogo.servicio.AtributosServicio;
import pe.gestion.catalogo.servicio.ModelosServicio;
import pe.gestion.catalogo.servicio.ModelosServicio.Datos;
import pe.gestion.catalogo.servicio.ModelosServicio.Generacion;
import pe.gestion.catalogo.servicio.ModelosServicio.ModeloVista;
import pe.gestion.catalogo.servicio.ProductosServicio.ProductoVista;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;

/** Atributos de variantes, modelos de producto y generación de variantes (módulo INVENTARIO). */
@RestController
@RequestMapping("/api/v1")
@RequiereModulo(Modulos.INVENTARIO)
@Tag(name = "Modelos y variantes")
class ModelosController {

    record AtributoSolicitud(@NotBlank @Size(max = 30) String codigo, @NotBlank @Size(max = 60) String nombre) {}

    record AtributoEdicion(@NotBlank @Size(max = 60) String nombre, Integer orden) {}

    record ValorSolicitud(@NotBlank @Size(max = 20) String codigo, @NotBlank @Size(max = 60) String nombre,
                          Integer orden) {}

    record ValorEdicion(@NotBlank @Size(max = 60) String nombre, Integer orden, Boolean activo) {}

    record ModeloSolicitud(@Size(max = 40) String codigo, @NotBlank @Size(max = 160) String nombre,
                           @Size(max = 1000) String descripcion, UUID categoriaId, @NotBlank String unidad,
                           BigDecimal costo, BigDecimal precio, List<String> atributos, String afectacionIgv) {
        Datos datos() {
            return new Datos(codigo, nombre, descripcion, categoriaId, unidad, costo, precio, atributos,
                    afectacionIgv);
        }
    }

    /** Códigos de valor elegidos por atributo, por ejemplo {@code {"TALLA": ["S","M"], "COLOR": ["NEG"]}}. */
    record GeneracionSolicitud(@NotEmpty Map<String, List<String>> valores) {}

    record PrecioPropioSolicitud(@NotNull BigDecimal precio) {}

    record EstadoSolicitud(@NotNull Boolean activo) {}

    private final AtributosServicio atributos;
    private final ModelosServicio modelos;

    ModelosController(AtributosServicio atributos, ModelosServicio modelos) {
        this.atributos = atributos;
        this.modelos = modelos;
    }

    // ---------- Atributos ----------

    @GetMapping("/atributos-variante")
    @PreAuthorize("hasAuthority('INVENTARIO:VER')")
    @Operation(summary = "Atributos de variantes con sus valores en orden")
    public List<AtributoInfo> atributos() {
        return atributos.listar();
    }

    @PostMapping("/atributos-variante")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('INVENTARIO:EDITAR')")
    @Operation(summary = "Crea un atributo de variantes")
    public AtributoInfo crearAtributo(@Valid @RequestBody AtributoSolicitud s) {
        return atributos.crear(s.codigo(), s.nombre());
    }

    @PutMapping("/atributos-variante/{atributoId}")
    @PreAuthorize("hasAuthority('INVENTARIO:EDITAR')")
    @Operation(summary = "Cambia el nombre o el orden de un atributo")
    public AtributoInfo editarAtributo(@PathVariable UUID atributoId, @Valid @RequestBody AtributoEdicion s) {
        return atributos.actualizar(atributoId, s.nombre(), s.orden());
    }

    @PostMapping("/atributos-variante/{atributoId}/valores")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('INVENTARIO:EDITAR')")
    @Operation(summary = "Agrega un valor al atributo; sin orden, va al final")
    public ValorInfo agregarValor(@PathVariable UUID atributoId, @Valid @RequestBody ValorSolicitud s) {
        return atributos.agregarValor(atributoId, s.codigo(), s.nombre(), s.orden());
    }

    @PutMapping("/atributos-variante/{atributoId}/valores/{valorId}")
    @PreAuthorize("hasAuthority('INVENTARIO:EDITAR')")
    @Operation(summary = "Cambia el nombre, el orden o el estado de un valor; renombrar actualiza las variantes")
    public ValorInfo editarValor(@PathVariable UUID atributoId, @PathVariable UUID valorId,
                                 @Valid @RequestBody ValorEdicion s) {
        return atributos.actualizarValor(atributoId, valorId, s.nombre(), s.orden(), s.activo());
    }

    @DeleteMapping("/atributos-variante/{atributoId}/valores/{valorId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('INVENTARIO:EDITAR')")
    @Operation(summary = "Elimina un valor sin uso; uno en uso responde 409 y se desactiva en su lugar")
    public void eliminarValor(@PathVariable UUID atributoId, @PathVariable UUID valorId) {
        atributos.eliminarValor(atributoId, valorId);
    }

    // ---------- Modelos ----------

    @GetMapping("/modelos-producto")
    @PreAuthorize("hasAuthority('INVENTARIO:VER')")
    @Operation(summary = "Modelos de producto, filtrados por código o nombre")
    public List<ModeloVista> listar(@RequestParam(required = false) String q) {
        return modelos.listar(q);
    }

    @GetMapping("/modelos-producto/{modeloId}")
    @PreAuthorize("hasAuthority('INVENTARIO:VER')")
    @Operation(summary = "Modelo con sus atributos y variantes")
    public ModeloVista consultar(@PathVariable UUID modeloId) {
        return modelos.consultar(modeloId);
    }

    @PostMapping("/modelos-producto")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('INVENTARIO:EDITAR')")
    @Operation(summary = "Crea un modelo con 1 a 3 atributos de variante")
    public ModeloVista crear(@Valid @RequestBody ModeloSolicitud s) {
        return modelos.crear(s.datos());
    }

    @PutMapping("/modelos-producto/{modeloId}")
    @PreAuthorize("hasAuthority('INVENTARIO:EDITAR')")
    @Operation(summary = "Edita el modelo y lleva los cambios a sus variantes; los atributos no cambian si tiene variantes")
    public ModeloVista actualizar(@PathVariable UUID modeloId, @Valid @RequestBody ModeloSolicitud s) {
        return modelos.actualizar(modeloId, s.datos());
    }

    @PatchMapping("/modelos-producto/{modeloId}/estado")
    @PreAuthorize("hasAuthority('INVENTARIO:EDITAR')")
    @Operation(summary = "Activa o desactiva el modelo; desactivarlo desactiva sus variantes")
    public ModeloVista estado(@PathVariable UUID modeloId, @Valid @RequestBody EstadoSolicitud s) {
        return modelos.cambiarEstado(modeloId, s.activo());
    }

    @PostMapping("/modelos-producto/{modeloId}/variantes/generacion")
    @PreAuthorize("hasAuthority('INVENTARIO:EDITAR')")
    @Operation(summary = "Genera las combinaciones nuevas de los valores elegidos e informa las omitidas")
    public Generacion generar(@PathVariable UUID modeloId, @Valid @RequestBody GeneracionSolicitud s) {
        return modelos.generar(modeloId, s.valores());
    }

    @PutMapping("/modelos-producto/{modeloId}/variantes/{varianteId}/precio-propio")
    @PreAuthorize("hasAuthority('INVENTARIO:EDITAR') and hasAuthority('INVENTARIO:PRECIOS')")
    @Operation(summary = "Da a la variante un precio propio, que el precio del modelo ya no cambia")
    public ProductoVista fijarPrecioPropio(@PathVariable UUID modeloId, @PathVariable UUID varianteId,
                                          @Valid @RequestBody PrecioPropioSolicitud s) {
        return modelos.precioVariante(modeloId, varianteId, s.precio());
    }

    @DeleteMapping("/modelos-producto/{modeloId}/variantes/{varianteId}/precio-propio")
    @PreAuthorize("hasAuthority('INVENTARIO:EDITAR') and hasAuthority('INVENTARIO:PRECIOS')")
    @Operation(summary = "Quita el precio propio: la variante vuelve al precio del modelo")
    public ProductoVista quitarPrecioPropio(@PathVariable UUID modeloId, @PathVariable UUID varianteId) {
        return modelos.precioVariante(modeloId, varianteId, null);
    }
}
