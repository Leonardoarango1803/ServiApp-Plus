-- Plano de almacenes (visor 3D): medidas del almacén en metros y giro de cada ubicación en grados sobre el eje
-- vertical. La posición de una ubicación se mide desde su ubicación padre (o desde la esquina del almacén).
ALTER TABLE almacen ADD COLUMN ancho NUMERIC(10,3), ADD COLUMN alto NUMERIC(10,3), ADD COLUMN profundidad NUMERIC(10,3);
ALTER TABLE ubicacion ADD COLUMN giro NUMERIC(4,1) NOT NULL DEFAULT 0 CHECK (giro >= 0 AND giro < 360);
