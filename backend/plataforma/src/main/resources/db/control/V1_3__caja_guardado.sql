-- Módulo CAJA: cajas, sesiones, arqueo, cuadre y fondo de guardado

INSERT INTO plataforma.modulo (codigo, nombre, descripcion, base) VALUES
    ('CAJA', 'Caja', 'Cajas por sede, apertura y cierre con arqueo, cuadre diario y fondo de guardado', FALSE);

INSERT INTO plataforma.modulo_dependencia (modulo, depende_de) VALUES
    ('CAJA', 'VENTAS');

INSERT INTO plataforma.modulo_permiso (modulo, permiso) VALUES
    ('CAJA', 'CAJA:VER'),
    ('CAJA', 'CAJA:OPERAR'),
    ('CAJA', 'CAJA:SUPERVISAR'),
    ('CAJA', 'CAJA:CONFIGURAR');

INSERT INTO plataforma.plan_modulo (plan_id, modulo) VALUES
    ('00000000-0000-0000-0000-000000000001', 'CAJA'),
    ('00000000-0000-0000-0000-000000000003', 'CAJA');

INSERT INTO plataforma.parametro_global (codigo, tipo_dato, valor, protegido, descripcion) VALUES
    ('CAJA_OBLIGATORIA', 'BOOLEANO', 'false', FALSE,
     'Rechaza las operaciones en efectivo sin una sesión de caja determinable'),
    ('MODO_CAJA', 'TEXTO', 'POR_USUARIO', FALSE,
     'POR_USUARIO (cada cajero su sesión) o COMPARTIDA (varios vendedores usan una caja abierta)'),
    ('TOLERANCIA_CAJA', 'DECIMAL', '0.00', FALSE,
     'Faltante de arqueo aceptado sin justificación');

UPDATE plataforma.lista_valor_global
   SET atributos = coalesce(atributos, '{}'::jsonb) || '{"efectivo": true}'::jsonb
 WHERE lista = 'MEDIO_PAGO' AND codigo = 'EFECTIVO';

INSERT INTO plataforma.lista_valor_global (id, lista, codigo, nombre, orden, atributos, rubro) VALUES
    (gen_random_uuid(), 'CATEGORIA_EGRESO_CAJA', 'GASTO_MENOR', 'Gasto menor', 1, '{"naturaleza": "GASTO"}', NULL),
    (gen_random_uuid(), 'CATEGORIA_EGRESO_CAJA', 'SERVICIOS', 'Servicios básicos', 2, '{"naturaleza": "GASTO"}', NULL),
    (gen_random_uuid(), 'CATEGORIA_EGRESO_CAJA', 'INTERES_PRESTAMO', 'Interés de préstamo', 3,
     '{"naturaleza": "GASTO_FINANCIERO"}', NULL),
    (gen_random_uuid(), 'CATEGORIA_EGRESO_CAJA', 'PAGO_PERSONAL', 'Pago de personal', 4,
     '{"naturaleza": "PAGO_PERSONAL"}', NULL),
    (gen_random_uuid(), 'CATEGORIA_EGRESO_CAJA', 'ADELANTO_PERSONAL', 'Adelanto de personal', 5,
     '{"naturaleza": "ADELANTO_PERSONAL"}', NULL),
    (gen_random_uuid(), 'CATEGORIA_EGRESO_CAJA', 'COMPRA_MERCADERIA', 'Compra de mercadería', 6,
     '{"naturaleza": "COMPRA_MERCADERIA"}', NULL),
    (gen_random_uuid(), 'CATEGORIA_EGRESO_CAJA', 'PAGO_PRESTAMO', 'Pago de préstamo', 7,
     '{"naturaleza": "FINANCIAMIENTO"}', NULL),
    (gen_random_uuid(), 'CATEGORIA_EGRESO_CAJA', 'GUARDADO', 'Guardado', 8,
     '{"naturaleza": "TRASLADO", "sistema": true}', NULL),
    (gen_random_uuid(), 'CATEGORIA_EGRESO_CAJA', 'DEPOSITO_BANCO', 'Depósito en banco', 9,
     '{"naturaleza": "TRASLADO", "deposito": true}', NULL),
    (gen_random_uuid(), 'CATEGORIA_EGRESO_CAJA', 'RETIRO_DUENO', 'Retiro del dueño', 10,
     '{"naturaleza": "RETIRO_DUENO"}', NULL),
    (gen_random_uuid(), 'CATEGORIA_INGRESO_CAJA', 'PRESTAMO_RECIBIDO', 'Préstamo recibido', 1,
     '{"naturaleza": "FINANCIAMIENTO"}', NULL),
    (gen_random_uuid(), 'CATEGORIA_INGRESO_CAJA', 'APORTE_DUENO', 'Aporte del dueño', 2,
     '{"naturaleza": "FINANCIAMIENTO"}', NULL),
    (gen_random_uuid(), 'CATEGORIA_INGRESO_CAJA', 'REPOSICION_FONDO', 'Reposición de fondo', 3,
     '{"naturaleza": "TRASLADO"}', NULL);
