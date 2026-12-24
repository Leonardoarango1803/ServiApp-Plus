-- Reservas de stock (tienda web y, luego, pagos en línea). No mueven el kárdex: el disponible es el stock menos las
-- reservas vigentes, y una reserva deja de contar apenas pasa su hora.
CREATE TABLE reserva_stock (
    id           UUID PRIMARY KEY,
    referencia   VARCHAR(60)   NOT NULL,
    producto_id  UUID          NOT NULL,
    almacen_id   UUID          NOT NULL,
    cantidad     NUMERIC(14,3) NOT NULL CHECK (cantidad > 0),
    vence_en     TIMESTAMPTZ   NOT NULL,
    creado_en    TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX ix_reserva_stock_referencia ON reserva_stock (referencia);
CREATE INDEX ix_reserva_stock_producto ON reserva_stock (almacen_id, producto_id, vence_en);
