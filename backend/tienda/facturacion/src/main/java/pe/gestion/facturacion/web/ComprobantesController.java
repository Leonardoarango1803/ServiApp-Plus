package pe.gestion.facturacion.web;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.facturacion.servicio.ComprobanteResumen;
import pe.gestion.facturacion.servicio.ComprobantesServicio;
import pe.gestion.facturacion.servicio.ComprobantesServicio.EmisionManual;
import pe.gestion.facturacion.servicio.EmisionDeVentas;

/** Emisión de comprobantes (manual y desde una venta) y reenvío (módulo FACTURACION, permiso FACTURACION:EMITIR). */
@RestController
@RequestMapping("/api/v1")
@RequiereModulo(Modulos.FACTURACION)
@PreAuthorize("hasAuthority('FACTURACION:EMITIR')")
@Tag(name = "Facturación electrónica")
class ComprobantesController {

    record TipoSolicitud(String tipo) {}

    private final ComprobantesServicio comprobantes;
    private final EmisionDeVentas ventas;

    ComprobantesController(ComprobantesServicio comprobantes, EmisionDeVentas ventas) {
        this.comprobantes = comprobantes;
        this.ventas = ventas;
    }

    @PostMapping("/comprobantes")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Emite una boleta o factura manual, sin venta ni efectos en stock, caja o reportes; "
            + "400 fecha futura, 422 FUERA_DE_PLAZO, CLIENTE_SIN_RUC, COMPRADOR_REQUERIDO, FACTURA_NO_PERMITIDA, "
            + "SIN_CUENTA o SIN_SERIE")
    public ComprobanteResumen emitir(@RequestBody EmisionManual s) {
        return comprobantes.emitirManual(s);
    }

    @PostMapping("/comprobantes/{id}/reenvio")
    @Operation(summary = "Reenvía ya un comprobante PENDIENTE; 409 COMPROBANTE_NO_PENDIENTE")
    public ComprobanteResumen reenviar(@PathVariable UUID id) {
        return comprobantes.reenviar(id);
    }

    @PostMapping("/ventas/{ventaId}/comprobante")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Emite el comprobante de una venta por emitir o con su comprobante rechazado o dado de baja; "
            + "409 COMPROBANTE_VIGENTE, 422 FUERA_DE_PLAZO y las reglas del comprobante")
    public ComprobanteResumen emitirDeVenta(@PathVariable UUID ventaId, @RequestBody(required = false) TipoSolicitud s) {
        return ComprobanteResumen.de(ventas.emitirDespues(ventaId, s == null ? null : s.tipo()));
    }
}
