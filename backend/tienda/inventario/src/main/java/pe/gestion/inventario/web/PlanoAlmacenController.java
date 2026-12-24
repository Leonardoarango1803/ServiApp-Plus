package pe.gestion.inventario.web;

import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.compartido.api.Pagina;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.inventario.servicio.PlanoInventario;
import pe.gestion.inventario.servicio.PlanoInventario.Plano;
import pe.gestion.inventario.servicio.PlanoInventario.ProductoDeUbicacion;

/** Plano de un almacén con su stock, para un visor 3D (módulo ALMACENES, que depende de INVENTARIO). */
@RestController
@RequestMapping("/api/v1/inventario/almacenes")
@RequiereModulo(Modulos.ALMACENES)
@Tag(name = "Plano de almacenes")
class PlanoAlmacenController {

    private final PlanoInventario plano;

    PlanoAlmacenController(PlanoInventario plano) {
        this.plano = plano;
    }

    @GetMapping("/{id}/plano")
    @PreAuthorize("hasAuthority('ALMACENES:VER') and hasAuthority('INVENTARIO:VER')")
    @Operation(summary = "Plano del almacén: medidas, niveles y ubicaciones con posición relativa y absoluta, giro y stock (propio y con sus hijas); con productoId, dónde está ese producto. Metros, y hacia arriba, giro en grados antihorario visto desde arriba")
    public Plano plano(@PathVariable UUID id, @RequestParam(required = false) UUID productoId) {
        return plano.plano(id, productoId);
    }

    @GetMapping("/{almacenId}/ubicaciones/{ubicacionId}/productos")
    @PreAuthorize("hasAuthority('ALMACENES:VER') and hasAuthority('INVENTARIO:VER')")
    @Operation(summary = "Productos de una ubicación y de sus hijas, con la ubicación exacta, por ruta y nombre (tamaño hasta 100)")
    public Pagina<ProductoDeUbicacion> productos(@PathVariable UUID almacenId, @PathVariable UUID ubicacionId,
                                                 @RequestParam(defaultValue = "0") int pagina,
                                                 @RequestParam(defaultValue = "20") int tamano) {
        return plano.productosDe(almacenId, ubicacionId, pagina, tamano);
    }
}
