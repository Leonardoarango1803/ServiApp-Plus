package pe.gestion.pagos.web;

import java.math.BigDecimal;
import java.time.LocalDate;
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
import pe.gestion.compartido.api.CobrosEnLinea.Reembolsado;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.pagos.servicio.ConciliacionServicio;
import pe.gestion.pagos.servicio.ConciliacionServicio.CobroVista;
import pe.gestion.pagos.servicio.ConciliacionServicio.Conciliacion;
import pe.gestion.pagos.servicio.ReembolsosServicio;

/** Cobros en línea: conciliación, detalle y reembolsos (módulo PAGOS_EN_LINEA). */
@RestController
@RequestMapping("/api/v1/cobros-en-linea")
@RequiereModulo(Modulos.PAGOS_EN_LINEA)
@Tag(name = "Pagos en línea")
class CobrosEnLineaController {

    record ResolucionSolicitud(Boolean devuelto, String referencia, String motivo) {}

    record ReembolsoSolicitud(BigDecimal monto, String motivo, String referencia) {}

    private final ConciliacionServicio conciliacion;
    private final ReembolsosServicio reembolsos;

    CobrosEnLineaController(ConciliacionServicio conciliacion, ReembolsosServicio reembolsos) {
        this.conciliacion = conciliacion;
        this.reembolsos = reembolsos;
    }

    @GetMapping("/conciliacion")
    @PreAuthorize("hasAuthority('PAGOS_EN_LINEA:VER')")
    @Operation(summary = "Cobros del período con comisión, reembolsos y neto, y los totales cobrado, reembolsado, "
            + "comisión y neto; filtra por estado, pasarela y modo")
    public Conciliacion conciliacion(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                     @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                     @RequestParam(required = false) String estado,
                                     @RequestParam(required = false) String pasarela,
                                     @RequestParam(required = false) String modo) {
        return conciliacion.conciliar(desde, hasta, estado, pasarela, modo);
    }

    @GetMapping("/{cobroId}")
    @PreAuthorize("hasAuthority('PAGOS_EN_LINEA:VER')")
    @Operation(summary = "Detalle del cobro con su historial y sus reembolsos")
    public CobroVista obtener(@PathVariable UUID cobroId) {
        return conciliacion.obtener(cobroId);
    }

    @PostMapping("/{cobroId}/reembolsos")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('PAGOS_EN_LINEA:REEMBOLSAR')")
    @Operation(summary = "Reembolso total (sin monto) o parcial con motivo; manual con referencia si la pasarela no "
            + "lo hace; 422 REEMBOLSO_EXCEDIDO, 502 REEMBOLSO_RECHAZADO, 409 REEMBOLSO_PENDIENTE si la pasarela no "
            + "confirma o ya hay uno sin confirmar")
    public Reembolsado reembolsar(@PathVariable UUID cobroId, @RequestBody ReembolsoSolicitud s) {
        return reembolsos.reembolsar(cobroId, s.monto(), s.motivo(), s.referencia());
    }

    @PostMapping("/{cobroId}/reembolsos/{reembolsoId}/resolucion")
    @PreAuthorize("hasAuthority('PAGOS_EN_LINEA:REEMBOLSAR')")
    @Operation(summary = "Cierra a mano un reembolso sin confirmar por más de 10 minutos: devuelto con su referencia, "
            + "o no devuelto con el motivo; si la pasarela tiene la respuesta, vale esa")
    public Reembolsado resolver(@PathVariable UUID cobroId, @PathVariable UUID reembolsoId,
                                @RequestBody ResolucionSolicitud s) {
        return reembolsos.resolver(cobroId, reembolsoId, s.devuelto(), s.referencia(), s.motivo());
    }
}
