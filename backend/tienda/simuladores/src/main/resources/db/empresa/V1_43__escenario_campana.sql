-- Escenarios de simulación de una campaña completa (tipo CAMPANA), vinculados a la campaña.
ALTER TABLE escenario_simulacion DROP CONSTRAINT escenario_simulacion_tipo_check;
ALTER TABLE escenario_simulacion ADD CONSTRAINT escenario_simulacion_tipo_check
    CHECK (tipo IN ('PROMOCION', 'PRECIO', 'CAMPANA'));
ALTER TABLE escenario_simulacion ADD COLUMN campana_id UUID REFERENCES campana (id);
CREATE INDEX ix_escenario_campana ON escenario_simulacion (campana_id) WHERE campana_id IS NOT NULL;
