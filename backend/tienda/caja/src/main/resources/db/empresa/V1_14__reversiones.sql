-- Reversiones explícitas: un ingreso o entrada que deshace un egreso o salida (p. ej. anulación de un pago de planilla)

ALTER TABLE caja_movimiento ADD COLUMN reversion BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE fondo_movimiento ADD COLUMN reversion BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE fondo_movimiento ADD COLUMN referencia_id UUID;
-- El origen ANULACION_PAGO_PLANILLA no cabe en 20 caracteres
ALTER TABLE fondo_movimiento ALTER COLUMN origen TYPE VARCHAR(30);

-- Empresas existentes: categoría de sistema para el pago de planilla (las nuevas la copian del catálogo global)
INSERT INTO lista_valor_item (id, lista, codigo, nombre, orden, activo, atributos, origen, creado_en)
SELECT gen_random_uuid(), 'CATEGORIA_EGRESO_CAJA', 'PAGO_PLANILLA', 'Pago de planilla', 11, TRUE,
       '{"naturaleza": "PAGO_PERSONAL", "sistema": true}'::jsonb, 'GLOBAL', now()
 WHERE EXISTS (SELECT 1 FROM lista_valor_item WHERE lista = 'CATEGORIA_EGRESO_CAJA')
ON CONFLICT (lista, codigo) DO NOTHING;
