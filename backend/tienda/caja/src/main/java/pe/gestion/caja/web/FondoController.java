package pe.gestion.caja.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.caja.servicio.FondoServicio;
import pe.gestion.caja.servicio.FondoServicio.ApartadoVista;
import pe.gestion.caja.servicio.FondoServicio.MovimientoVista;
import pe.gestion.caja.servicio.SesionesServicio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;

/** Fondo de guardado: saldo, apartados con meta, entradas, salidas y traspasos (módulo CAJA). */
@RestController
@RequestMapping("/api/v1/fondo-guardado")
@RequiereModulo(Modulos.CAJA)
@Tag(name = "Fondo de guardado")
class FondoController {

    record ApartadoSolicitud(UUID sedeId, String nombre, BigDecimal meta, LocalDate fechaObjetivo) {}

    private final FondoServicio fondo;
    private final SesionesServicio sesiones;

    FondoController(FondoServicio fondo, SesionesServicio sesiones) {
        this.fondo = fondo;
        this.sesiones = sesiones;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('CAJA:VER')")
    @Operation(summary = "Saldo general, apartados (avance y aporte sugerido) y saldo total del fondo de la sede")
    public FondoServicio.FondoVista consultar(@RequestParam(required = false) UUID sedeId) {
        return fondo.consultar(sedeId);
    }

    @GetMapping("/movimientos")
    @PreAuthorize("hasAuthority('CAJA:VER')")
    @Operation(summary = "Movimientos del fondo por rango de fechas con el resumen de salidas por naturaleza")
    public FondoServicio.Consulta movimientos(@RequestParam(required = false) UUID sedeId,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return fondo.movimientos(sedeId, desde, hasta);
    }

    @PostMapping("/entradas")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CAJA:OPERAR')")
    public MovimientoVista entrada(@RequestBody FondoServicio.EntradaDatos s) {
        return fondo.entrada(s);
    }

    @PostMapping("/salidas")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CAJA:OPERAR')")
    @Operation(summary = "Salida con categoría: depósito (banco y número de operación), mercadería, gasto o retiro del dueño")
    public MovimientoVista salida(@RequestBody FondoServicio.SalidaDatos s) {
        return fondo.salida(s);
    }

    @PostMapping("/traspasos")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CAJA:CONFIGURAR')")
    @Operation(summary = "Traspasa saldo entre el saldo general y los apartados (sin apartado = saldo general)")
    public List<MovimientoVista> traspasar(@RequestBody FondoServicio.TraspasoDatos s) {
        return fondo.traspasar(s);
    }

    @PostMapping("/pases-a-caja")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CAJA:OPERAR') and hasAuthority('CAJA:SUPERVISAR')")
    @Operation(summary = "Pasa dinero del saldo general o de un apartado a una sesión abierta de la sede, en una sola "
            + "operación: salida del fondo e ingreso en la caja, los dos TRASLADO")
    public SesionesServicio.PaseVista pasarACaja(@RequestBody SesionesServicio.PaseDatos s) {
        return sesiones.pasarDesdeFondo(s);
    }

    @PostMapping("/apartados")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CAJA:CONFIGURAR')")
    public ApartadoVista crearApartado(@RequestBody ApartadoSolicitud s) {
        return fondo.crearApartado(s.sedeId(), s.nombre(), s.meta(), s.fechaObjetivo());
    }

    @PostMapping("/apartados/{id}/cierre")
    @PreAuthorize("hasAuthority('CAJA:CONFIGURAR')")
    public ApartadoVista cerrarApartado(@PathVariable UUID id) {
        return fondo.cerrarApartado(id);
    }
}
