-- Canal de la venta: MOSTRADOR para las registradas en el sistema, y WHATSAPP o WEB para las que entregan un pedido de
-- la tienda web. Las ventas existentes quedan como MOSTRADOR.
ALTER TABLE venta ADD COLUMN canal VARCHAR(10) NOT NULL DEFAULT 'MOSTRADOR'
    CONSTRAINT ck_venta_canal CHECK (canal IN ('MOSTRADOR', 'WHATSAPP', 'WEB'));
CREATE INDEX ix_venta_canal ON venta (canal);
