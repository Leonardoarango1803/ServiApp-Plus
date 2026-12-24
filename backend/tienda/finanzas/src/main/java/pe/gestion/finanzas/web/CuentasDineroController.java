package pe.gestion.finanzas.web;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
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
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.finanzas.servicio.CuentasServicio;
import pe.gestion.finanzas.servicio.CuentasServicio.AjusteDatos;
import pe.gestion.finanzas.servicio.CuentasServicio.AjusteVista;
import pe.gestion.finanzas.servicio.CuentasServicio.Anulacion;
import pe.gestion.finanzas.servicio.CuentasServicio.ConfirmacionDatos;
import pe.gestion.finanzas.servicio.CuentasServicio.ConsultaMovimientos;
import pe.gestion.finanzas.servicio.CuentasServicio.CuentaDatos;
import pe.gestion.finanzas.servicio.CuentasServicio.CuentaVista;
import pe.gestion.finanzas.servicio.CuentasServicio.LiquidacionVista;
import pe.gestion.finanzas.servicio.CuentasServicio.MedioDatos;
import pe.gestion.finanzas.servicio.CuentasServicio.MedioSinCuenta;
import pe.gestion.finanzas.servicio.CuentasServicio.MedioVista;
import pe.gestion.finanzas.servicio.CuentasServicio.MovimientoDatos;
import pe.gestion.finanzas.servicio.CuentasServicio.MovimientoVista;
import pe.gestion.finanzas.servicio.CuentasServicio.Posicion;
import pe.gestion.finanzas.servicio.CuentasServicio.RetiroDatos;
import pe.gestion.finanzas.servicio.CuentasServicio.RetiroVista;
import pe.gestion.finanzas.servicio.CuentasServicio.TrasladoDatos;
import pe.gestion.finanzas.servicio.CuentasServicio.TrasladoVista;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.Valid;

/** Cuentas de dinero: banco, billeteras y POS de tarjetas, con sus movimientos, liquidaciones y la posición. */
@RestController
@RequestMapping("/api/v1/cuentas-dinero")
@RequiereModulo(Modulos.FINANZAS)
@Tag(name = "Cuentas de dinero")
class CuentasDineroController {

    record EstadoSolicitud(@NotNull Boolean activo) {}

    private final CuentasServicio cuentas;

