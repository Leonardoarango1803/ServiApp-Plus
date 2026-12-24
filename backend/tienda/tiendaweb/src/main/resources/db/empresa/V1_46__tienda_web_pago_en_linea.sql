-- Pago en línea en el canal WEB: tiempo para pagar de la tienda y estados del pedido que espera el cobro.
ALTER TABLE tienda_web ADD COLUMN pago_en_linea BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE tienda_web ADD COLUMN minutos_pago INTEGER NOT NULL DEFAULT 30 CHECK (minutos_pago BETWEEN 10 AND 60);

ALTER TABLE pedido_web ALTER COLUMN estado TYPE VARCHAR(20);
ALTER TABLE pedido_web ADD COLUMN pago_en_linea BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE pedido_web ADD COLUMN cobro_id UUID;
ALTER TABLE pedido_web ADD COLUMN pagado_en TIMESTAMPTZ;
