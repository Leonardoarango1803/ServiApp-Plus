-- Precio propio opcional de un producto en una sede. Sin fila, en la sede rige el precio base (producto.precio).
CREATE TABLE precio_sede (
    producto_id     UUID          NOT NULL REFERENCES producto (id),
    sede_id         UUID          NOT NULL REFERENCES sede (id),
    precio          NUMERIC(14,2) NOT NULL CHECK (precio > 0),
    modificado_por  UUID,
    modificado_en   TIMESTAMPTZ   NOT NULL DEFAULT now(),
    PRIMARY KEY (producto_id, sede_id)
);
CREATE INDEX ix_precio_sede_sede ON precio_sede (sede_id);

-- Historial: sede_id vacío = precio base; nuevo vacío = se quitó el precio de la sede.
ALTER TABLE producto_precio_historial ADD COLUMN sede_id UUID;
ALTER TABLE producto_precio_historial ALTER COLUMN nuevo DROP NOT NULL;
ALTER TABLE producto_precio_historial ADD CONSTRAINT ck_precio_historial_nuevo
    CHECK (nuevo IS NOT NULL OR sede_id IS NOT NULL);
CREATE INDEX ix_precio_historial_sede ON producto_precio_historial (producto_id, sede_id, registrado_en);

-- Cambios programados y lotes para una sede (vacío = precio base).
ALTER TABLE precio_lote ADD COLUMN sede_id UUID;
ALTER TABLE precio_programado ADD COLUMN sede_id UUID;
DROP INDEX ux_precio_programado_pendiente;
CREATE UNIQUE INDEX ux_precio_programado_pendiente ON precio_programado
    (producto_id, coalesce(sede_id, '00000000-0000-0000-0000-000000000000'), desde) WHERE estado = 'PENDIENTE';
