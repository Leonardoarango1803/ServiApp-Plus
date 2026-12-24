-- Adelantos al personal entregados desde la caja, pendientes de descontar en el pago

CREATE TABLE adelanto (
    id                  UUID PRIMARY KEY,
    empleado_id         UUID          NOT NULL REFERENCES empleado (id),
    fecha               DATE          NOT NULL,
    monto               NUMERIC(14,2) NOT NULL CHECK (monto > 0),
    saldo               NUMERIC(14,2) NOT NULL CHECK (saldo >= 0),
    movimiento_caja_id  UUID,
    estado              VARCHAR(20)   NOT NULL,
    creado_por          UUID,
    creado_en           TIMESTAMPTZ,
    modificado_por      UUID,
    modificado_en       TIMESTAMPTZ
);
CREATE INDEX ix_adelanto_empleado ON adelanto (empleado_id, estado);