    CuentasDineroController(CuentasServicio cuentas) {
        this.cuentas = cuentas;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('FINANZAS:VER')")
    @Operation(summary = "Cuentas con su saldo y su monto por liquidar")
    public List<CuentaVista> listar(@RequestParam(required = false) UUID sedeId) {
        return cuentas.listar(sedeId);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('FINANZAS:VER')")
    public CuentaVista consultar(@PathVariable UUID id) {
        return cuentas.consultar(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('FINANZAS:GESTIONAR')")
    @Operation(summary = "Registra una cuenta BANCO, BILLETERA, TARJETA u OTRA con su saldo inicial")
    public CuentaVista registrar(@RequestBody CuentaDatos d) {
        return cuentas.registrar(d);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('FINANZAS:GESTIONAR')")
    public CuentaVista editar(@PathVariable UUID id, @RequestBody CuentaDatos d) {
        return cuentas.editar(id, d);
    }

    @PatchMapping("/{id}/estado")
    @PreAuthorize("hasAuthority('FINANZAS:GESTIONAR')")
    @Operation(summary = "Activa o desactiva la cuenta; desactivar exige saldo y monto por liquidar en cero")
    public CuentaVista activar(@PathVariable UUID id, @Valid @RequestBody EstadoSolicitud a) {
        return cuentas.activar(id, a.activo());
    }

    @GetMapping("/medios")
    @PreAuthorize("hasAuthority('FINANZAS:VER')")
    @Operation(summary = "Medios de pago asociados a cuentas, por empresa y por sede")
    public List<MedioVista> medios() {
        return cuentas.medios();
    }

    @PutMapping("/medios")
    @PreAuthorize("hasAuthority('FINANZAS:GESTIONAR')")
    @Operation(summary = "Asocia un medio de pago a una cuenta para la empresa o una sede; sin cuenta la quita")
    public List<MedioVista> asociar(@RequestBody MedioDatos d) {
        return cuentas.asociar(d);
    }

    @GetMapping("/medios/sin-cuenta")
    @PreAuthorize("hasAuthority('FINANZAS:VER')")
    @Operation(summary = "Medios de pago activos sin cuenta asociada en la sede")
    public List<MedioSinCuenta> sinCuenta(@RequestParam(required = false) UUID sedeId) {
        return cuentas.sinCuenta(sedeId);
    }

    @GetMapping("/{id}/movimientos")
    @PreAuthorize("hasAuthority('FINANZAS:VER')")
    @Operation(summary = "Movimientos de la cuenta con saldo acumulado y resumen por naturaleza")
    public ConsultaMovimientos movimientos(@PathVariable UUID id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return cuentas.movimientos(id, desde, hasta);
    }

    @PostMapping("/{id}/movimientos")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('FINANZAS:OPERAR')")
    @Operation(summary = "Ingreso o egreso manual con una categoría de las listas de caja")
    public MovimientoVista movimiento(@PathVariable UUID id, @RequestBody MovimientoDatos d) {
        return cuentas.registrarMovimiento(id, d);
    }

    @PostMapping("/movimientos/{id}/anulacion")
    @PreAuthorize("hasAuthority('FINANZAS:GESTIONAR')")
    @Operation(summary = "Anula un movimiento manual o un ajuste registrando su reversión")
    public MovimientoVista anularMovimiento(@PathVariable UUID id, @RequestBody Anulacion a) {
        return cuentas.anularMovimiento(id, a.motivo());
    }

    @PostMapping("/traslados")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('FINANZAS:OPERAR')")
    @Operation(summary = "Traslada dinero entre dos cuentas")
    public TrasladoVista trasladar(@RequestBody TrasladoDatos d) {
        return cuentas.trasladar(d);
    }

    @PostMapping("/retiros")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('FINANZAS:OPERAR')")
    @Operation(summary = "Retira dinero de una cuenta hacia la sesión de caja abierta")
    public RetiroVista retirar(@RequestBody RetiroDatos d) {
        return cuentas.retirar(d);
    }

    @PostMapping("/{id}/ajustes")
    @PreAuthorize("hasAuthority('FINANZAS:GESTIONAR')")
    @Operation(summary = "Ajusta el saldo de la cuenta al de su extracto a una fecha")
    public AjusteVista ajustar(@PathVariable UUID id, @RequestBody AjusteDatos d) {
        return cuentas.ajustar(id, d);
    }

    @GetMapping("/liquidaciones")
    @PreAuthorize("hasAuthority('FINANZAS:VER')")
    @Operation(summary = "Grupos de tarjeta por liquidar o confirmados, con el abono propuesto y su fecha esperada")
    public List<LiquidacionVista> liquidaciones(@RequestParam(required = false) String estado,
                                                @RequestParam(required = false) UUID cuentaId) {
        return cuentas.liquidaciones(estado, cuentaId);
    }

    @PostMapping("/liquidaciones/{id}/confirmacion")
    @PreAuthorize("hasAuthority('FINANZAS:OPERAR')")
    @Operation(summary = "Confirma el abono del POS con el monto y la fecha reales")
    public LiquidacionVista confirmar(@PathVariable UUID id, @RequestBody ConfirmacionDatos d) {
        return cuentas.confirmar(id, d);
    }

    @GetMapping("/posicion")
    @PreAuthorize("hasAuthority('FINANZAS:VER')")
    @Operation(summary = "Dinero de la empresa o de una sede: caja, fondo, cuentas y tarjeta por liquidar")
    public Posicion posicion(@RequestParam(required = false) UUID sedeId) {
        return cuentas.posicion(sedeId);
    }
}
