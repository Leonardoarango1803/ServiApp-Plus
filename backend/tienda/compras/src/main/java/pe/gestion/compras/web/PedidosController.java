package pe.gestion.compras.web;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import pe.gestion.compartido.api.Pagina;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.compras.servicio.PedidosServicio;
import pe.gestion.compras.servicio.PedidosServicio.Decision;
import pe.gestion.compras.servicio.PedidosServicio.LineaDatos;
import pe.gestion.compras.servicio.PedidosServicio.LineaVista;
import pe.gestion.compras.servicio.PedidosServicio.PedidoVista;

/** Lista de faltantes por sede y pedidos: anotación, envío por WhatsApp, seguimiento, cierre y trazabilidad. */
@RestController
@RequestMapping("/api/v1/compras")
@RequiereModulo(Modulos.COMPRAS)
@Tag(name = "Pedidos de compra")
class PedidosController {

    record Cierre(List<Decision> decisiones) {}

    record Anulacion(@NotBlank String motivo) {}

    record Seleccion(List<UUID> productos) {}

    private final PedidosServicio pedidos;

    PedidosController(PedidosServicio pedidos) {
        this.pedidos = pedidos;
    }

    @GetMapping("/listas/{sedeId}")
    @PreAuthorize("hasAnyAuthority('COMPRAS:ANOTAR', 'COMPRAS:VER', 'COMPRAS:GESTIONAR')")
    @Operation(summary = "Lista de faltantes abierta de la sede (se crea vacía si no existe)")
    public PedidoVista lista(@PathVariable UUID sedeId) {
        return pedidos.lista(sedeId);
    }

    @PostMapping("/listas/{sedeId}/lineas")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('COMPRAS:ANOTAR')")
    @Operation(summary = "Anota un faltante en texto libre, con tallas, colores, precio de referencia y producto opcionales")
    public LineaVista anotar(@PathVariable UUID sedeId, @RequestBody LineaDatos d) {
        return pedidos.anotar(sedeId, d);
    }

    @PutMapping("/pedidos/lineas/{id}")
    @PreAuthorize("hasAuthority('COMPRAS:ANOTAR')")
    public LineaVista editarLinea(@PathVariable UUID id, @RequestBody LineaDatos d) {
        return pedidos.editarLinea(id, d);
    }

    @DeleteMapping("/pedidos/lineas/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('COMPRAS:ANOTAR')")
    @Operation(summary = "Quita una línea de la lista abierta; si viene de un pedido anterior se desiste con motivo")
    public void quitarLinea(@PathVariable UUID id, @RequestParam(required = false) String motivo) {
        pedidos.quitarLinea(id, motivo);
    }

    @GetMapping("/listas/{sedeId}/sugerencias")
    @PreAuthorize("hasAnyAuthority('COMPRAS:ANOTAR', 'COMPRAS:VER')")
    @Operation(summary = "Productos bajo su stock mínimo en la sede que aún no están en la lista")
    public List<PedidosServicio.Sugerencia> sugerencias(@PathVariable UUID sedeId) {
        return pedidos.sugerencias(sedeId);
    }

    @PostMapping("/listas/{sedeId}/sugerencias")
    @PreAuthorize("hasAuthority('COMPRAS:ANOTAR')")
    @Operation(summary = "Agrega a la lista las sugerencias elegidas, o todas si no se indican")
    public PedidoVista agregarSugerencias(@PathVariable UUID sedeId, @RequestBody(required = false) Seleccion s) {
        return pedidos.agregarSugerencias(sedeId, s == null ? null : s.productos());
    }

    @GetMapping("/listas/{sedeId}/recurrentes")
    @PreAuthorize("hasAnyAuthority('COMPRAS:ANOTAR', 'COMPRAS:VER', 'COMPRAS:GESTIONAR')")
    @Operation(summary = "Faltantes de la lista que ya estuvieron en dos o más pedidos")
    public List<LineaVista> recurrentes(@PathVariable UUID sedeId) {
        return pedidos.recurrentes(sedeId);
    }

