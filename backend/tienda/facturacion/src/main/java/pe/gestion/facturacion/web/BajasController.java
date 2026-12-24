package pe.gestion.facturacion.web;

import java.time.OffsetDateTime;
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
import pe.gestion.facturacion.datos.ComunicacionBaja;
import pe.gestion.facturacion.servicio.BajasComprobantesServicio;
import pe.gestion.facturacion.servicio.BajasComprobantesServicio.BajaVista;

/** Baja de comprobantes aceptados (módulo FACTURACION, permiso FACTURACION:EMITIR). */
@RestController
@RequestMapping("/api/v1")
@RequiereModulo(Modulos.FACTURACION)
@PreAuthorize("hasAuthority('FACTURACION:EMITIR')")
@Tag(name = "Facturación electrónica")
class BajasController {

    record BajaSolicitud(String motivo) {}

    private final BajasComprobantesServicio bajas;

    BajasController(BajasComprobantesServicio bajas) {
        this.bajas = bajas;
    }

    @PostMapping("/comprobantes/{id}/baja")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Da de baja un comprobante aceptado con un motivo: una factura por comunicación de baja (se "
            + "envía ya), una boleta en el siguiente resumen diario; 422 BAJA_NO_PERMITIDA (no aceptado, con notas de "
            + "crédito o fuera de plazo: use una nota de crédito), 409 BAJA_EN_CURSO")
    public BajaVista solicitar(@PathVariable UUID id, @RequestBody(required = false) BajaSolicitud s) {
        ComunicacionBaja b = bajas.registrar(id, s == null ? null : s.motivo());
        if (!b.porResumen()) {
            bajas.enviar(b.id, OffsetDateTime.now());
        }
        return bajas.vista(b.id);
    }
}
