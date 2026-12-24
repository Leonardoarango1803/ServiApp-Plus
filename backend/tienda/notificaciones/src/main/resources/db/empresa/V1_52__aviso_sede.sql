-- Sede del origen de un aviso; vacía = de toda la empresa (solo la ven quienes tienen acceso a todas las sedes).
ALTER TABLE aviso ADD COLUMN sede_id UUID;
CREATE INDEX ix_aviso_sede ON aviso (sede_id) WHERE estado = 'ACTIVO';