    @PostMapping("/listas/{sedeId}/envio")
    @PreAuthorize("hasAuthority('COMPRAS:ANOTAR')")
    @Operation(summary = "Envía la lista como pedido numerado al dueño o a un proveedor y abre una lista nueva")
    public PedidoVista enviar(@PathVariable UUID sedeId,
                              @RequestBody(required = false) PedidosServicio.EnvioDatos d) {
        return pedidos.enviar(sedeId, d);
    }

    @GetMapping("/pedidos")
    @PreAuthorize("hasAnyAuthority('COMPRAS:VER', 'COMPRAS:GESTIONAR', 'COMPRAS:ANOTAR')")
    @Operation(summary = "Pedidos de la sede por estado y rango de fechas, con su avance")
    public Pagina<PedidoVista> consultar(@RequestParam(required = false) UUID sedeId,
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "50") int tamano) {
        return pedidos.consultar(sedeId, estado, desde, hasta, pagina, tamano);
    }

    @GetMapping("/pedidos/desistidos")
    @PreAuthorize("hasAnyAuthority('COMPRAS:VER', 'COMPRAS:GESTIONAR')")
    @Operation(summary = "Faltantes desistidos en un rango (por defecto, el mes en curso)")
    public List<PedidosServicio.Desistido> desistidos(@RequestParam(required = false) UUID sedeId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return pedidos.desistidos(sedeId, desde, hasta);
    }

    @GetMapping("/pedidos/{id}")
    @PreAuthorize("hasAnyAuthority('COMPRAS:VER', 'COMPRAS:GESTIONAR', 'COMPRAS:ANOTAR')")
    public PedidoVista detalle(@PathVariable UUID id) {
        return pedidos.detalle(id);
    }

    @GetMapping("/pedidos/{id}/mensaje")
    @PreAuthorize("hasAnyAuthority('COMPRAS:ANOTAR', 'COMPRAS:GESTIONAR', 'COMPRAS:VER')")
    @Operation(summary = "Texto del pedido para WhatsApp y enlace wa.me listo para abrir")
    public PedidosServicio.Mensaje mensaje(@PathVariable UUID id) {
        return pedidos.mensaje(id);
    }

    @GetMapping("/pedidos/{id}/resumen")
    @PreAuthorize("hasAnyAuthority('COMPRAS:ANOTAR', 'COMPRAS:GESTIONAR', 'COMPRAS:VER')")
    @Operation(summary = "Resumen del avance del pedido agrupado por estado, para WhatsApp")
    public PedidosServicio.Mensaje resumen(@PathVariable UUID id) {
        return pedidos.mensajeSeguimiento(id);
    }

    @PostMapping("/pedidos/lineas/{id}/marca")
    @PreAuthorize("hasAuthority('COMPRAS:GESTIONAR')")
    @Operation(summary = "Marca una línea como COMPRADO (cantidad y costo opcionales), NO_COMPRADO con motivo o PENDIENTE")
    public LineaVista marcar(@PathVariable UUID id, @RequestBody PedidosServicio.MarcaDatos d) {
        return pedidos.marcar(id, d);
    }

    @PostMapping("/pedidos/{id}/cierre")
    @PreAuthorize("hasAuthority('COMPRAS:GESTIONAR')")
    @Operation(summary = "Cierra el pedido decidiendo TRASLADAR o DESISTIR cada línea no comprada")
    public PedidoVista cerrar(@PathVariable UUID id, @RequestBody(required = false) Cierre c) {
        return pedidos.cerrar(id, c == null ? null : c.decisiones());
    }

    @PostMapping("/pedidos/{id}/anulacion")
    @PreAuthorize("hasAuthority('COMPRAS:GESTIONAR')")
    @Operation(summary = "Anula un pedido enviado sin marcas; sus líneas vuelven a la lista abierta")
    public PedidoVista anular(@PathVariable UUID id, @Valid @RequestBody Anulacion a) {
        return pedidos.anular(id, a.motivo());
    }

    @GetMapping("/pedidos/lineas/{id}/trazabilidad")
    @PreAuthorize("hasAnyAuthority('COMPRAS:VER', 'COMPRAS:GESTIONAR', 'COMPRAS:ANOTAR')")
    @Operation(summary = "Recorrido de un faltante por los pedidos hasta comprarse o desistirse")
    public PedidosServicio.Trazabilidad trazabilidad(@PathVariable UUID id) {
        return pedidos.trazabilidad(id);
    }
}
