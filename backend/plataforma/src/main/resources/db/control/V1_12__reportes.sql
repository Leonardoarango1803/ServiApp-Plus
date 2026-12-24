-- Reportes personalizados: módulo REPORTES (cada fuente exige además su propio módulo)

INSERT INTO plataforma.modulo (codigo, nombre, descripcion, base) VALUES
    ('REPORTES', 'Reportes personalizados',
     'Reportes armados por la empresa sobre sus datos, con agrupación, fórmulas, gráfico y exportación', FALSE);

INSERT INTO plataforma.modulo_permiso (modulo, permiso) VALUES
    ('REPORTES', 'REPORTES:VER'),
    ('REPORTES', 'REPORTES:DISENAR');

INSERT INTO plataforma.plan_modulo (plan_id, modulo) VALUES
    ('00000000-0000-0000-0000-000000000001', 'REPORTES'),
    ('00000000-0000-0000-0000-000000000003', 'REPORTES')
ON CONFLICT DO NOTHING;
