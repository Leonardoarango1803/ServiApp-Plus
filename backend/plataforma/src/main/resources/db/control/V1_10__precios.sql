-- Precios y promociones: módulo PRECIOS (depende de VENTAS) y parámetros de la recomendación de precio

INSERT INTO plataforma.modulo (codigo, nombre, descripcion, base) VALUES
    ('PRECIOS', 'Precios y promociones',
     'Historial y cambios de precio, margen objetivo y precio sugerido, promociones y cupones', FALSE);

INSERT INTO plataforma.modulo_dependencia (modulo, depende_de) VALUES
    ('PRECIOS', 'VENTAS');

INSERT INTO plataforma.modulo_permiso (modulo, permiso) VALUES
    ('PRECIOS', 'PRECIOS:VER'),
    ('PRECIOS', 'PRECIOS:CAMBIAR'),
    ('PRECIOS', 'PRECIOS:PROMOCIONES');

INSERT INTO plataforma.plan_modulo (plan_id, modulo) VALUES
    ('00000000-0000-0000-0000-000000000001', 'PRECIOS'),
    ('00000000-0000-0000-0000-000000000003', 'PRECIOS')
ON CONFLICT DO NOTHING;

INSERT INTO plataforma.parametro_global (codigo, tipo_dato, valor, protegido, descripcion) VALUES
    ('MARGEN_OBJETIVO', 'DECIMAL', '30', FALSE, 'Margen objetivo sobre el costo (%) para el precio sugerido'),
    ('BASE_COSTO_PRECIO', 'TEXTO', 'PROMEDIO', FALSE, 'Costo base del precio sugerido: PROMEDIO o ULTIMA_COMPRA'),
    ('REDONDEO_PRECIO', 'TEXTO', '0.10', FALSE, 'Redondeo hacia arriba del precio sugerido: 0.10, 0.50, 1.00 o NINGUNO');
