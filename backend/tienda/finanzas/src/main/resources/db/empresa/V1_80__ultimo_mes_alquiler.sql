-- Cambio cobrar-ultimo-mes-alquiler (#29): el último mes de un contrato por días y la renta pagada de más.
-- renta_completa guarda la renta antes del ajuste (nula si no se ajustó); renta_devuelta, lo pagado de más que se
-- usó para la deuda o los daños, o se devolvió. Las cuotas existentes quedan sin ajuste.
ALTER TABLE alquiler_cuota
    ADD COLUMN renta_completa NUMERIC(14,2),
    ADD COLUMN renta_devuelta NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (renta_devuelta >= 0);

-- Empresas existentes: categorías de caja de la renta devuelta (las nuevas las copian del catálogo global)
INSERT INTO lista_valor_item (id, lista, codigo, nombre, orden, activo, atributos, origen, creado_en)
SELECT gen_random_uuid(), v.lista, v.codigo, v.nombre, v.orden, TRUE, v.atributos::jsonb, 'GLOBAL', now()
  FROM (VALUES
        ('CATEGORIA_EGRESO_CAJA', 'DEVOLUCION_ALQUILER', 'Devolución de alquiler', 20,
         '{"naturaleza": "GASTO", "sistema": true}'),
        ('CATEGORIA_INGRESO_CAJA', 'ALQUILER_DEVUELTO', 'Alquiler devuelto', 13,
         '{"naturaleza": "OTRO_INGRESO", "sistema": true}')
       ) AS v (lista, codigo, nombre, orden, atributos)
 WHERE EXISTS (SELECT 1 FROM lista_valor_item WHERE lista = 'MEDIO_PAGO')
ON CONFLICT (lista, codigo) DO NOTHING;
