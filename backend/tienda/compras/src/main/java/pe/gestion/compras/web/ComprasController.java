package pe.gestion.compras.web;

import java.time.LocalDate;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.compras.servicio.ComprasServicio;
import pe.gestion.compras.servicio.ComprasServicio.CompraVista;

/** Compras de mercadería con comprobante y pagos al contado, a crédito o mixtos (módulo COMPRAS). */
@RestController
@RequestMapping("/api/v1/compras")
@RequiereModulo(Modulos.COMPRAS)
@Tag(name = "Compras")
class ComprasController {

    record Anulacion(@NotBlank String motivo, UUID cajaId) {}

    private final ComprasServicio compras;

    ComprasController(ComprasServicio compras) {
        this.compras = compras;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('COMPRAS:GESTIONAR')")
    @Operation(summary = "Registra una compra (acepta Idempotency-Key); los pagos salen de la caja, el fondo o un "
            + "medio externo y el resto queda como deuda con el proveedor")
    public ResponseEntity<CompraVista> registrar(@RequestBody ComprasServicio.CompraDatos d,
            @RequestHeader(name = "Idempotency-Key", required = false) String clave) {
        var r = compras.registrar(d, clave);
        return ResponseEntity.status(r.repetida() ? HttpStatus.OK : HttpStatus.CREATED).body(r.compra());
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('COMPRAS:VER', 'COMPRAS:GESTIONAR')")
    @Operation(summary = "Compras por sede, proveedor, estado y fechas, con totales comprado, pagado y a crédito")
    public ComprasServicio.ConsultaCompras consultar(@RequestParam(required = false) UUID sedeId,
            @RequestParam(required = false) UUID proveedorId, @RequestParam(required = false) String estado,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "50") int tamano) {
        return compras.consultar(sedeId, proveedorId, estado, desde, hasta, pagina, tamano);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('COMPRAS:VER', 'COMPRAS:GESTIONAR')")
    public CompraVista detalle(@PathVariable UUID id) {
        return compras.detalle(id);
    }

    @PutMapping("/{id}/comprobante")
    @PreAuthorize("hasAuthority('COMPRAS:GESTIONAR')")
    @Operation(summary = "Completa o corrige el comprobante de una compra vigente")
    public CompraVista corregirComprobante(@PathVariable UUID id, @RequestBody ComprasServicio.ComprobanteDatos d) {
        return compras.corregirComprobante(id, d);
    }

    @PostMapping("/{id}/anulacion")
    @PreAuthorize("hasAuthority('COMPRAS:GESTIONAR')")
    @Operation(summary = "Anula una compra que no entró al stock y sin abonos vigentes; revierte pagos y deuda")
    public CompraVista anular(@PathVariable UUID id, @Valid @RequestBody Anulacion a) {
        return compras.anular(id, a.motivo(), a.cajaId());
    }
}
