package pe.gestion.finanzas.web;

import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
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
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.finanzas.servicio.AlquileresServicio;
import pe.gestion.finanzas.servicio.AlquileresServicio.CargoDatos;
import pe.gestion.finanzas.servicio.AlquileresServicio.CondonacionDatos;
import pe.gestion.finanzas.servicio.AlquileresServicio.ContratoDatos;
import pe.gestion.finanzas.servicio.AlquileresServicio.ContratoVista;
import pe.gestion.finanzas.servicio.AlquileresServicio.FinalizacionDatos;
import pe.gestion.finanzas.servicio.AlquileresServicio.GarantiaDatos;
import pe.gestion.finanzas.servicio.AlquileresServicio.ListaContratos;
import pe.gestion.finanzas.servicio.AlquileresServicio.Neto;
import pe.gestion.finanzas.servicio.AlquileresServicio.PagoDatos;
import pe.gestion.finanzas.servicio.AlquileresServicio.PagoVista;
import pe.gestion.finanzas.servicio.AlquileresServicio.RentaDatos;
import pe.gestion.finanzas.servicio.AlquileresServicio.ResultadoPago;
import pe.gestion.finanzas.servicio.AlquileresServicio.ServiciosDatos;
import pe.gestion.finanzas.servicio.AlquileresServicio.Vencimiento;

/** Contratos de alquiler cobrados y pagados: cuotas, servicios, cargos, mora, cobros, garantía y consultas. */
@RestController
@RequestMapping("/api/v1/alquileres")
@RequiereModulo(Modulos.FINANZAS)
@Tag(name = "Alquileres")
class AlquileresController {

    record Anulacion(String motivo, UUID cajaId) {}

    private final AlquileresServicio alquileres;

