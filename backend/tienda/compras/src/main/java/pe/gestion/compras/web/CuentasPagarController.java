package pe.gestion.compras.web;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.compras.servicio.CuentasPagarServicio;
import pe.gestion.compras.servicio.CuentasPagarServicio.AbonoVista;
import pe.gestion.compras.servicio.CuentasPagarServicio.DocumentoVista;

/** Cuentas por pagar a proveedores: documentos, abonos y su anulación, estado de cuenta y vencimientos. */
@RestController
@RequestMapping("/api/v1/cuentas-por-pagar")
@RequiereModulo(Modulos.COMPRAS)
@Tag(name = "Cuentas por pagar")
class CuentasPagarController {

    record Anulacion(@NotBlank String motivo, UUID cajaId) {}

    private final CuentasPagarServicio cuentas;

    CuentasPagarController(CuentasPagarServicio cuentas) {
        this.cuentas = cuentas;
    }

    @GetMapping("/documentos")
    @PreAuthorize("hasAnyAuthority('COMPRAS:VER', 'COMPRAS:PAGAR')")
    @Operation(summary = "Documentos por pagar de un proveedor, opcionalmente por sede y estado")
    public List<DocumentoVista> documentos(@RequestParam UUID proveedorId, @RequestParam(required = false) UUID sedeId,
                                           @RequestParam(required = false) String estado) {
        return cuentas.documentos(proveedorId, sedeId, estado);
    }

    @PostMapping("/deudas-iniciales")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('COMPRAS:PAGAR')")
    @Operation(summary = "Registra una deuda que ya existía con el proveedor antes de usar el sistema")
    public DocumentoVista deudaInicial(@RequestBody CuentasPagarServicio.DeudaInicialDatos d) {
        return cuentas.deudaInicial(d);
    }

    @PostMapping("/abonos")
    @PreAuthorize("hasAuthority('COMPRAS:PAGAR')")
    @Operation(summary = "Registra un pago al proveedor (acepta Idempotency-Key) aplicado a los documentos indicados "
            + "o a los que vencen primero")
    public ResponseEntity<AbonoVista> abonar(@RequestBody CuentasPagarServicio.AbonoDatos d,
            @RequestHeader(name = "Idempotency-Key", required = false) String clave) {
        var r = cuentas.abonar(d, clave);
        return ResponseEntity.status(r.repetido() ? HttpStatus.OK : HttpStatus.CREATED).body(r.abono());
    }

    @GetMapping("/abonos/{id}")
    @PreAuthorize("hasAnyAuthority('COMPRAS:VER', 'COMPRAS:PAGAR')")
    public AbonoVista abono(@PathVariable UUID id) {
        return cuentas.consultarAbono(id);
    }

    @PostMapping("/abonos/{id}/anulacion")
    @PreAuthorize("hasAuthority('COMPRAS:PAGAR')")
    @Operation(summary = "Anula un pago: devuelve el saldo a sus documentos y revierte el dinero")
    public AbonoVista anular(@PathVariable UUID id, @Valid @RequestBody Anulacion a) {
        return cuentas.anularAbono(id, a.motivo(), a.cajaId());
    }

    @GetMapping("/proveedores/{id}/estado-cuenta")
    @PreAuthorize("hasAnyAuthority('COMPRAS:VER', 'COMPRAS:PAGAR')")
    @Operation(summary = "Estado de cuenta del proveedor en un rango (por defecto, el mes en curso)")
    public CuentasPagarServicio.EstadoCuenta estadoCuenta(@PathVariable UUID id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return cuentas.estadoCuenta(id, desde, hasta);
    }

    @GetMapping("/antiguedad")
    @PreAuthorize("hasAnyAuthority('COMPRAS:VER', 'COMPRAS:PAGAR')")
    @Operation(summary = "Deuda con proveedores por tramo de días vencidos a una fecha de corte")
    public CuentasPagarServicio.Antiguedad antiguedad(@RequestParam(required = false) UUID sedeId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate corte) {
        return cuentas.antiguedad(sedeId, corte);
    }

    @GetMapping("/por-vencer")
    @PreAuthorize("hasAnyAuthority('COMPRAS:VER', 'COMPRAS:PAGAR')")
    @Operation(summary = "Documentos que vencen en los próximos días")
    public List<DocumentoVista> porVencer(@RequestParam(required = false) UUID sedeId,
                                          @RequestParam(defaultValue = "7") int dias) {
        return cuentas.porVencer(sedeId, dias);
    }
}
