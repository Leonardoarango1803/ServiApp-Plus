-- Detalle y anulación de una venta, y el resumen, buscan sus pagos por la venta.
CREATE INDEX ix_venta_pago_venta ON venta_pago (venta_id);