    AlquileresController(AlquileresServicio alquileres) {
        this.alquileres = alquileres;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('FINANZAS:VER')")
    @Operation(summary = "Contratos por dirección, estado y contraparte, con su deuda y próximo vencimiento")
    public ListaContratos listar(@RequestParam(required = false) String direccion,
                                 @RequestParam(required = false) String estado,
                                 @RequestParam(required = false) String contraparte,
                                 @RequestParam(required = false) UUID sedeId) {
        return alquileres.listar(direccion, estado, contraparte, sedeId);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('FINANZAS:GESTIONAR')")
    @Operation(summary = "Registra un contrato COBRADO o PAGADO (acepta Idempotency-Key)")
    public ResponseEntity<ContratoVista> registrar(@RequestBody ContratoDatos d,
            @RequestHeader(name = "Idempotency-Key", required = false) String clave) {
        var r = alquileres.registrar(d, clave);
        return ResponseEntity.status(r.repetido() ? HttpStatus.OK : HttpStatus.CREATED).body(r.contrato());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('FINANZAS:VER')")
    @Operation(summary = "Detalle: cuotas con renta, cargos y mora, cobros, garantía, servicios e historial")
    public ContratoVista consultar(@PathVariable UUID id) {
        return alquileres.consultar(id);
    }

    @PutMapping("/{id}/servicios")
    @PreAuthorize("hasAuthority('FINANZAS:GESTIONAR')")
    @Operation(summary = "Define los gastos fijos que el inquilino reembolsa (monto fijo o porcentaje)")
    public ContratoVista servicios(@PathVariable UUID id, @RequestBody ServiciosDatos d) {
        return alquileres.cambiarServicios(id, d);
    }

    @PutMapping("/{id}/renta")
    @PreAuthorize("hasAuthority('FINANZAS:GESTIONAR')")
    @Operation(summary = "Cambia la renta desde un mes sin pagos, guardando la anterior en el historial")
    public ContratoVista renta(@PathVariable UUID id, @RequestBody RentaDatos d) {
        return alquileres.ajustarRenta(id, d);
    }

    @PostMapping("/{id}/garantia")
    @PreAuthorize("hasAuthority('FINANZAS:OPERAR')")
    @Operation(summary = "Registra la garantía recibida (COBRADO) o entregada (PAGADO) con su origen")
    public ContratoVista garantia(@PathVariable UUID id, @RequestBody GarantiaDatos d) {
        return alquileres.registrarGarantia(id, d);
    }

    @PostMapping("/cuotas/{id}/cargos")
    @PreAuthorize("hasAuthority('FINANZAS:OPERAR')")
    @Operation(summary = "Agrega un cargo a una cuota")
    public ContratoVista agregarCargo(@PathVariable UUID id, @RequestBody CargoDatos d) {
        return alquileres.agregarCargo(id, d);
    }

    @DeleteMapping("/cargos/{id}")
    @PreAuthorize("hasAuthority('FINANZAS:OPERAR')")
    @Operation(summary = "Quita un cargo sin pagos")
    public ContratoVista quitarCargo(@PathVariable UUID id) {
        return alquileres.quitarCargo(id);
    }

    @PostMapping("/{id}/pagos")
    @PreAuthorize("hasAuthority('FINANZAS:OPERAR')")
    @Operation(summary = "Cobro (COBRADO) o pago (PAGADO) aplicado a la cuota más antigua; acepta Idempotency-Key")
    public ResponseEntity<ResultadoPago> pagar(@PathVariable UUID id, @RequestBody PagoDatos d,
            @RequestHeader(name = "Idempotency-Key", required = false) String clave) {
        var r = alquileres.pagar(id, d, clave);
        return ResponseEntity.status(r.repetido() ? HttpStatus.OK : HttpStatus.CREATED).body(r);
    }

    @PostMapping("/pagos/{id}/anulacion")
    @PreAuthorize("hasAuthority('FINANZAS:GESTIONAR')")
    @Operation(summary = "Anula un cobro o pago: devuelve los saldos y revierte el dinero en su origen")
    public PagoVista anularPago(@PathVariable UUID id, @RequestBody Anulacion a) {
        return alquileres.anularPago(id, a.motivo(), a.cajaId());
    }

    @PostMapping("/{id}/condonaciones")
    @PreAuthorize("hasAuthority('FINANZAS:GESTIONAR')")
    @Operation(summary = "Condona la mora de una cuota, total o parcialmente, con nota")
    public ContratoVista condonar(@PathVariable UUID id, @RequestBody CondonacionDatos d) {
        return alquileres.condonar(id, d);
    }

    @PostMapping("/{id}/finalizacion")
    @PreAuthorize("hasAuthority('FINANZAS:GESTIONAR')")
    @Operation(summary = "Finaliza el contrato y liquida la garantía: deuda, daños y devolución")
    public ContratoVista finalizar(@PathVariable UUID id, @RequestBody FinalizacionDatos d) {
        return alquileres.finalizar(id, d);
    }

    @PostMapping("/{id}/anulacion")
    @PreAuthorize("hasAuthority('FINANZAS:GESTIONAR')")
    @Operation(summary = "Anula un contrato registrado por error, sin cobros ni garantía")
    public ContratoVista anular(@PathVariable UUID id, @RequestBody Anulacion a) {
        return alquileres.anular(id, a.motivo());
    }

    @GetMapping("/vencimientos")
    @PreAuthorize("hasAuthority('FINANZAS:VER')")
    @Operation(summary = "Cuotas con saldo vencidas o que vencen en los próximos días, cobradas y pagadas")
    public List<Vencimiento> vencimientos(@RequestParam(required = false) Integer dias,
                                          @RequestParam(required = false) UUID sedeId) {
        return alquileres.vencimientos(dias, sedeId);
    }

    @GetMapping("/{id}/neto")
    @PreAuthorize("hasAuthority('FINANZAS:VER')")
    @Operation(summary = "Costo del local frente a lo que pagan sus subarriendos, por mes")
    public Neto neto(@PathVariable UUID id, @RequestParam YearMonth desde, @RequestParam YearMonth hasta) {
        return alquileres.neto(id, desde, hasta);
    }
}
