-- Finanzas: módulo FINANZAS (cuentas de dinero y préstamos), entidades financieras y categorías de caja nuevas

INSERT INTO plataforma.modulo (codigo, nombre, descripcion, base) VALUES
    ('FINANZAS', 'Finanzas', 'Cuentas de banco, Yape y tarjeta con su saldo, y préstamos recibidos y otorgados', FALSE);

INSERT INTO plataforma.modulo_dependencia (modulo, depende_de) VALUES
    ('FINANZAS', 'VENTAS');

INSERT INTO plataforma.modulo_permiso (modulo, permiso) VALUES
    ('FINANZAS', 'FINANZAS:VER'),
    ('FINANZAS', 'FINANZAS:OPERAR'),
    ('FINANZAS', 'FINANZAS:GESTIONAR');

INSERT INTO plataforma.plan_modulo (plan_id, modulo) VALUES
    ('00000000-0000-0000-0000-000000000001', 'FINANZAS'),
    ('00000000-0000-0000-0000-000000000003', 'FINANZAS')
ON CONFLICT DO NOTHING;

INSERT INTO plataforma.lista_valor_global (id, lista, codigo, nombre, orden, atributos, rubro) VALUES
    (gen_random_uuid(), 'ENTIDAD_FINANCIERA', 'BCP', 'BCP', 1, NULL, NULL),
    (gen_random_uuid(), 'ENTIDAD_FINANCIERA', 'BBVA', 'BBVA', 2, NULL, NULL),
    (gen_random_uuid(), 'ENTIDAD_FINANCIERA', 'INTERBANK', 'Interbank', 3, NULL, NULL),
    (gen_random_uuid(), 'ENTIDAD_FINANCIERA', 'SCOTIABANK', 'Scotiabank', 4, NULL, NULL),
    (gen_random_uuid(), 'ENTIDAD_FINANCIERA', 'BN', 'Banco de la Nación', 5, NULL, NULL),
    (gen_random_uuid(), 'ENTIDAD_FINANCIERA', 'MIBANCO', 'Mibanco', 6, NULL, NULL),
    (gen_random_uuid(), 'ENTIDAD_FINANCIERA', 'CAJA_AREQUIPA', 'Caja Arequipa', 7, NULL, NULL),
    (gen_random_uuid(), 'ENTIDAD_FINANCIERA', 'CAJA_HUANCAYO', 'Caja Huancayo', 8, NULL, NULL),
    (gen_random_uuid(), 'ENTIDAD_FINANCIERA', 'CAJA_PIURA', 'Caja Piura', 9, NULL, NULL),
    (gen_random_uuid(), 'ENTIDAD_FINANCIERA', 'YAPE', 'Yape', 10, NULL, NULL),
    (gen_random_uuid(), 'ENTIDAD_FINANCIERA', 'PLIN', 'Plin', 11, NULL, NULL),
    (gen_random_uuid(), 'ENTIDAD_FINANCIERA', 'NIUBIZ', 'Niubiz', 12, NULL, NULL),
    (gen_random_uuid(), 'ENTIDAD_FINANCIERA', 'IZIPAY', 'Izipay', 13, NULL, NULL),
    (gen_random_uuid(), 'ENTIDAD_FINANCIERA', 'OTRA', 'Otra', 14, NULL, NULL),
    (gen_random_uuid(), 'CATEGORIA_EGRESO_CAJA', 'PRESTAMO_OTORGADO', 'Préstamo otorgado', 15,
     '{"naturaleza": "FINANCIAMIENTO"}', NULL),
    (gen_random_uuid(), 'CATEGORIA_EGRESO_CAJA', 'COMISION_TARJETA', 'Comisión de tarjeta', 16,
     '{"naturaleza": "GASTO_FINANCIERO", "sistema": true}', NULL),
    (gen_random_uuid(), 'CATEGORIA_INGRESO_CAJA', 'COBRO_PRESTAMO', 'Cobro de préstamo', 4,
     '{"naturaleza": "FINANCIAMIENTO"}', NULL),
    (gen_random_uuid(), 'CATEGORIA_INGRESO_CAJA', 'INTERES_COBRADO', 'Interés cobrado', 5,
     '{"naturaleza": "INGRESO_FINANCIERO"}', NULL),
    (gen_random_uuid(), 'CATEGORIA_INGRESO_CAJA', 'RETIRO_BANCO', 'Retiro de banco', 6,
     '{"naturaleza": "TRASLADO", "sistema": true}', NULL);
