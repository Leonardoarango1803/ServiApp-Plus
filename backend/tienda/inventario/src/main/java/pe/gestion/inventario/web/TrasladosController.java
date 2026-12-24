package pe.gestion.inventario.web;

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
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.inventario.servicio.TrasladosServicio;
import pe.gestion.inventario.servicio.TrasladosServicio.Despacho;
import pe.gestion.inventario.servicio.TrasladosServicio.Pedido;
import pe.gestion.inventario.servicio.TrasladosServicio.Perdida;
import pe.gestion.inventario.servicio.TrasladosServicio.Recepcion;
import pe.gestion.inventario.servicio.TrasladosServicio.SolicitudVista;
import pe.gestion.inventario.servicio.TrasladosServicio.TrasladoVista;

@RestController
@RequestMapping("/api/v1/inventario")
@RequiereModulo(Modulos.INVENTARIO)
@Tag(name = "Traslados entre sedes")
class TrasladosController {

    record MotivoSolicitud(String motivo) {}

    private final TrasladosServicio traslados;

    TrasladosController(TrasladosServicio traslados) {
        this.traslados = traslados;
    }

    @PostMapping("/traslados")
    @PreAuthorize("hasAuthority('INVENTARIO:TRASLADAR')")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Despacha mercadería a otra sede; con solicitudId atiende esa solicitud")
    public TrasladoVista despachar(@RequestBody Despacho d) {
        return traslados.despachar(d);
    }

    @PostMapping("/traslados/{id}/recepcion")
    @PreAuthorize("hasAuthority('INVENTARIO:RECIBIR')")
    @Operation(summary = "Recibe un traslado en un almacén de la sede de destino; las líneas no indicadas llegan completas")
    public TrasladoVista recibir(@PathVariable UUID id, @RequestBody(required = false) Recepcion r) {
        return traslados.recibir(id, r);
    }

    @PostMapping("/traslados/{id}/anulacion")
    @PreAuthorize("hasAuthority('INVENTARIO:TRASLADAR')")
    @Operation(summary = "Anula un traslado en tránsito: el stock vuelve al almacén de origen")
    public TrasladoVista anular(@PathVariable UUID id, @RequestBody(required = false) MotivoSolicitud m) {
        return traslados.anular(id, m == null ? null : m.motivo());
    }

    @GetMapping("/traslados")
    @PreAuthorize("hasAuthority('INVENTARIO:VER')")
    @Operation(summary = "Traslados que salen de las sedes del usuario o van hacia ellas")
    public List<TrasladoVista> listar(@RequestParam(required = false) String estado,
                                      @RequestParam(required = false) UUID sedeId,
                                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return traslados.listar(estado, sedeId, desde, hasta);
    }

    @GetMapping("/traslados/{id}")
    @PreAuthorize("hasAuthority('INVENTARIO:VER')")
    public TrasladoVista detalle(@PathVariable UUID id) {
        return traslados.detalle(id);
    }

    @GetMapping("/traslados/perdidas")
    @PreAuthorize("hasAuthority('INVENTARIO:VER')")
    @Operation(summary = "Lo despachado que no llegó, por fecha de recepción y sedes, valorizado al costo del despacho")
    public List<Perdida> perdidas(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                  @RequestParam(required = false) UUID sedeOrigenId,
                                  @RequestParam(required = false) UUID sedeDestinoId) {
        return traslados.perdidas(desde, hasta, sedeOrigenId, sedeDestinoId);
    }

    @PostMapping("/solicitudes-traslado")
    @PreAuthorize("hasAuthority('INVENTARIO:TRASLADAR')")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Pide mercadería a otra sede")
    public SolicitudVista pedir(@RequestBody Pedido p) {
        return traslados.pedir(p);
    }

    @GetMapping("/solicitudes-traslado")
    @PreAuthorize("hasAuthority('INVENTARIO:VER')")
    public List<SolicitudVista> solicitudes(@RequestParam(required = false) String estado,
                                            @RequestParam(required = false) UUID sedeId) {
        return traslados.solicitudes(estado, sedeId);
    }

    @PostMapping("/solicitudes-traslado/{id}/rechazo")
    @PreAuthorize("hasAuthority('INVENTARIO:TRASLADAR')")
    public SolicitudVista rechazar(@PathVariable UUID id, @RequestBody(required = false) MotivoSolicitud m) {
        return traslados.rechazar(id, m == null ? null : m.motivo());
    }

    @PostMapping("/solicitudes-traslado/{id}/cancelacion")
    @PreAuthorize("hasAuthority('INVENTARIO:TRASLADAR')")
    public SolicitudVista cancelar(@PathVariable UUID id) {
        return traslados.cancelar(id);
    }
}
