package pe.gestion.precios.web;

import java.util.List;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.precios.servicio.PreciosSedeServicio;
import pe.gestion.precios.servicio.PreciosSedeServicio.PrecioSedeDatos;
import pe.gestion.precios.servicio.PreciosSedeServicio.PrecioSedeVista;

/** Precio propio opcional de un producto o variante en una sede. */
@RestController
@RequestMapping("/api/v1/productos/{productoId}/precios-sede")
@RequiereModulo(Modulos.PRECIOS)
@Tag(name = "Precios")
class PreciosSedeController {

    private final PreciosSedeServicio preciosSede;

    PreciosSedeController(PreciosSedeServicio preciosSede) {
        this.preciosSede = preciosSede;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('PRECIOS:VER')")
    @Operation(summary = "Precios propios del producto en las sedes del usuario, con sus cambios programados")
    public List<PrecioSedeVista> listar(@PathVariable UUID productoId) {
        return preciosSede.listar(productoId);
    }

    @PutMapping("/{sedeId}")
    @PreAuthorize("hasAuthority('PRECIOS:CAMBIAR')")
    @Operation(summary = "Fija o cambia el precio de la sede ya, o lo programa con una fecha futura")
    public List<PrecioSedeVista> fijar(@PathVariable UUID productoId, @PathVariable UUID sedeId,
                                       @RequestBody PrecioSedeDatos datos) {
        return preciosSede.fijar(productoId, sedeId, datos);
    }

    @DeleteMapping("/{sedeId}")
    @PreAuthorize("hasAuthority('PRECIOS:CAMBIAR')")
    @Operation(summary = "Quita el precio de la sede: vuelve a regir el precio base")
    public List<PrecioSedeVista> quitar(@PathVariable UUID productoId, @PathVariable UUID sedeId,
                                        @RequestParam(required = false) String motivo) {
        return preciosSede.quitar(productoId, sedeId, motivo);
    }
}
