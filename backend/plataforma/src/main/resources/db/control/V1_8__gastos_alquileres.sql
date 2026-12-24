-- Gastos fijos y alquileres (módulo FINANZAS): categorías de caja para alquileres, garantías, mora y servicios

INSERT INTO plataforma.lista_valor_global (id, lista, codigo, nombre, orden, atributos, rubro) VALUES
    (gen_random_uuid(), 'CATEGORIA_EGRESO_CAJA', 'ALQUILER', 'Alquiler', 17, '{"naturaleza": "GASTO"}', NULL),
    (gen_random_uuid(), 'CATEGORIA_EGRESO_CAJA', 'GARANTIA_ENTREGADA', 'Garantía entregada', 18,
     '{"naturaleza": "FINANCIAMIENTO", "sistema": true}', NULL),
    (gen_random_uuid(), 'CATEGORIA_EGRESO_CAJA', 'DEVOLUCION_GARANTIA', 'Devolución de garantía', 19,
     '{"naturaleza": "FINANCIAMIENTO", "sistema": true}', NULL),
    (gen_random_uuid(), 'CATEGORIA_INGRESO_CAJA', 'ALQUILER_COBRADO', 'Alquiler cobrado', 7,
     '{"naturaleza": "OTRO_INGRESO"}', NULL),
    (gen_random_uuid(), 'CATEGORIA_INGRESO_CAJA', 'REEMBOLSO_SERVICIOS', 'Reembolso de servicios', 8,
     '{"naturaleza": "OTRO_INGRESO", "sistema": true}', NULL),
    (gen_random_uuid(), 'CATEGORIA_INGRESO_CAJA', 'MORA_COBRADA', 'Mora cobrada', 9,
     '{"naturaleza": "OTRO_INGRESO", "sistema": true}', NULL),
    (gen_random_uuid(), 'CATEGORIA_INGRESO_CAJA', 'DANOS_COBRADOS', 'Daños cobrados', 10,
     '{"naturaleza": "OTRO_INGRESO", "sistema": true}', NULL),
    (gen_random_uuid(), 'CATEGORIA_INGRESO_CAJA', 'GARANTIA_RECIBIDA', 'Garantía recibida', 11,
     '{"naturaleza": "FINANCIAMIENTO", "sistema": true}', NULL),
    (gen_random_uuid(), 'CATEGORIA_INGRESO_CAJA', 'GARANTIA_RECUPERADA', 'Garantía recuperada', 12,
     '{"naturaleza": "FINANCIAMIENTO", "sistema": true}', NULL);
