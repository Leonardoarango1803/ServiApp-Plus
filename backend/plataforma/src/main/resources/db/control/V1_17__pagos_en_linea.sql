-- Pagos en línea: catálogo de pasarelas, módulo PAGOS_EN_LINEA (depende de TIENDA_WEB) y directorio de los tokens de
-- notificación de las cuentas de pasarela.

CREATE TABLE plataforma.pasarela (
    codigo            VARCHAR(30)  PRIMARY KEY,
    nombre            VARCHAR(80)  NOT NULL,
    medios            JSONB        NOT NULL DEFAULT '[]',
    modelos           JSONB        NOT NULL DEFAULT '["CUENTA_PROPIA"]',
    modos             JSONB        NOT NULL DEFAULT '["PRUEBA","PRODUCCION"]',
    reembolso_parcial BOOLEAN      NOT NULL DEFAULT TRUE,
    activa            BOOLEAN      NOT NULL DEFAULT FALSE,
    actualizado_en    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- La pasarela simulada solo cobra en modo de prueba. Queda activa para desarrollo y demostraciones: en producción un
-- ADMIN la desactiva.
INSERT INTO plataforma.pasarela (codigo, nombre, medios, modelos, modos, reembolso_parcial, activa) VALUES
    ('SIMULADA', 'Pasarela simulada', '["TARJETA","YAPE","PAGO_EFECTIVO"]', '["CUENTA_PROPIA"]', '["PRUEBA"]',
     TRUE, TRUE);

INSERT INTO plataforma.modulo (codigo, nombre, descripcion, base) VALUES
    ('PAGOS_EN_LINEA', 'Pagos en línea',
     'Cobro de los pedidos de la tienda web con la cuenta de pasarela del negocio, reembolsos y conciliación', FALSE);

INSERT INTO plataforma.modulo_dependencia (modulo, depende_de) VALUES
    ('PAGOS_EN_LINEA', 'TIENDA_WEB');

INSERT INTO plataforma.modulo_permiso (modulo, permiso) VALUES
    ('PAGOS_EN_LINEA', 'PAGOS_EN_LINEA:CONFIGURAR'),
    ('PAGOS_EN_LINEA', 'PAGOS_EN_LINEA:VER'),
    ('PAGOS_EN_LINEA', 'PAGOS_EN_LINEA:REEMBOLSAR');

INSERT INTO plataforma.plan_modulo (plan_id, modulo) VALUES
    ('00000000-0000-0000-0000-000000000001', 'PAGOS_EN_LINEA'),
    ('00000000-0000-0000-0000-000000000003', 'PAGOS_EN_LINEA')
ON CONFLICT DO NOTHING;

-- Solo lo necesario para enrutar una notificación: las cuentas viven en la base de la empresa.
CREATE TABLE plataforma.cuenta_pasarela_directorio (
    token       VARCHAR(64)  PRIMARY KEY,
    empresa_id  UUID         NOT NULL REFERENCES plataforma.empresa (id),
    cuenta_id   UUID         NOT NULL UNIQUE,
    creado_en   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Medio de pago de los cobros en línea: no es efectivo y solo lo registra el sistema.
INSERT INTO plataforma.lista_valor_global (id, lista, codigo, nombre, orden, atributos, rubro) VALUES
    (gen_random_uuid(), 'MEDIO_PAGO', 'PAGO_EN_LINEA', 'Pago en línea', 6, '{"enLinea": true, "sistema": true}', NULL);
