-- Notificaciones y tributos: módulo NOTIFICACIONES, cronograma tributario de SUNAT y parámetros de los avisos

INSERT INTO plataforma.modulo (codigo, nombre, descripcion, base) VALUES
    ('NOTIFICACIONES', 'Notificaciones',
     'Bandeja de avisos de vencimientos, resumen diario por correo y WhatsApp, y calendario tributario', FALSE);

INSERT INTO plataforma.modulo_permiso (modulo, permiso) VALUES
    ('NOTIFICACIONES', 'NOTIFICACIONES:VER'),
    ('NOTIFICACIONES', 'NOTIFICACIONES:TRIBUTOS'),
    ('NOTIFICACIONES', 'NOTIFICACIONES:GESTIONAR');

INSERT INTO plataforma.plan_modulo (plan_id, modulo) VALUES
    ('00000000-0000-0000-0000-000000000001', 'NOTIFICACIONES'),
    ('00000000-0000-0000-0000-000000000003', 'NOTIFICACIONES')
ON CONFLICT DO NOTHING;

-- Cronograma de vencimientos de SUNAT: una fila por tipo, período y grupo (último dígito del RUC o BC)
CREATE TABLE plataforma.cronograma_tributario (
    id              UUID PRIMARY KEY,
    tipo            VARCHAR(10) NOT NULL CHECK (tipo IN ('MENSUAL', 'ANUAL')),
    periodo         VARCHAR(7)  NOT NULL,
    grupo           VARCHAR(2)  NOT NULL CHECK (grupo IN ('0','1','2','3','4','5','6','7','8','9','BC')),
    vencimiento     DATE        NOT NULL,
    registrado_por  UUID,
    registrado_en   TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (tipo, periodo, grupo)
);

CREATE TABLE plataforma.cronograma_tributario_cambio (
    id                    UUID PRIMARY KEY,
    tipo                  VARCHAR(10) NOT NULL,
    periodo               VARCHAR(7)  NOT NULL,
    grupo                 VARCHAR(2)  NOT NULL,
    vencimiento_anterior  DATE        NOT NULL,
    vencimiento_nuevo     DATE        NOT NULL,
    registrado_por        UUID,
    registrado_en         TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX ix_cronograma_cambio_periodo ON plataforma.cronograma_tributario_cambio (tipo, periodo);

INSERT INTO plataforma.parametro_global (codigo, tipo_dato, valor, protegido, descripcion) VALUES
    ('AVISOS_HORA_RESUMEN', 'TEXTO', '07:00', FALSE,
     'Hora (HH:mm, hora de Lima) del resumen diario de avisos por correo y WhatsApp'),
    ('AVISOS_ANTICIPACION', 'JSON',
     '{"GASTO_FIJO": 3, "ALQUILER": 3, "PRESTAMO": 3, "CUENTA_POR_PAGAR": 3, "CUENTA_POR_COBRAR": 3, "TRIBUTO": 5}',
     FALSE, 'Días de anticipación de los avisos por fuente (0 a 30)');
