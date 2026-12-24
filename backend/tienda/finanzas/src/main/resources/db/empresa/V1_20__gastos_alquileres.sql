-- Gastos fijos programados y contratos de alquiler cobrados y pagados (módulo FINANZAS)

-- Gasto recurrente: forma FIJO (mismo monto cada período) o RECIBO (estimado que se reemplaza por el recibo real)
CREATE TABLE gasto_fijo (
    id              UUID PRIMARY KEY,
    nombre          VARCHAR(120)  NOT NULL,
    categoria       VARCHAR(50)   NOT NULL,
    frecuencia      VARCHAR(12)   NOT NULL,
    meses           INTEGER       NOT NULL CHECK (meses IN (1, 2, 3, 6, 12)),
    dia             INTEGER       NOT NULL CHECK (dia BETWEEN 1 AND 31),
    mes_inicio      DATE          NOT NULL,
    mes_fin         DATE,
    sede_id         UUID,
    proveedor_id    UUID,
    proveedor       VARCHAR(200),
    suministro      VARCHAR(60),
    forma           VARCHAR(10)   NOT NULL CHECK (forma IN ('FIJO', 'RECIBO')),
    monto           NUMERIC(14,2),
    estimado        NUMERIC(14,2),
    activo          BOOLEAN       NOT NULL DEFAULT TRUE,
    nota            VARCHAR(300),
    creado_por      UUID,
    creado_en       TIMESTAMPTZ,
    modificado_por  UUID,
    modificado_en   TIMESTAMPTZ
);

-- Obligación de un período del gasto
CREATE TABLE gasto_obligacion (
    id               UUID PRIMARY KEY,
    gasto_id         UUID          NOT NULL REFERENCES gasto_fijo (id),
    periodo_inicio   DATE          NOT NULL,
    periodo_fin      DATE          NOT NULL,
    vencimiento      DATE          NOT NULL,
    categoria        VARCHAR(50)   NOT NULL,
    estimado         NUMERIC(14,2),
    monto            NUMERIC(14,2) NOT NULL DEFAULT 0,
    pagado           NUMERIC(14,2) NOT NULL DEFAULT 0,
    recibo           BOOLEAN       NOT NULL DEFAULT FALSE,
    recibo_numero    VARCHAR(60),
    recibo_emision   DATE,
    omitida          BOOLEAN       NOT NULL DEFAULT FALSE,
    motivo_omision   VARCHAR(300),
    CONSTRAINT ux_gasto_obligacion UNIQUE (gasto_id, periodo_inicio)
);
CREATE INDEX ix_gasto_obligacion_vencimiento ON gasto_obligacion (vencimiento);

CREATE TABLE gasto_pago (
    id                UUID PRIMARY KEY,
    obligacion_id     UUID          NOT NULL REFERENCES gasto_obligacion (id),
    fecha             DATE          NOT NULL,
    monto             NUMERIC(14,2) NOT NULL CHECK (monto > 0),
    origen            VARCHAR(10)   NOT NULL,
    sede_id           UUID,
    caja_id           UUID,
    apartado_id       UUID,
    cuenta_id         UUID,
    medio             VARCHAR(60),
    referencia        VARCHAR(100),
    movimiento_id     UUID,
    estado            VARCHAR(10)   NOT NULL,
    motivo_anulacion  VARCHAR(300),
    anulado_por       UUID,
    anulado_en        TIMESTAMPTZ,
    idempotencia      VARCHAR(100)  UNIQUE,
    creado_por        UUID,
    creado_en         TIMESTAMPTZ,
    modificado_por    UUID,
    modificado_en     TIMESTAMPTZ
);
CREATE INDEX ix_gasto_pago ON gasto_pago (obligacion_id);

-- Contrato de alquiler: COBRADO (la tienda alquila un espacio) o PAGADO (la tienda alquila un local)
CREATE TABLE alquiler_contrato (
    id                  UUID PRIMARY KEY,
    numero              VARCHAR(20)   NOT NULL UNIQUE,
    direccion           VARCHAR(10)   NOT NULL CHECK (direccion IN ('COBRADO', 'PAGADO')),
    contraparte         VARCHAR(200)  NOT NULL,
    documento           VARCHAR(20),
    telefono            VARCHAR(30),
    espacio             VARCHAR(200)  NOT NULL,
    sede_id             UUID,
    inicio              DATE          NOT NULL,
    fin                 DATE,
    dia_pago            INTEGER       NOT NULL CHECK (dia_pago BETWEEN 1 AND 31),
    renta               NUMERIC(14,2) NOT NULL CHECK (renta > 0),
    contrato_local_id   UUID          REFERENCES alquiler_contrato (id),
    garantia            NUMERIC(14,2),
    garantia_estado     VARCHAR(12)   NOT NULL DEFAULT 'SIN_GARANTIA',
    mora_tipo           VARCHAR(10),
    mora_monto          NUMERIC(14,2),
    mora_gracia         INTEGER       NOT NULL DEFAULT 0,
    estado              VARCHAR(12)   NOT NULL,
    nota                VARCHAR(300),
    motivo_anulacion    VARCHAR(300),
    idempotencia        VARCHAR(100)  UNIQUE,
    creado_por          UUID,
    creado_en           TIMESTAMPTZ,
    modificado_por      UUID,
    modificado_en       TIMESTAMPTZ
);
CREATE INDEX ix_alquiler_contrato ON alquiler_contrato (direccion, estado);

