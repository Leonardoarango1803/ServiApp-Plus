-- Mesa de ayuda: módulo MESA_AYUDA (depende de VENTAS), lista de categorías de tickets y directorio de los tokens de
-- los webhooks de los canales de atención.

INSERT INTO plataforma.modulo (codigo, nombre, descripcion, base) VALUES
    ('MESA_AYUDA', 'Mesa de ayuda',
     'Atención a clientes por WhatsApp y chat web en una bandeja compartida, tickets con plazos y métricas', FALSE);

INSERT INTO plataforma.modulo_dependencia (modulo, depende_de) VALUES
    ('MESA_AYUDA', 'VENTAS');

INSERT INTO plataforma.modulo_permiso (modulo, permiso) VALUES
    ('MESA_AYUDA', 'MESA_AYUDA:CONFIGURAR'),
    ('MESA_AYUDA', 'MESA_AYUDA:ATENDER'),
    ('MESA_AYUDA', 'MESA_AYUDA:SUPERVISAR');

INSERT INTO plataforma.plan_modulo (plan_id, modulo) VALUES
    ('00000000-0000-0000-0000-000000000001', 'MESA_AYUDA'),
    ('00000000-0000-0000-0000-000000000003', 'MESA_AYUDA')
ON CONFLICT DO NOTHING;

-- Solo lo necesario para enrutar un webhook: los canales viven en la base de la empresa.
CREATE TABLE plataforma.canal_atencion_directorio (
    token       VARCHAR(64)  PRIMARY KEY,
    empresa_id  UUID         NOT NULL REFERENCES plataforma.empresa (id),
    canal_id    UUID         NOT NULL UNIQUE,
    creado_en   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

INSERT INTO plataforma.lista_valor_global (id, lista, codigo, nombre, orden, atributos, rubro) VALUES
    (gen_random_uuid(), 'CATEGORIA_TICKET', 'RECLAMO', 'Reclamo', 1, NULL, NULL),
    (gen_random_uuid(), 'CATEGORIA_TICKET', 'CAMBIO', 'Cambio', 2, NULL, NULL),
    (gen_random_uuid(), 'CATEGORIA_TICKET', 'GARANTIA', 'Garantía', 3, NULL, NULL),
    (gen_random_uuid(), 'CATEGORIA_TICKET', 'CONSULTA', 'Consulta', 4, NULL, NULL);
