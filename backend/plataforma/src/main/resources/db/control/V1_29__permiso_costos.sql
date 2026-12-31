-- Cambio permiso-costos-y-ganancia (#30): ver costos y ganancia en los reportes, el comparativo de sedes y la
-- rentabilidad. Cuelga de INVENTARIO porque toda fuente con costos depende de ese módulo. No se reparte a los roles
-- existentes: el rol de administración lo toma del catálogo y los demás lo reciben cuando la empresa lo decida.
INSERT INTO plataforma.modulo_permiso (modulo, permiso) VALUES ('INVENTARIO', 'INVENTARIO:COSTOS');
