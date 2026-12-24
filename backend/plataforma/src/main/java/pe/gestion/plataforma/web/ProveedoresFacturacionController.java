package pe.gestion.plataforma.web;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import pe.gestion.compartido.api.CatalogoProveedoresFacturacion.Proveedor;
import pe.gestion.plataforma.facturacion.CatalogoProveedoresFacturacionServicio;

/** Catálogo de proveedores de facturación electrónica: lo consultan los operadores y lo activa un ADMIN. */
@RestController
@RequestMapping("/api/v1/plataforma/proveedores-facturacion")
@Tag(name = "Plataforma (backoffice)")
class ProveedoresFacturacionController {

    record EstadoProveedor(@NotNull Boolean activo) {}

    private final CatalogoProveedoresFacturacionServicio catalogo;

    ProveedoresFacturacionController(CatalogoProveedoresFacturacionServicio catalogo) {
        this.catalogo = catalogo;
    }

    @GetMapping
    @PreAuthorize(RolesOperador.TODOS)
    @Operation(summary = "Lista los proveedores de facturación con sus credenciales, modos y estado")
    public List<Proveedor> listar() {
        return catalogo.listar();
    }

    @PatchMapping("/{codigo}/estado")
    @PreAuthorize(RolesOperador.ADMIN)
    @Operation(summary = "Activa o desactiva un proveedor; lo ya enviado con él se sigue consultando")
    public Proveedor cambiarEstado(@PathVariable String codigo, @Valid @RequestBody EstadoProveedor s) {
        return catalogo.cambiarEstado(codigo, s.activo());
    }
}
