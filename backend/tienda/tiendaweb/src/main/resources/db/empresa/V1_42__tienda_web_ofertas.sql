-- La tienda pública puede mostrar las unidades restantes del cupo de las ofertas relámpago.
ALTER TABLE tienda_web ADD COLUMN mostrar_cupo BOOLEAN NOT NULL DEFAULT FALSE;
