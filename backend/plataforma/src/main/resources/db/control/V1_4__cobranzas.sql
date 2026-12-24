-- Cuentas por cobrar dentro del módulo VENTAS: permisos de cobranza y plazo de crédito

INSERT INTO plataforma.modulo_permiso (modulo, permiso) VALUES
    ('VENTAS', 'VENTAS:COBRAR'),
    ('VENTAS', 'VENTAS:CUENTAS');

INSERT INTO plataforma.parametro_global (codigo, tipo_dato, valor, protegido, descripcion) VALUES
    ('PLAZO_CREDITO_DIAS', 'ENTERO', '30', FALSE,
     'Días entre la emisión y el vencimiento de un documento por cobrar');
