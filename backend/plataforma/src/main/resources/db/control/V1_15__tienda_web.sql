-- Tienda web: módulo TIENDA_WEB (depende de VENTAS e INVENTARIO), directorio de direcciones públicas y límites de
-- la parte pública.

INSERT INTO plataforma.modulo (codigo, nombre, descripcion, base) VALUES
    ('TIENDA_WEB', 'Tienda web',
     'Catálogo público, pedidos por WhatsApp o en la página, reservas de stock y entrega como venta', FALSE);

INSERT INTO plataforma.modulo_dependencia (modulo, depende_de) VALUES
    ('TIENDA_WEB', 'VENTAS'),
    ('TIENDA_WEB', 'INVENTARIO');

INSERT INTO plataforma.modulo_permiso (modulo, permiso) VALUES
    ('TIENDA_WEB', 'TIENDA_WEB:CONFIGURAR'),
    ('TIENDA_WEB', 'TIENDA_WEB:PEDIDOS');

INSERT INTO plataforma.plan_modulo (plan_id, modulo) VALUES
    ('00000000-0000-0000-0000-000000000001', 'TIENDA_WEB'),
    ('00000000-0000-0000-0000-000000000003', 'TIENDA_WEB')
ON CONFLICT DO NOTHING;

-- Solo lo necesario para enrutar: la configuración completa vive en la base de la empresa.
CREATE TABLE plataforma.tienda_direccion (
    slug            VARCHAR(40) PRIMARY KEY,
    empresa_id      UUID        NOT NULL UNIQUE REFERENCES plataforma.empresa (id),
    publicada       BOOLEAN     NOT NULL DEFAULT FALSE,
    actualizado_en  TIMESTAMPTZ NOT NULL DEFAULT now()
);

INSERT INTO plataforma.parametro_global (codigo, tipo_dato, valor, protegido, descripcion) VALUES
    ('TIENDA_WEB_CONSULTAS_MINUTO', 'ENTERO', '120', FALSE,
     'Consultas por minuto y por IP al catálogo y al carrito de las tiendas web'),
    ('TIENDA_WEB_PEDIDOS_HORA', 'ENTERO', '5', FALSE, 'Registros de pedido por hora y por IP en las tiendas web'),
    ('TIENDA_WEB_SEGUIMIENTO_HORA', 'ENTERO', '10', FALSE,
     'Consultas de seguimiento con código equivocado por hora y por IP'),
    ('TIENDA_WEB_MAX_PEDIDOS_TELEFONO_DIA', 'ENTERO', '20', FALSE,
     'Máximo de pedidos por día de un teléfono que una tienda puede permitir'),
    ('TIENDA_WEB_MAX_PENDIENTES_TELEFONO', 'ENTERO', '5', FALSE,
     'Máximo de pedidos sin atender de un teléfono que una tienda puede permitir'),
    ('CAPTCHA_OBLIGATORIO', 'BOOLEANO', 'true', FALSE,
     'Exige el captcha en los pedidos de las tiendas web; apagarlo solo en desarrollo');
