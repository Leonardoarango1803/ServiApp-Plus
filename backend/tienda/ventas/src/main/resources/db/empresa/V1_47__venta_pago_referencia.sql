-- Referencia del pago (el cobro en línea de un pedido pagado), que fija el pago en la venta.
ALTER TABLE venta_pago ADD COLUMN referencia VARCHAR(80);
