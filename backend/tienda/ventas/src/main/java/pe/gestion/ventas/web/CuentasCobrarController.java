package pe.gestion.ventas.web;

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
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.ventas.servicio.CuentasCobrarServicio;
import pe.gestion.ventas.servicio.CuentasCobrarServicio.CobroVista;

/** Cuentas por cobrar: documentos, cobros y su anulación, estado de cuenta y antigüedad (módulo VENTAS). */
@RestController
@RequestMapping("/api/v1/cuentas-por-cobrar")
@RequiereModulo(Modulos.VENTAS)
@Tag(name = "Cuentas por cobrar")
class CuentasCobrarController {

    record AnulacionCobro(@NotBlank String motivo, UUID cajaId) {}

    private final CuentasCobrarServicio cuentas;

    CuentasCobrarController(CuentasCobrarServicio cuentas) {
        this.cuentas = cuentas;
    }

    @GetMapping("/documentos")
    @PreAuthorize("hasAuthority('VENTAS:CUENTAS')")
    @Operation(summary = "Documentos por cobrar de un cliente, opcionalmente por estado (PENDIENTE, PAGADA, ANULADA) y "
            + "sede; sin sedeId, los de las sedes del usuario")
    public List<CuentasCobrarServicio.DocumentoVista> documentos(@RequestParam UUID clienteId,
                                                                 @RequestParam(required = false) String estado,
                                                                 @RequestParam(required = false) UUID sedeId) {
        return cuentas.documentos(clienteId, estado, sedeId);
    }

    @PostMapping("/cobros")
    @PreAuthorize("hasAuthority('VENTAS:COBRAR')")
    @Operation(summary = "Registra un cobro aplicado a los documentos indicados o a los más antiguos (acepta "
            + "Idempotency-Key); en efectivo entra a la caja")
    public ResponseEntity<CobroVista> cobrar(@RequestBody CuentasCobrarServicio.CobroDatos s,
                                             @RequestHeader(name = "Idempotency-Key", required = false) String clave) {
        var r = cuentas.cobrar(s, clave);
        return ResponseEntity.status(r.repetido() ? HttpStatus.OK : HttpStatus.CREATED).body(r.cobro());
    }

    @GetMapping("/cobros/{id}")
    @PreAuthorize("hasAnyAuthority('VENTAS:COBRAR', 'VENTAS:CUENTAS')")
    public CobroVista cobro(@PathVariable UUID id) {
        return cuentas.consultarCobro(id);
    }

    @PostMapping("/cobros/{id}/anulacion")
    @PreAuthorize("hasAuthority('VENTAS:ANULAR')")
    @Operation(summary = "Anula un cobro con motivo y devuelve el saldo a sus documentos; el dinero sale de la sesión "
            + "de caja donde entró, si sigue abierta")
    public CobroVista anular(@PathVariable UUID id, @Valid @RequestBody AnulacionCobro s) {
        return cuentas.anularCobro(id, s.motivo(), s.cajaId());
    }

    @GetMapping("/clientes/{id}/estado-cuenta")
    @PreAuthorize("hasAuthority('VENTAS:CUENTAS')")
    @Operation(summary = "Estado de cuenta del cliente en un rango (por defecto, el mes en curso)")
    public CuentasCobrarServicio.EstadoCuenta estadoCuenta(@PathVariable UUID id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return cuentas.estadoCuenta(id, desde, hasta);
    }

    @GetMapping("/antiguedad")
    @PreAuthorize("hasAuthority('VENTAS:CUENTAS')")
    @Operation(summary = "Antigüedad de la deuda a una fecha de corte, por cliente y por tramo de días vencidos; sin "
            + "sedeId, la de las sedes del usuario")
    public CuentasCobrarServicio.Antiguedad antiguedad(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate corte,
            @RequestParam(required = false) UUID sedeId,
            @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "50") int tamano) {
        return cuentas.antiguedad(corte, sedeId, pagina, tamano);
    }
}