-- Renta vigente desde un mes: la primera es la del contrato y las siguientes son ajustes
CREATE TABLE alquiler_renta (
    id             UUID PRIMARY KEY,
    contrato_id    UUID          NOT NULL REFERENCES alquiler_contrato (id),
    desde          DATE          NOT NULL,
    renta          NUMERIC(14,2) NOT NULL CHECK (renta > 0),
    nota           VARCHAR(300),
    usuario_id     UUID,
    registrado_en  TIMESTAMPTZ   NOT NULL
);

CREATE TABLE alquiler_cuota (
    id              UUID PRIMARY KEY,
    contrato_id     UUID          NOT NULL REFERENCES alquiler_contrato (id),
    mes             DATE          NOT NULL,
    vencimiento     DATE          NOT NULL,
    renta           NUMERIC(14,2) NOT NULL,
    mora            NUMERIC(14,2) NOT NULL DEFAULT 0,
    mora_condonada  NUMERIC(14,2) NOT NULL DEFAULT 0,
    -- La mora dejó de calcularse: la cuota se saldó o se condonó
    mora_fijada     BOOLEAN       NOT NULL DEFAULT FALSE,
    pagado_renta    NUMERIC(14,2) NOT NULL DEFAULT 0,
    pagado_mora     NUMERIC(14,2) NOT NULL DEFAULT 0,
    CONSTRAINT ux_alquiler_cuota UNIQUE (contrato_id, mes)
);

-- Gasto fijo del local que el inquilino reembolsa: monto fijo o porcentaje del monto real
CREATE TABLE alquiler_servicio (
    id           UUID PRIMARY KEY,
    contrato_id  UUID          NOT NULL REFERENCES alquiler_contrato (id),
    gasto_id     UUID          NOT NULL REFERENCES gasto_fijo (id),
    tipo         VARCHAR(10)   NOT NULL CHECK (tipo IN ('MONTO', 'PORCENTAJE')),
    valor        NUMERIC(14,4) NOT NULL CHECK (valor > 0),
    CONSTRAINT ux_alquiler_servicio UNIQUE (contrato_id, gasto_id)
);

CREATE TABLE alquiler_cargo (
    id             UUID PRIMARY KEY,
    contrato_id    UUID          NOT NULL REFERENCES alquiler_contrato (id),
    cuota_id       UUID          NOT NULL REFERENCES alquiler_cuota (id),
    concepto       VARCHAR(200)  NOT NULL,
    categoria      VARCHAR(50),
    monto          NUMERIC(14,2) NOT NULL CHECK (monto > 0),
    pagado         NUMERIC(14,2) NOT NULL DEFAULT 0,
    servicio_id    UUID,
    obligacion_id  UUID,
    usuario_id     UUID,
    registrado_en  TIMESTAMPTZ   NOT NULL
);
CREATE INDEX ix_alquiler_cargo ON alquiler_cargo (cuota_id);
CREATE INDEX ix_alquiler_cargo_obligacion ON alquiler_cargo (obligacion_id);

CREATE TABLE alquiler_pago (
    id                UUID PRIMARY KEY,
    contrato_id       UUID          NOT NULL REFERENCES alquiler_contrato (id),
    fecha             DATE          NOT NULL,
    monto             NUMERIC(14,2) NOT NULL CHECK (monto > 0),
    origen            VARCHAR(10)   NOT NULL,
    sede_id           UUID,
    caja_id           UUID,
    apartado_id       UUID,
    cuenta_id         UUID,
    medio             VARCHAR(60),
    referencia        VARCHAR(100),
    -- Cobro o pago hecho con la garantía al finalizar el contrato
    con_garantia      BOOLEAN       NOT NULL DEFAULT FALSE,
    estado            VARCHAR(10)   NOT NULL,
    motivo_anulacion  VARCHAR(300),
    anulado_por       UUID,
    anulado_en        TIMESTAMPTZ,
    idempotencia      VARCHAR(100)  UNIQUE,
    creado_por        UUID,
    creado_en         TIMESTAMPTZ,
    modificado_por    UUID,
    modificado_en     TIMESTAMPTZ
);
CREATE INDEX ix_alquiler_pago ON alquiler_pago (contrato_id);

