-- Últimas ventas de un cliente. La mayoría de las ventas no tiene cliente y queda fuera.
CREATE INDEX ix_venta_cliente ON venta (cliente_id, fecha_hora) WHERE cliente_id IS NOT NULL;
