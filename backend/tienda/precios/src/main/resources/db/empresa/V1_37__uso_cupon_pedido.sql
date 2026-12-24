-- Uso de cupón reservado por un pedido web entre la confirmación y la entrega: identificador propio, venta opcional
-- y referencia del pedido. El conteo de usos sigue siendo el de anulado = false.
ALTER TABLE uso_cupon ADD COLUMN id UUID;
UPDATE uso_cupon SET id = venta_id;
ALTER TABLE uso_cupon DROP CONSTRAINT uso_cupon_pkey;
ALTER TABLE uso_cupon ALTER COLUMN id SET NOT NULL;
ALTER TABLE uso_cupon ADD PRIMARY KEY (id);
ALTER TABLE uso_cupon ALTER COLUMN venta_id DROP NOT NULL;
ALTER TABLE uso_cupon ADD COLUMN pedido_ref VARCHAR(60);
ALTER TABLE uso_cupon ADD CONSTRAINT ck_uso_cupon_origen CHECK (venta_id IS NOT NULL OR pedido_ref IS NOT NULL);
CREATE UNIQUE INDEX ux_uso_cupon_venta ON uso_cupon (venta_id) WHERE venta_id IS NOT NULL;
CREATE INDEX ix_uso_cupon_pedido ON uso_cupon (pedido_ref) WHERE pedido_ref IS NOT NULL;