CREATE TABLE alquiler_aplicacion (
    id        UUID PRIMARY KEY,
    pago_id   UUID          NOT NULL REFERENCES alquiler_pago (id),
    cuota_id  UUID          NOT NULL REFERENCES alquiler_cuota (id),
    cargo_id  UUID          REFERENCES alquiler_cargo (id),
    concepto  VARCHAR(10)   NOT NULL CHECK (concepto IN ('RENTA', 'CARGO', 'MORA')),
    monto     NUMERIC(14,2) NOT NULL CHECK (monto > 0),
    -- El pago saldó la cuota y fijó su mora; al anularlo vuelve a calcularse
    fijo      BOOLEAN       NOT NULL DEFAULT FALSE
);
CREATE INDEX ix_alquiler_aplicacion_pago ON alquiler_aplicacion (pago_id);
CREATE INDEX ix_alquiler_aplicacion_cuota ON alquiler_aplicacion (cuota_id);

-- Movimientos de dinero de un cobro o pago, uno por categoría
CREATE TABLE alquiler_pago_movimiento (
    id             UUID PRIMARY KEY,
    pago_id        UUID          NOT NULL REFERENCES alquiler_pago (id),
    categoria      VARCHAR(50)   NOT NULL,
    monto          NUMERIC(14,2) NOT NULL,
    movimiento_id  UUID          NOT NULL
);
CREATE INDEX ix_alquiler_pago_movimiento ON alquiler_pago_movimiento (pago_id);

-- Garantía: entrada o salida inicial, aplicación a la deuda, descuentos por daños y devolución
CREATE TABLE alquiler_garantia (
    id               UUID PRIMARY KEY,
    contrato_id      UUID          NOT NULL REFERENCES alquiler_contrato (id),
    tipo             VARCHAR(20)   NOT NULL,
    fecha            DATE          NOT NULL,
    monto            NUMERIC(14,2) NOT NULL CHECK (monto > 0),
    concepto         VARCHAR(200),
    origen           VARCHAR(10)   NOT NULL,
    sede_id          UUID,
    caja_id          UUID,
    apartado_id      UUID,
    cuenta_id        UUID,
    movimiento_id    UUID,
    movimiento2_id   UUID,
    pago_id          UUID,
    usuario_id       UUID,
    registrado_en    TIMESTAMPTZ   NOT NULL
);
CREATE INDEX ix_alquiler_garantia ON alquiler_garantia (contrato_id);

-- Historial: ajustes de renta, condonaciones de mora, finalización y anulación
CREATE TABLE alquiler_evento (
    id             UUID PRIMARY KEY,
    contrato_id    UUID          NOT NULL REFERENCES alquiler_contrato (id),
    tipo           VARCHAR(20)   NOT NULL,
    cuota_id       UUID,
    monto          NUMERIC(14,2),
    detalle        VARCHAR(1000),
    usuario_id     UUID,
    registrado_en  TIMESTAMPTZ   NOT NULL
);
CREATE INDEX ix_alquiler_evento ON alquiler_evento (contrato_id);

-- Empresas existentes: categorías de caja nuevas (las nuevas las copian del catálogo global)
INSERT INTO lista_valor_item (id, lista, codigo, nombre, orden, activo, atributos, origen, creado_en)
SELECT gen_random_uuid(), v.lista, v.codigo, v.nombre, v.orden, TRUE, v.atributos::jsonb, 'GLOBAL', now()
  FROM (VALUES
        ('CATEGORIA_EGRESO_CAJA', 'ALQUILER', 'Alquiler', 17, '{"naturaleza": "GASTO"}'),
        ('CATEGORIA_EGRESO_CAJA', 'GARANTIA_ENTREGADA', 'Garantía entregada', 18,
         '{"naturaleza": "FINANCIAMIENTO", "sistema": true}'),
        ('CATEGORIA_EGRESO_CAJA', 'DEVOLUCION_GARANTIA', 'Devolución de garantía', 19,
         '{"naturaleza": "FINANCIAMIENTO", "sistema": true}'),
        ('CATEGORIA_INGRESO_CAJA', 'ALQUILER_COBRADO', 'Alquiler cobrado', 7, '{"naturaleza": "OTRO_INGRESO"}'),
        ('CATEGORIA_INGRESO_CAJA', 'REEMBOLSO_SERVICIOS', 'Reembolso de servicios', 8,
         '{"naturaleza": "OTRO_INGRESO", "sistema": true}'),
        ('CATEGORIA_INGRESO_CAJA', 'MORA_COBRADA', 'Mora cobrada', 9, '{"naturaleza": "OTRO_INGRESO", "sistema": true}'),
        ('CATEGORIA_INGRESO_CAJA', 'DANOS_COBRADOS', 'Daños cobrados', 10,
         '{"naturaleza": "OTRO_INGRESO", "sistema": true}'),
        ('CATEGORIA_INGRESO_CAJA', 'GARANTIA_RECIBIDA', 'Garantía recibida', 11,
         '{"naturaleza": "FINANCIAMIENTO", "sistema": true}'),
        ('CATEGORIA_INGRESO_CAJA', 'GARANTIA_RECUPERADA', 'Garantía recuperada', 12,
         '{"naturaleza": "FINANCIAMIENTO", "sistema": true}')
       ) AS v (lista, codigo, nombre, orden, atributos)
 WHERE EXISTS (SELECT 1 FROM lista_valor_item WHERE lista = 'MEDIO_PAGO')
ON CONFLICT (lista, codigo) DO NOTHING;
