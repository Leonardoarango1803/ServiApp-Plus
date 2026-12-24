-- Simuladores: escenarios guardados de promociones y cambios de precio

CREATE TABLE escenario_simulacion (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    nombre          VARCHAR(120) NOT NULL,
    tipo            VARCHAR(20)  NOT NULL CHECK (tipo IN ('PROMOCION', 'PRECIO')),
    datos           JSONB        NOT NULL,
    resultado       JSONB        NOT NULL,
    promocion_id    UUID,
    desde_precio    DATE,
    creado_por      UUID,
    creado_en       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    modificado_por  UUID,
    modificado_en   TIMESTAMPTZ
);
CREATE INDEX ix_escenario_creado ON escenario_simulacion (creado_en DESC);
