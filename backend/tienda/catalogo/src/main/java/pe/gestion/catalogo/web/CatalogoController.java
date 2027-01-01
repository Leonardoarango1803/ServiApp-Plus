package pe.gestion.catalogo.web;

import java.math.BigDecimal;
import java.util.List;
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
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import pe.gestion.catalogo.servicio.CategoriasServicio;
import pe.gestion.catalogo.servicio.CategoriasServicio.CategoriaVista;
import pe.gestion.catalogo.servicio.ProductosServicio;
import pe.gestion.catalogo.servicio.ProductosServicio.Datos;
import pe.gestion.catalogo.servicio.ProductosServicio.PresentacionVista;
import pe.gestion.catalogo.servicio.ProductosServicio.ProductoVista;
import pe.gestion.compartido.api.Pagina;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;

/** Catálogo de productos y categorías (módulo INVENTARIO). */
@RestController
@RequestMapping("/api/v1")
@RequiereModulo(Modulos.INVENTARIO)
@Tag(name = "Catálogo de productos")
class CatalogoController {

    record ProductoSolicitud(@NotBlank @Size(max = 60) String codigo, @NotBlank @Size(max = 200) String nombre,
                             @Size(max = 1000) String descripcion, UUID categoriaId, @NotBlank String unidad,
                             BigDecimal costo, BigDecimal precio, BigDecimal stockMinimo, String rubro,
                             List<String> codigosBarras, String afectacionIgv) {
        Datos datos() {
            return new Datos(codigo, nombre, descripcion, categoriaId, unidad, costo, precio, stockMinimo, rubro,
                    codigosBarras, afectacionIgv);
        }
    }

    record EstadoSolicitud(@NotNull Boolean activo) {}

    record CategoriaSolicitud(@NotBlank @Size(max = 120) String nombre, UUID padreId, Boolean activo) {}

    record PresentacionSolicitud(@NotBlank @Size(max = 60) String nombre, @NotNull BigDecimal factor) {}

    private final ProductosServicio productos;
    private final CategoriasServicio categorias;

    CatalogoController(ProductosServicio productos, CategoriasServicio categorias) {
        this.productos = productos;
        this.categorias = categorias;
    }

    @GetMapping("/productos")
    @PreAuthorize("hasAuthority('INVENTARIO:VER')")
    @Operation(summary = "Búsqueda paginada: todas las palabras en el código o el nombre (sin tildes), o el código de barras; filtra por categoría (incluye subcategorías), estado, modelo y productos sin precio (con el nombre de quien los creó)")
    public Pagina<ProductoVista> buscar(@RequestParam(required = false) String q,
                                       @RequestParam(required = false) UUID categoriaId,
                                       @RequestParam(required = false) Boolean activo,
                                       @RequestParam(required = false) UUID modeloId,
                                       @RequestParam(required = false) Boolean sinPrecio,
                                       @RequestParam(defaultValue = "0") int pagina,
                                       @RequestParam(defaultValue = "20") int tamano) {
        return productos.buscar(q, categoriaId, activo, modeloId, sinPrecio, pagina, tamano);
    }

    @GetMapping("/productos/{id}")
    @PreAuthorize("hasAuthority('INVENTARIO:VER')")
    public ProductoVista consultar(@PathVariable UUID id) {
        return productos.consultar(id);
    }

    @PostMapping("/productos")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('INVENTARIO:EDITAR')")
    public ProductoVista crear(@Valid @RequestBody ProductoSolicitud s) {
        return productos.crear(s.datos());
    }

    @PutMapping("/productos/{id}")
    @PreAuthorize("hasAuthority('INVENTARIO:EDITAR')")
    public ProductoVista actualizar(@PathVariable UUID id, @Valid @RequestBody ProductoSolicitud s) {
        return productos.actualizar(id, s.datos());
    }

    @PatchMapping("/productos/{id}/estado")
    @PreAuthorize("hasAuthority('INVENTARIO:EDITAR')")
    public ProductoVista cambiarEstado(@PathVariable UUID id, @Valid @RequestBody EstadoSolicitud s) {
        return productos.cambiarEstado(id, s.activo());
    }

    @PostMapping("/productos/{id}/presentaciones")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('INVENTARIO:EDITAR')")
    public PresentacionVista agregarPresentacion(@PathVariable UUID id, @Valid @RequestBody PresentacionSolicitud s) {
        return productos.agregarPresentacion(id, s.nombre(), s.factor());
    }

    @DeleteMapping("/productos/{productoId}/presentaciones/{presentacionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('INVENTARIO:EDITAR')")
    public void eliminarPresentacion(@PathVariable("productoId") UUID id, @PathVariable UUID presentacionId) {
        productos.eliminarPresentacion(id, presentacionId);
    }

    @GetMapping("/categorias")
    @PreAuthorize("hasAnyAuthority('INVENTARIO:VER', 'VENTAS:CREAR')")
    public List<CategoriaVista> categorias() {
        return categorias.listar();
    }

    @PostMapping("/categorias")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('INVENTARIO:EDITAR')")
    public CategoriaVista crearCategoria(@Valid @RequestBody CategoriaSolicitud s) {
        return categorias.crear(s.nombre(), s.padreId());
    }

    @PutMapping("/categorias/{id}")
    @PreAuthorize("hasAuthority('INVENTARIO:EDITAR')")
    public CategoriaVista actualizarCategoria(@PathVariable UUID id, @Valid @RequestBody CategoriaSolicitud s) {
        return categorias.actualizar(id, s.nombre(), s.padreId(), s.activo());
    }
}
