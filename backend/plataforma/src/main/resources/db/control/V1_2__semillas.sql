-- Semillas de la plataforma: rubros, módulos, permisos, planes, parámetros y listas globales

INSERT INTO plataforma.rubro (codigo, nombre) VALUES
    ('GENERAL', 'General'),
    ('MULTIRUBRO', 'Tienda multirubro'),
    ('BODEGA', 'Bodega / minimarket'),
    ('FERRETERIA', 'Ferretería');

INSERT INTO plataforma.modulo (codigo, nombre, descripcion, base) VALUES
    ('CONFIGURACION', 'Configuración', 'Usuarios, roles, sedes, parámetros y módulos de la empresa', TRUE),
    ('INVENTARIO', 'Inventario', 'Catálogo de productos, movimientos de mercadería y kárdex', FALSE),
    ('ALMACENES', 'Almacenes', 'Almacenes secundarios y ubicaciones (zonas, estantes, góndolas)', FALSE),
    ('VENTAS', 'Ventas', 'Reporte diario o ventas detalladas por unidad', FALSE),
    ('PERSONAL', 'Personal', 'Empleados, puestos, turnos y horarios', FALSE);

INSERT INTO plataforma.modulo_dependencia (modulo, depende_de) VALUES
    ('ALMACENES', 'INVENTARIO'),
    ('VENTAS', 'INVENTARIO');

INSERT INTO plataforma.modulo_permiso (modulo, permiso) VALUES
    ('CONFIGURACION', 'CONFIGURACION:USUARIOS'),
    ('CONFIGURACION', 'CONFIGURACION:ROLES'),
    ('CONFIGURACION', 'CONFIGURACION:PARAMETROS'),
    ('CONFIGURACION', 'CONFIGURACION:MODULOS'),
    ('CONFIGURACION', 'CONFIGURACION:SEDES'),
    ('INVENTARIO', 'INVENTARIO:VER'),
    ('INVENTARIO', 'INVENTARIO:EDITAR'),
    ('INVENTARIO', 'INVENTARIO:INGRESAR'),
    ('INVENTARIO', 'INVENTARIO:SALIDA'),
    ('INVENTARIO', 'INVENTARIO:TRANSFERIR'),
    ('INVENTARIO', 'INVENTARIO:AJUSTAR'),
    ('INVENTARIO', 'INVENTARIO:REVERTIR'),
    ('ALMACENES', 'ALMACENES:VER'),
    ('ALMACENES', 'ALMACENES:EDITAR'),
    ('VENTAS', 'VENTAS:VER'),
    ('VENTAS', 'VENTAS:CREAR'),
    ('VENTAS', 'VENTAS:ANULAR'),
    ('VENTAS', 'VENTAS:REPORTE'),
    ('VENTAS', 'VENTAS:CONFIGURAR'),
    ('VENTAS', 'VENTAS:CLIENTES'),
    ('PERSONAL', 'PERSONAL:VER'),
    ('PERSONAL', 'PERSONAL:EDITAR'),
    ('PERSONAL', 'PERSONAL:HORARIOS');

INSERT INTO plataforma.plan (id, codigo, nombre, precio, duracion_dias, es_prueba) VALUES
    ('00000000-0000-0000-0000-000000000001', 'PRUEBA', 'Prueba gratuita', 0, 30, TRUE),
    ('00000000-0000-0000-0000-000000000002', 'BASICO', 'Básico', 49.90, 30, FALSE),
    ('00000000-0000-0000-0000-000000000003', 'PRO', 'Profesional', 99.90, 30, FALSE);

INSERT INTO plataforma.plan_modulo (plan_id, modulo) VALUES
    ('00000000-0000-0000-0000-000000000001', 'CONFIGURACION'),
    ('00000000-0000-0000-0000-000000000001', 'INVENTARIO'),
    ('00000000-0000-0000-0000-000000000001', 'ALMACENES'),
    ('00000000-0000-0000-0000-000000000001', 'VENTAS'),
    ('00000000-0000-0000-0000-000000000001', 'PERSONAL'),
    ('00000000-0000-0000-0000-000000000002', 'CONFIGURACION'),
    ('00000000-0000-0000-0000-000000000002', 'INVENTARIO'),
    ('00000000-0000-0000-0000-000000000002', 'VENTAS'),
    ('00000000-0000-0000-0000-000000000003', 'CONFIGURACION'),
    ('00000000-0000-0000-0000-000000000003', 'INVENTARIO'),
    ('00000000-0000-0000-0000-000000000003', 'ALMACENES'),
    ('00000000-0000-0000-0000-000000000003', 'VENTAS'),
    ('00000000-0000-0000-0000-000000000003', 'PERSONAL');

