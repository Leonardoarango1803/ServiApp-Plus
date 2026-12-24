package pe.gestion.compras.web;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PatchMapping;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.compartido.api.Pagina;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.compras.servicio.ProveedoresServicio;
import pe.gestion.compras.servicio.ProveedoresServicio.ProveedorDatos;
import pe.gestion.compras.servicio.ProveedoresServicio.ProveedorVista;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.Valid;

/** Proveedores de la empresa e historial de costos de compra por producto (módulo COMPRAS). */
@RestController
@RequestMapping("/api/v1/proveedores")
@RequiereModulo(Modulos.COMPRAS)
@Tag(name = "Proveedores")
class ProveedoresController {

    record EstadoSolicitud(@NotNull Boolean activo) {}

    private final ProveedoresServicio proveedores;

    ProveedoresController(ProveedoresServicio proveedores) {
        this.proveedores = proveedores;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('COMPRAS:GESTIONAR')")
    @Operation(summary = "Registra un proveedor; el plazo de crédito por defecto sale de PLAZO_CREDITO_PROVEEDOR")
    public ProveedorVista registrar(@RequestBody ProveedorDatos d) {
        return proveedores.registrar(d);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('COMPRAS:GESTIONAR')")
    public ProveedorVista editar(@PathVariable UUID id, @RequestBody ProveedorDatos d) {
        return proveedores.editar(id, d);
    }

    @PatchMapping("/{id}/estado")
    @PreAuthorize("hasAuthority('COMPRAS:GESTIONAR')")
    @Operation(summary = "Activa o desactiva un proveedor (no se borra: conserva su historia)")
    public ProveedorVista activar(@PathVariable UUID id, @Valid @RequestBody EstadoSolicitud a) {
        return proveedores.activar(id, a.activo());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('COMPRAS:VER', 'COMPRAS:GESTIONAR', 'COMPRAS:PAGAR')")
    public ProveedorVista consultar(@PathVariable UUID id) {
        return proveedores.consultar(id);
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('COMPRAS:VER', 'COMPRAS:ANOTAR', 'COMPRAS:GESTIONAR', 'COMPRAS:PAGAR')")
    @Operation(summary = "Busca proveedores por nombre, documento o teléfono, con su deuda")
    public Pagina<ProveedorVista> buscar(@RequestParam(required = false) String texto,
                                         @RequestParam(required = false) Boolean activo,
                                         @RequestParam(defaultValue = "0") int pagina,
                                         @RequestParam(defaultValue = "50") int tamano) {
        return proveedores.buscar(texto, activo, pagina, tamano);
    }

    @GetMapping("/costos")
    @PreAuthorize("hasAnyAuthority('COMPRAS:VER', 'COMPRAS:GESTIONAR')")
    @Operation(summary = "Historial de costos de compra de un producto y último costo por proveedor")
    public ProveedoresServicio.HistorialCostos historialCostos(@RequestParam UUID productoId) {
        return proveedores.historialCostos(productoId);
    }
}
