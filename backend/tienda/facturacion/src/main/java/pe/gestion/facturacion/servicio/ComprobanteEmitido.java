package pe.gestion.facturacion.servicio;

import java.util.UUID;

/**
 * Evento interno: se emitió un comprobante en la transacción en curso. Tras su commit, {@link PrimerEnvio} intenta el
 * primer envío al proveedor en otro hilo; si falla, queda para el proceso programado.
 */
public record ComprobanteEmitido(UUID empresaId, UUID comprobanteId) {}
