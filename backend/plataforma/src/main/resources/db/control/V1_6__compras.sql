-- Compras: módulo COMPRAS (proveedores, pedidos, compras, recepción de mercadería y cuentas por pagar),
-- rubro ROPA, listas de tallas, colores, comprobantes, agencias y motivos, categorías y parámetros

INSERT INTO plataforma.modulo (codigo, nombre, descripcion, base) VALUES
    ('COMPRAS', 'Compras', 'Lista de faltantes, pedidos por WhatsApp, compras, recepción de encomiendas y deuda con proveedores', FALSE);

INSERT INTO plataforma.modulo_dependencia (modulo, depende_de) VALUES
    ('COMPRAS', 'INVENTARIO');

INSERT INTO plataforma.modulo_permiso (modulo, permiso) VALUES
    ('COMPRAS', 'COMPRAS:VER'),
    ('COMPRAS', 'COMPRAS:ANOTAR'),
    ('COMPRAS', 'COMPRAS:GESTIONAR'),
    ('COMPRAS', 'COMPRAS:RECIBIR'),
    ('COMPRAS', 'COMPRAS:APROBAR'),
    ('COMPRAS', 'COMPRAS:PAGAR');

INSERT INTO plataforma.plan_modulo (plan_id, modulo) VALUES
    ('00000000-0000-0000-0000-000000000001', 'COMPRAS'),
    ('00000000-0000-0000-0000-000000000003', 'COMPRAS')
ON CONFLICT DO NOTHING;

INSERT INTO plataforma.rubro (codigo, nombre) VALUES
    ('ROPA', 'Tienda de ropa');

INSERT INTO plataforma.parametro_global (codigo, tipo_dato, valor, protegido, descripcion) VALUES
    ('WHATSAPP_PEDIDOS', 'TEXTO', '', FALSE,
     'Número de WhatsApp al que se envían los pedidos de mercadería (por ejemplo, el del dueño)'),
    ('ENCABEZADO_PEDIDO', 'TEXTO', 'Pedido de mercadería', FALSE,
     'Primera línea del mensaje de WhatsApp de un pedido'),
    ('PLAZO_CREDITO_PROVEEDOR', 'ENTERO', '15', FALSE,
     'Días de crédito por defecto de un proveedor nuevo'),
    ('APROBACION_RECEPCION', 'BOOLEANO', 'true', FALSE,
     'Si es verdadero, la mercadería recibida entra al stock solo con el visto bueno del dueño');

INSERT INTO plataforma.lista_valor_global (id, lista, codigo, nombre, orden, atributos, rubro) VALUES
    (gen_random_uuid(), 'TIPO_COMPROBANTE_COMPRA', 'FACTURA', 'Factura', 1, NULL, NULL),
    (gen_random_uuid(), 'TIPO_COMPROBANTE_COMPRA', 'BOLETA', 'Boleta', 2, NULL, NULL),
    (gen_random_uuid(), 'TIPO_COMPROBANTE_COMPRA', 'NOTA_VENTA', 'Nota de venta', 3, NULL, NULL),
    (gen_random_uuid(), 'TIPO_COMPROBANTE_COMPRA', 'RECIBO', 'Recibo', 4, NULL, NULL),
    (gen_random_uuid(), 'TIPO_COMPROBANTE_COMPRA', 'SIN_COMPROBANTE', 'Sin comprobante', 5, NULL, NULL),
    (gen_random_uuid(), 'AGENCIA_ENCOMIENDA', 'SHALOM', 'Shalom', 1, NULL, NULL),
    (gen_random_uuid(), 'AGENCIA_ENCOMIENDA', 'OLVA', 'Olva Courier', 2, NULL, NULL),
    (gen_random_uuid(), 'AGENCIA_ENCOMIENDA', 'MARVISUR', 'Marvisur', 3, NULL, NULL),
    (gen_random_uuid(), 'AGENCIA_ENCOMIENDA', 'FLORES', 'Flores', 4, NULL, NULL),
    (gen_random_uuid(), 'AGENCIA_ENCOMIENDA', 'OTRA', 'Otra', 5, NULL, NULL),
    (gen_random_uuid(), 'MOTIVO_NO_COMPRA', 'NO_HABIA', 'No había', 1, NULL, NULL),
    (gen_random_uuid(), 'MOTIVO_NO_COMPRA', 'YA_NO_FABRICAN', 'Ya no lo fabrican', 2, NULL, NULL),
    (gen_random_uuid(), 'MOTIVO_NO_COMPRA', 'PRECIO_ALTO', 'Precio muy alto', 3, NULL, NULL),
    (gen_random_uuid(), 'MOTIVO_NO_COMPRA', 'SIN_DINERO', 'No alcanzó el dinero', 4, NULL, NULL),
    (gen_random_uuid(), 'MOTIVO_NO_COMPRA', 'OTRO', 'Otro', 5, NULL, NULL),
    (gen_random_uuid(), 'CATEGORIA_EGRESO_CAJA', 'ENCOMIENDA', 'Pago de encomienda', 12, '{"naturaleza": "GASTO"}', NULL),
    (gen_random_uuid(), 'CATEGORIA_EGRESO_CAJA', 'PASAJES_MERCADERIA', 'Pasajes para recoger mercadería', 13,
     '{"naturaleza": "GASTO"}', NULL),
    (gen_random_uuid(), 'CATEGORIA_EGRESO_CAJA', 'PAGO_PROVEEDOR', 'Pago a proveedor', 14,
     '{"naturaleza": "COMPRA_MERCADERIA", "sistema": true}', NULL);

-- Tallas y colores para tiendas de ropa y multirubro
INSERT INTO plataforma.lista_valor_global (id, lista, codigo, nombre, orden, atributos, rubro)
SELECT gen_random_uuid(), 'TALLA', t.codigo, t.nombre, t.orden, NULL, r.rubro
  FROM (VALUES ('XS', 'XS', 1), ('S', 'S', 2), ('M', 'M', 3), ('L', 'L', 4), ('XL', 'XL', 5), ('XXL', 'XXL', 6),
               ('28', '28', 7), ('30', '30', 8), ('32', '32', 9), ('34', '34', 10), ('36', '36', 11),
               ('38', '38', 12), ('ESTANDAR', 'Estándar', 13)) AS t (codigo, nombre, orden)
 CROSS JOIN (VALUES ('ROPA'), ('MULTIRUBRO')) AS r (rubro);

INSERT INTO plataforma.lista_valor_global (id, lista, codigo, nombre, orden, atributos, rubro)
SELECT gen_random_uuid(), 'COLOR', c.codigo, c.nombre, c.orden, NULL, r.rubro
  FROM (VALUES ('NEGRO', 'Negro', 1), ('BLANCO', 'Blanco', 2), ('ROJO', 'Rojo', 3), ('AZUL', 'Azul', 4),
               ('VERDE', 'Verde', 5), ('AMARILLO', 'Amarillo', 6), ('ROSADO', 'Rosado', 7), ('GRIS', 'Gris', 8),
               ('BEIGE', 'Beige', 9), ('CELESTE', 'Celeste', 10), ('MORADO', 'Morado', 11),
               ('MARRON', 'Marrón', 12), ('VARIOS', 'Varios colores', 13)) AS c (codigo, nombre, orden)
 CROSS JOIN (VALUES ('ROPA'), ('MULTIRUBRO')) AS r (rubro);
