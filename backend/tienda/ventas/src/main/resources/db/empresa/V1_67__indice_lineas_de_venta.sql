-- Detalle, anulación, devolución y comprobante de una venta buscan sus líneas por la venta.
-- Cada índice va en su migración: juntos retendrían varias tablas y podrían cruzarse con una venta en curso.
CREATE INDEX ix_venta_linea_venta ON venta_linea (venta_id);
