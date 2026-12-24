-- Facturación electrónica: catálogo de proveedores OSE/PSE, módulo FACTURACION (depende de VENTAS) con sus permisos,
-- parámetros de emisión y plazos, y el código SUNAT (catálogo 03) de las unidades de medida globales.

CREATE TABLE plataforma.proveedor_facturacion (
    codigo                  VARCHAR(30)  PRIMARY KEY,
    nombre                  VARCHAR(80)  NOT NULL,
    -- Nombres de las credenciales que pide el proveedor, en orden.
    credenciales            JSONB        NOT NULL DEFAULT '[]',
    modos                   JSONB        NOT NULL DEFAULT '["PRUEBA","PRODUCCION"]',
    -- Si espera que la plataforma arme el resumen diario de boletas.
    resumen_por_plataforma  BOOLEAN      NOT NULL DEFAULT TRUE,
    activo                  BOOLEAN      NOT NULL DEFAULT FALSE,
    actualizado_en          TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- El proveedor simulado solo emite en modo de prueba. Queda activo para desarrollo y demostraciones: en producción un
-- ADMIN lo desactiva.
INSERT INTO plataforma.proveedor_facturacion (codigo, nombre, credenciales, modos, resumen_por_plataforma, activo)
VALUES ('SIMULADO', 'Proveedor simulado', '["usuario","clave"]', '["PRUEBA"]', TRUE, TRUE);

INSERT INTO plataforma.modulo (codigo, nombre, descripcion, base) VALUES
    ('FACTURACION', 'Facturación electrónica',
     'Boletas, facturas y notas de crédito electrónicas emitidas por un proveedor OSE/PSE', FALSE);

INSERT INTO plataforma.modulo_dependencia (modulo, depende_de) VALUES
    ('FACTURACION', 'VENTAS');

INSERT INTO plataforma.modulo_permiso (modulo, permiso) VALUES
    ('FACTURACION', 'FACTURACION:CONFIGURAR'),
    ('FACTURACION', 'FACTURACION:EMITIR'),
    ('FACTURACION', 'FACTURACION:CONSULTAR');

INSERT INTO plataforma.plan_modulo (plan_id, modulo) VALUES
    ('00000000-0000-0000-0000-000000000001', 'FACTURACION'),
    ('00000000-0000-0000-0000-000000000003', 'FACTURACION')
ON CONFLICT DO NOTHING;

INSERT INTO plataforma.parametro_global (codigo, tipo_dato, valor, protegido, descripcion, minimo, maximo) VALUES
    ('PLAZO_ENVIO_COMPROBANTES_DIAS', 'ENTERO', '3', FALSE,
     'Días desde la emisión para que un comprobante electrónico quede aceptado', 1, 7),
    ('PLAZO_BAJA_COMPROBANTES_DIAS', 'ENTERO', '7', FALSE,
     'Días desde la emisión para dar de baja un comprobante aceptado', 1, 7),
    ('EMISION_COMPROBANTES', 'TEXTO', 'CADA_VENTA', FALSE,
     'CADA_VENTA: un comprobante por cada venta; A_PEDIDO: solo cuando se pide', NULL, NULL);

-- Código SUNAT de las unidades globales; las no reconocidas quedan como unidad de bienes (NIU).
UPDATE plataforma.lista_valor_global
   SET atributos = COALESCE(atributos, '{}'::jsonb) || jsonb_build_object('codigoSunat',
       CASE codigo WHEN 'UND' THEN 'NIU' WHEN 'KG' THEN 'KGM' WHEN 'LT' THEN 'LTR' WHEN 'MT' THEN 'MTR'
                   WHEN 'CAJA' THEN 'BX' WHEN 'PAQ' THEN 'PK' ELSE 'NIU' END)
 WHERE lista = 'UNIDAD_MEDIDA';
