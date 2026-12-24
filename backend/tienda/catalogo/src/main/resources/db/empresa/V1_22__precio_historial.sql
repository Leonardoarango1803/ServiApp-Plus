-- Precios y promociones: historial de cada cambio del precio base de un producto

CREATE TABLE producto_precio_historial (
    id             UUID PRIMARY KEY,
    producto_id    UUID          NOT NULL REFERENCES producto (id),
    anterior       NUMERIC(14,2),
    nuevo          NUMERIC(14,2) NOT NULL,
    origen         VARCHAR(20)   NOT NULL CHECK (origen IN ('CATALOGO', 'CAMBIO', 'PROGRAMADO', 'LOTE')),
    motivo         VARCHAR(300),
    usuario_id     UUID,
    registrado_en  TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX ix_precio_historial_producto ON producto_precio_historial (producto_id, registrado_en);
