package pe.gestion.precios.web;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PatchMapping;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.precios.promociones.CuponesServicio;
import pe.gestion.precios.promociones.CuponesServicio.CuponDatos;
import pe.gestion.precios.promociones.CuponesServicio.CuponVista;
import pe.gestion.compartido.error.ErrorNegocio;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.Valid;

/** Cupones con código, vigencia, mínimo de compra y límite de usos. */
@RestController
@RequestMapping("/api/v1/cupones")
@RequiereModulo(Modulos.PRECIOS)
@Tag(name = "Cupones")
class CuponesController {

    private final CuponesServicio cupones;

    CuponesController(CuponesServicio cupones) {
        this.cupones = cupones;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('PRECIOS:VER')")
    @Operation(summary = "Cupones con sus usos vigentes y disponibles")
    public List<CuponVista> listar() {
        return cupones.listar();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('PRECIOS:VER')")
    public CuponVista consultar(@PathVariable UUID id) {
        return cupones.consultar(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('PRECIOS:PROMOCIONES')")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Registra un cupón PORCENTAJE (con tope opcional) o MONTO")
    public CuponVista crear(@RequestBody CuponDatos datos) {
        return cupones.crear(datos);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('PRECIOS:PROMOCIONES')")
    @Operation(summary = "Edita un cupón; con usos no cambia código ni descuento ni alarga la vigencia")
    public CuponVista actualizar(@PathVariable UUID id, @RequestBody CuponDatos datos) {
        return cupones.actualizar(id, datos);
    }

    record EstadoSolicitud(@NotNull Boolean activo) {}

    @PatchMapping("/{id}/estado")
    @PreAuthorize("hasAuthority('PRECIOS:PROMOCIONES')")
    @Operation(summary = "Desactiva un cupón; un cupón desactivado no se reactiva")
    public CuponVista estado(@PathVariable UUID id, @Valid @RequestBody EstadoSolicitud s) {
        if (s.activo()) {
            throw ErrorNegocio.regla("CUPON_NO_REACTIVABLE", "Un cupón desactivado no se reactiva; crea uno nuevo");
        }
        return cupones.desactivar(id);
    }
}
