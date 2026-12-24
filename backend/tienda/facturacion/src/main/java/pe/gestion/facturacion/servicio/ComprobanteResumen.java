package pe.gestion.facturacion.servicio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import pe.gestion.facturacion.datos.Comprobante;

/**
 * Vista breve de un comprobante: la responden la emisión manual, la emisión desde una venta y el reenvío. El detalle
 * completo (líneas, historial, QR) es de la consulta de comprobantes.
 */
public record ComprobanteResumen(UUID id, String tipo, String serie, long numero, String numeroCompleto, UUID sedeId,
                                 String origen, UUID ventaId, LocalDate fechaEmision, String clienteTipoDocumento,
                                 String clienteNumeroDocumento, String clienteNombre, BigDecimal gravadas,
                                 BigDecimal exoneradas, BigDecimal inafectas, BigDecimal igv, BigDecimal total,
                                 String formaPago, BigDecimal montoPendiente, String estado, boolean prueba,
                                 boolean fueraDePlazo, int intentos, OffsetDateTime proximoIntento, String ultimoError,
                                 String codigoRespuesta, String mensajeRespuesta) {

    public static ComprobanteResumen de(Comprobante c) {
        return new ComprobanteResumen(c.id, c.tipo, c.serie, c.numero, c.numeroCompleto(), c.sedeId, c.origen,
                c.ventaId, c.fechaEmision, c.clienteTipoDocumento, c.clienteNumeroDocumento, c.clienteNombre,
                c.gravadas, c.exoneradas, c.inafectas, c.igv, c.total, c.formaPago, c.montoPendiente, c.estado,
                c.prueba, c.fueraDePlazo, c.intentos, c.proximoIntento, c.ultimoError, c.codigoRespuesta,
                c.mensajeRespuesta);
    }
}