INSERT INTO plataforma.plan_limite (plan_id, recurso, maximo) VALUES
    ('00000000-0000-0000-0000-000000000001', 'USUARIOS', 3),
    ('00000000-0000-0000-0000-000000000001', 'ALMACENES', 3),
    ('00000000-0000-0000-0000-000000000001', 'PRODUCTOS', 500),
    ('00000000-0000-0000-0000-000000000002', 'USUARIOS', 3),
    ('00000000-0000-0000-0000-000000000002', 'ALMACENES', 2),
    ('00000000-0000-0000-0000-000000000002', 'PRODUCTOS', 2000),
    ('00000000-0000-0000-0000-000000000003', 'USUARIOS', 20),
    ('00000000-0000-0000-0000-000000000003', 'ALMACENES', 20),
    ('00000000-0000-0000-0000-000000000003', 'PRODUCTOS', 50000);

INSERT INTO plataforma.parametro_global (codigo, tipo_dato, valor, protegido, descripcion) VALUES
    ('TASA_IGV', 'DECIMAL', '0.18', FALSE, 'Tasa del IGV'),
    ('UIT', 'DECIMAL', '5350', TRUE, 'Unidad Impositiva Tributaria vigente (actualizar cada año)'),
    ('MONEDA', 'TEXTO', 'PEN', FALSE, 'Moneda de operación'),
    ('ZONA_HORARIA', 'TEXTO', 'America/Lima', FALSE, 'Zona horaria'),
    ('PERMITIR_STOCK_NEGATIVO', 'BOOLEANO', 'false', FALSE, 'Permite salidas y ventas que dejan stock negativo'),
    ('MODO_VENTAS', 'TEXTO', 'DETALLADO', FALSE, 'REPORTE_DIARIO, DETALLADO o AMBOS');

INSERT INTO plataforma.lista_valor_global (id, lista, codigo, nombre, orden, atributos, rubro) VALUES
    (gen_random_uuid(), 'MEDIO_PAGO', 'EFECTIVO', 'Efectivo', 1, NULL, NULL),
    (gen_random_uuid(), 'MEDIO_PAGO', 'YAPE', 'Yape', 2, NULL, NULL),
    (gen_random_uuid(), 'MEDIO_PAGO', 'TARJETA', 'Tarjeta', 3, NULL, NULL),
    (gen_random_uuid(), 'MEDIO_PAGO', 'A_CUENTA', 'A cuenta', 4, '{"aCuenta": true}', NULL),
    (gen_random_uuid(), 'TIPO_DOCUMENTO', 'DNI', 'DNI', 1, NULL, NULL),
    (gen_random_uuid(), 'TIPO_DOCUMENTO', 'RUC', 'RUC', 2, NULL, NULL),
    (gen_random_uuid(), 'TIPO_DOCUMENTO', 'CE', 'Carné de extranjería', 3, NULL, NULL),
    (gen_random_uuid(), 'TIPO_DOCUMENTO', 'PASAPORTE', 'Pasaporte', 4, NULL, NULL),
    (gen_random_uuid(), 'UNIDAD_MEDIDA', 'UND', 'Unidad', 1, NULL, NULL),
    (gen_random_uuid(), 'CATEGORIA_GASTO', 'SERVICIOS', 'Servicios básicos', 1, NULL, NULL),
    (gen_random_uuid(), 'CATEGORIA_GASTO', 'ALQUILER', 'Alquiler', 2, NULL, NULL),
    (gen_random_uuid(), 'CATEGORIA_GASTO', 'OTROS', 'Otros', 3, NULL, NULL),
    (gen_random_uuid(), 'UNIDAD_MEDIDA', 'MT', 'Metro', 2, NULL, 'FERRETERIA'),
    (gen_random_uuid(), 'UNIDAD_MEDIDA', 'KG', 'Kilo', 3, NULL, 'FERRETERIA'),
    (gen_random_uuid(), 'UNIDAD_MEDIDA', 'CAJA', 'Caja', 4, NULL, 'FERRETERIA'),
    (gen_random_uuid(), 'UNIDAD_MEDIDA', 'KG', 'Kilo', 2, NULL, 'BODEGA'),
    (gen_random_uuid(), 'UNIDAD_MEDIDA', 'LT', 'Litro', 3, NULL, 'BODEGA'),
    (gen_random_uuid(), 'UNIDAD_MEDIDA', 'PAQ', 'Paquete', 4, NULL, 'BODEGA'),
    (gen_random_uuid(), 'UNIDAD_MEDIDA', 'KG', 'Kilo', 2, NULL, 'MULTIRUBRO'),
    (gen_random_uuid(), 'UNIDAD_MEDIDA', 'CAJA', 'Caja', 3, NULL, 'MULTIRUBRO');
