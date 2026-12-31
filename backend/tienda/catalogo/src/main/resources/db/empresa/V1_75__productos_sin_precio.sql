-- Un producto o un modelo sin precio guarda 0 y lleva la marca. Un precio 0 sin la marca es un precio puesto.
ALTER TABLE producto ADD COLUMN sin_precio BOOLEAN NOT NULL DEFAULT false;
ALTER TABLE modelo ADD COLUMN sin_precio BOOLEAN NOT NULL DEFAULT false;

-- Los que hoy están en 0 y nunca se vendieron quedan sin precio; los que ya se vendieron conservan el 0.
UPDATE modelo m SET sin_precio = true
 WHERE m.precio = 0
   AND NOT EXISTS (SELECT 1 FROM producto p JOIN venta_linea l ON l.producto_id = p.id WHERE p.modelo_id = m.id);
UPDATE producto p SET sin_precio = true, precio_propio = false
 WHERE p.precio = 0
   AND NOT EXISTS (SELECT 1 FROM venta_linea l WHERE l.producto_id = p.id);

ALTER TABLE producto ADD CONSTRAINT ck_producto_sin_precio CHECK (NOT sin_precio OR (precio = 0 AND NOT precio_propio));
ALTER TABLE modelo ADD CONSTRAINT ck_modelo_sin_precio CHECK (NOT sin_precio OR precio = 0);
