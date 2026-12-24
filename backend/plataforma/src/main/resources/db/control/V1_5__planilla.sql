-- Planilla: módulo PLANILLA, asistencia diaria en PERSONAL, consumo del personal y pago de planilla en caja

INSERT INTO plataforma.modulo (codigo, nombre, descripcion, base) VALUES
    ('PLANILLA', 'Planilla', 'Periodos de pago por empleado, descuento de adelantos y consumos, pago y liquidación', FALSE);

INSERT INTO plataforma.modulo_dependencia (modulo, depende_de) VALUES
    ('PLANILLA', 'PERSONAL');

INSERT INTO plataforma.modulo_permiso (modulo, permiso) VALUES
    ('PLANILLA', 'PLANILLA:VER'),
    ('PLANILLA', 'PLANILLA:GESTIONAR'),
    ('PLANILLA', 'PLANILLA:PAGAR'),
    ('PERSONAL', 'PERSONAL:ASISTENCIA');

-- Los planes que incluyen PERSONAL también incluyen PLANILLA
INSERT INTO plataforma.plan_modulo (plan_id, modulo)
SELECT plan_id, 'PLANILLA' FROM plataforma.plan_modulo WHERE modulo = 'PERSONAL'
ON CONFLICT DO NOTHING;

INSERT INTO plataforma.parametro_global (codigo, tipo_dato, valor, protegido, descripcion) VALUES
    ('DESCUENTO_PERSONAL', 'DECIMAL', '0', FALSE,
     'Porcentaje de descuento que se puede aplicar a las compras del personal'),
    ('HORA_CAMBIO_TURNO', 'TEXTO', '14:00', FALSE,
     'Hora de fin del medio turno cuando el empleado no tiene horario programado ese día');

INSERT INTO plataforma.lista_valor_global (id, lista, codigo, nombre, orden, atributos, rubro) VALUES
    (gen_random_uuid(), 'MEDIO_PAGO', 'PLANILLA', 'Descuento por planilla', 5, '{"planilla": true}', NULL),
    (gen_random_uuid(), 'CATEGORIA_EGRESO_CAJA', 'PAGO_PLANILLA', 'Pago de planilla', 11,
     '{"naturaleza": "PAGO_PERSONAL", "sistema": true}', NULL);
