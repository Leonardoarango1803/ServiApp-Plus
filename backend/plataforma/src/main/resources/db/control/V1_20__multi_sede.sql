-- Gestión multi-sede: acceso a todas las sedes y traslados entre sedes.
-- El rol Administrador recibe los permisos nuevos al sincronizar los módulos de cada empresa.
INSERT INTO plataforma.modulo_permiso (modulo, permiso) VALUES
    ('CONFIGURACION', 'CONFIGURACION:TODAS_LAS_SEDES'),
    ('INVENTARIO', 'INVENTARIO:TRASLADAR'),
    ('INVENTARIO', 'INVENTARIO:RECIBIR');
