-- Caja: cajas por sede, sesiones con arqueo y movimientos; fondo de guardado con apartados

CREATE TABLE caja (
    id              UUID PRIMARY KEY,
    sede_id         UUID         NOT NULL,
    codigo          VARCHAR(30)  NOT NULL,
    nombre          VARCHAR(120) NOT NULL,
    activo          BOOLEAN      NOT NULL DEFAULT TRUE,
    creado_por      UUID,
    creado_en       TIMESTAMPTZ,
    modificado_por  UUID,
    modificado_en   TIMESTAMPTZ,
    UNIQUE (sede_id, codigo)
);

CREATE TABLE caja_sesion (
    id                          UUID PRIMARY KEY,
    caja_id                     UUID          NOT NULL REFERENCES caja (id),
    sede_id                     UUID          NOT NULL,
    usuario_id                  UUID          NOT NULL,
    estado                      VARCHAR(20)   NOT NULL,
    fecha                       DATE          NOT NULL,
    abierta_en                  TIMESTAMPTZ   NOT NULL,
    cerrada_en                  TIMESTAMPTZ,
    cerrada_por                 UUID,
    modo_ventas                 VARCHAR(20),
    fondo_propuesto             NUMERIC(14,2),
    fondo_inicial               NUMERIC(14,2) NOT NULL CHECK (fondo_inicial >= 0),
    diferencia_apertura         NUMERIC(14,2) NOT NULL DEFAULT 0,
    esperado                    NUMERIC(14,2),
    contado                     NUMERIC(14,2),
    desglose                    JSONB,
    declarados                  JSONB,
    diferencia                  NUMERIC(14,2),
    justificacion               VARCHAR(500),
    venta_sin_registro          NUMERIC(14,2),
    ventas_efectivo_calculadas  NUMERIC(14,2),
    guardado                    NUMERIC(14,2),
    queda                       NUMERIC(14,2),
    observaciones               VARCHAR(500)
);
CREATE UNIQUE INDEX ux_caja_sesion_abierta ON caja_sesion (caja_id) WHERE estado = 'ABIERTA';
CREATE UNIQUE INDEX ux_caja_sesion_usuario ON caja_sesion (usuario_id, sede_id) WHERE estado = 'ABIERTA';
CREATE INDEX ix_caja_sesion_fecha ON caja_sesion (sede_id, fecha);
CREATE INDEX ix_caja_sesion_cierre ON caja_sesion (caja_id, cerrada_en);

-- Solo se insertan filas
CREATE TABLE caja_movimiento (
    id             UUID PRIMARY KEY,
    sesion_id      UUID          NOT NULL REFERENCES caja_sesion (id),
    tipo           VARCHAR(10)   NOT NULL,
    origen         VARCHAR(30)   NOT NULL,
    categoria      VARCHAR(60),
    naturaleza     VARCHAR(30),
    medio_pago     VARCHAR(60)   NOT NULL,
    efectivo       BOOLEAN       NOT NULL,
    monto          NUMERIC(14,2) NOT NULL CHECK (monto > 0),
    referencia_id  UUID,
    empleado_id    UUID,
    motivo         VARCHAR(300),
    usuario_id     UUID,
    fecha_hora     TIMESTAMPTZ   NOT NULL
);
CREATE INDEX ix_caja_movimiento_sesion ON caja_movimiento (sesion_id);
CREATE INDEX ix_caja_movimiento_categoria ON caja_movimiento (categoria);

CREATE TABLE fondo_guardado (
    id              UUID PRIMARY KEY,
    sede_id         UUID          NOT NULL UNIQUE,
    saldo_general   NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (saldo_general >= 0)
);

CREATE TABLE fondo_apartado (
    id              UUID PRIMARY KEY,
    sede_id         UUID          NOT NULL,
    nombre          VARCHAR(120)  NOT NULL,
    meta            NUMERIC(14,2) CHECK (meta > 0),
    fecha_objetivo  DATE,
    saldo           NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (saldo >= 0),
    estado          VARCHAR(20)   NOT NULL,
    cumplido_en     TIMESTAMPTZ,
    creado_por      UUID,
    creado_en       TIMESTAMPTZ,
    modificado_por  UUID,
    modificado_en   TIMESTAMPTZ
);
CREATE INDEX ix_fondo_apartado_sede ON fondo_apartado (sede_id, estado);

