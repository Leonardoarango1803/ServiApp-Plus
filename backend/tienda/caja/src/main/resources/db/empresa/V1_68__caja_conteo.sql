-- Cambio proteger-arqueo-y-fondo (issue #25): conteos del efectivo de una sesión, antes de cerrarla. Cada conteo guarda
-- lo que debía haber en ese momento. Solo se insertan filas: un conteo no se edita ni se borra.
CREATE TABLE caja_conteo (
    id          UUID PRIMARY KEY,
    sesion_id   UUID          NOT NULL REFERENCES caja_sesion (id),
    numero      INTEGER       NOT NULL CHECK (numero > 0),
    contado     NUMERIC(14,2) NOT NULL CHECK (contado >= 0),
    desglose    JSONB,
    esperado    NUMERIC(14,2) NOT NULL,
    usuario_id  UUID          NOT NULL,
    fecha_hora  TIMESTAMPTZ   NOT NULL,
    CONSTRAINT ux_caja_conteo_numero UNIQUE (sesion_id, numero)
);
