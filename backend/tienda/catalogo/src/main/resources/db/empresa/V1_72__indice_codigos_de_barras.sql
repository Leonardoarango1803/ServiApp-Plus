-- Cada carga de un producto trae sus códigos de barras.
CREATE INDEX ix_producto_codigo_barras_producto ON producto_codigo_barras (producto_id);
