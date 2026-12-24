-- Simuladores: módulo SIMULADORES (depende de PRECIOS) y parámetros de la estimación de promociones

INSERT INTO plataforma.modulo (codigo, nombre, descripcion, base) VALUES
    ('SIMULADORES', 'Simuladores y rentabilidad',
     'Rentabilidad por producto, simulación de promociones y cambios de precio, escenarios y exportación', FALSE);

INSERT INTO plataforma.modulo_dependencia (modulo, depende_de) VALUES
    ('SIMULADORES', 'PRECIOS');

INSERT INTO plataforma.modulo_permiso (modulo, permiso) VALUES
    ('SIMULADORES', 'SIMULADORES:VER'),
    ('SIMULADORES', 'SIMULADORES:SIMULAR');

INSERT INTO plataforma.plan_modulo (plan_id, modulo) VALUES
    ('00000000-0000-0000-0000-000000000001', 'SIMULADORES'),
    ('00000000-0000-0000-0000-000000000003', 'SIMULADORES')
ON CONFLICT DO NOTHING;

INSERT INTO plataforma.parametro_global (codigo, tipo_dato, valor, protegido, descripcion) VALUES
    ('ESTIMACION_PROMOCIONES', 'TEXTO', 'MANUAL', FALSE,
     'Cómo se estima el aumento de ventas de una promoción simulada: MANUAL o HISTORIAL'),
    ('PERIODO_BASE_DIAS', 'ENTERO', '28', FALSE, 'Días del período base de las simulaciones (7 a 365)');
