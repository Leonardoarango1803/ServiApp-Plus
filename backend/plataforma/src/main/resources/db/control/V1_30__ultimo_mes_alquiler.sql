-- Cambio cobrar-ultimo-mes-alquiler (#29): categorías de caja de la renta pagada de más que se devuelve al finalizar
-- un contrato con el último mes por días. Lo que la tienda devuelve en un COBRADO es un gasto; lo que el arrendador
-- devuelve en un PAGADO, otro ingreso.
INSERT INTO plataforma.lista_valor_global (id, lista, codigo, nombre, orden, atributos, rubro) VALUES
    (gen_random_uuid(), 'CATEGORIA_EGRESO_CAJA', 'DEVOLUCION_ALQUILER', 'Devolución de alquiler', 20,
     '{"naturaleza": "GASTO", "sistema": true}', NULL),
    (gen_random_uuid(), 'CATEGORIA_INGRESO_CAJA', 'ALQUILER_DEVUELTO', 'Alquiler devuelto', 13,
     '{"naturaleza": "OTRO_INGRESO", "sistema": true}', NULL);
