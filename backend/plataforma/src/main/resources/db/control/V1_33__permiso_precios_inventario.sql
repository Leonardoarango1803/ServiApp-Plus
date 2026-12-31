-- Permiso propio para poner costo y precio en la ficha de un producto. El Administrador lo recibe al sincronizar los módulos.

INSERT INTO plataforma.modulo_permiso (modulo, permiso) VALUES ('INVENTARIO', 'INVENTARIO:PRECIOS');
