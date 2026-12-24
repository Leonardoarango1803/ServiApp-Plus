-- Caja y fondo: proveedor de los pagos y gastos que registran las compras

ALTER TABLE caja_movimiento ADD COLUMN proveedor VARCHAR(200);
ALTER TABLE caja_movimiento ADD COLUMN proveedor_id UUID;
ALTER TABLE fondo_movimiento ADD COLUMN proveedor_id UUID;
