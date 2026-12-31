-- Conteos de efectivo de una sesión abierta. Solo se insertan filas: el primero queda a la vista aunque se cuente otra vez.
CREATE TABLE caja_conteo (
    id           UUID PRIMARY KEY,
    sesion_id    UUID          NOT NULL REFERENCES caja_sesion (id),
    orden        INTEGER       NOT NULL,
    contado      NUMERIC(14,2) NOT NULL CHECK (contado >= 0),
    desglose     JSONB,
    esperado     NUMERIC(14,2) NOT NULL,
    usuario_id   UUID          NOT NULL,
    fecha_hora   TIMESTAMPTZ   NOT NULL,
    UNIQUE (sesion_id, orden)
);
