-- Sedes con cuyas ventas se calculó un escenario; vacío = todas las de la empresa, como los guardados hasta ahora.
ALTER TABLE escenario_simulacion ADD COLUMN sedes JSONB;