-- Solo se insertan filas
CREATE TABLE fondo_movimiento (
    id                UUID PRIMARY KEY,
    sede_id           UUID          NOT NULL,
    apartado_id       UUID REFERENCES fondo_apartado (id),
    tipo              VARCHAR(20)   NOT NULL,
    origen            VARCHAR(20)   NOT NULL,
    categoria         VARCHAR(60),
    naturaleza        VARCHAR(30),
    monto             NUMERIC(14,2) NOT NULL CHECK (monto > 0),
    fecha             DATE          NOT NULL,
    responsable       VARCHAR(120),
    banco             VARCHAR(80),
    numero_operacion  VARCHAR(60),
    proveedor         VARCHAR(200),
    motivo            VARCHAR(300),
    sesion_id         UUID,
    traspaso_id       UUID,
    usuario_id        UUID,
    registrado_en     TIMESTAMPTZ   NOT NULL
);
CREATE INDEX ix_fondo_movimiento_sede ON fondo_movimiento (sede_id, fecha);
CREATE INDEX ix_fondo_movimiento_apartado ON fondo_movimiento (apartado_id, fecha);

-- Empresas aprovisionadas antes de este cambio: atributo de efectivo y categorías globales de caja.
-- En una empresa nueva la lista aún está vacía aquí y el aprovisionamiento copia los ítems globales después.
UPDATE lista_valor_item
   SET atributos = coalesce(atributos, '{}'::jsonb) || '{"efectivo": true}'::jsonb
 WHERE lista = 'MEDIO_PAGO' AND codigo = 'EFECTIVO' AND origen = 'GLOBAL';

INSERT INTO lista_valor_item (id, lista, codigo, nombre, orden, activo, atributos, origen, creado_en)
SELECT gen_random_uuid(), v.lista, v.codigo, v.nombre, v.orden, TRUE, v.atributos::jsonb, 'GLOBAL', now()
  FROM (VALUES
    ('CATEGORIA_EGRESO_CAJA', 'GASTO_MENOR', 'Gasto menor', 1, '{"naturaleza": "GASTO"}'),
    ('CATEGORIA_EGRESO_CAJA', 'SERVICIOS', 'Servicios básicos', 2, '{"naturaleza": "GASTO"}'),
    ('CATEGORIA_EGRESO_CAJA', 'INTERES_PRESTAMO', 'Interés de préstamo', 3, '{"naturaleza": "GASTO_FINANCIERO"}'),
    ('CATEGORIA_EGRESO_CAJA', 'PAGO_PERSONAL', 'Pago de personal', 4, '{"naturaleza": "PAGO_PERSONAL"}'),
    ('CATEGORIA_EGRESO_CAJA', 'ADELANTO_PERSONAL', 'Adelanto de personal', 5, '{"naturaleza": "ADELANTO_PERSONAL"}'),
    ('CATEGORIA_EGRESO_CAJA', 'COMPRA_MERCADERIA', 'Compra de mercadería', 6, '{"naturaleza": "COMPRA_MERCADERIA"}'),
    ('CATEGORIA_EGRESO_CAJA', 'PAGO_PRESTAMO', 'Pago de préstamo', 7, '{"naturaleza": "FINANCIAMIENTO"}'),
    ('CATEGORIA_EGRESO_CAJA', 'GUARDADO', 'Guardado', 8, '{"naturaleza": "TRASLADO", "sistema": true}'),
    ('CATEGORIA_EGRESO_CAJA', 'DEPOSITO_BANCO', 'Depósito en banco', 9, '{"naturaleza": "TRASLADO", "deposito": true}'),
    ('CATEGORIA_EGRESO_CAJA', 'RETIRO_DUENO', 'Retiro del dueño', 10, '{"naturaleza": "RETIRO_DUENO"}'),
    ('CATEGORIA_INGRESO_CAJA', 'PRESTAMO_RECIBIDO', 'Préstamo recibido', 1, '{"naturaleza": "FINANCIAMIENTO"}'),
    ('CATEGORIA_INGRESO_CAJA', 'APORTE_DUENO', 'Aporte del dueño', 2, '{"naturaleza": "FINANCIAMIENTO"}'),
    ('CATEGORIA_INGRESO_CAJA', 'REPOSICION_FONDO', 'Reposición de fondo', 3, '{"naturaleza": "TRASLADO"}')
  ) AS v (lista, codigo, nombre, orden, atributos)
 WHERE EXISTS (SELECT 1 FROM lista_valor_item WHERE lista = 'MEDIO_PAGO')
ON CONFLICT (lista, codigo) DO NOTHING;
