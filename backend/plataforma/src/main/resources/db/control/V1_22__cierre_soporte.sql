-- Motivo del cierre de un acceso de soporte (por ejemplo, el operador fue desactivado).
ALTER TABLE plataforma.acceso_soporte ADD COLUMN motivo_cierre VARCHAR(40);
