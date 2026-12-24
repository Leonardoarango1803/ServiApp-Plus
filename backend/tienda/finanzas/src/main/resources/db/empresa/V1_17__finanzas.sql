-- Finanzas: cuentas de dinero (banco, billetera, tarjeta), sus movimientos y liquidaciones, y préstamos recibidos y
-- otorgados con cuotas o períodos de interés, pagos, condonaciones y vínculo con compras

CREATE TABLE cuenta_dinero (
    id               UUID PRIMARY KEY,
    nombre           VARCHAR(120)  NOT NULL,
    tipo             VARCHAR(20)   NOT NULL,
    entidad          VARCHAR(60)   NOT NULL,
    numero           VARCHAR(40),
    sede_id          UUID,
    saldo            NUMERIC(14,2) NOT NULL DEFAULT 0,
    por_liquidar     NUMERIC(14,2) NOT NULL DEFAULT 0,
    comision         NUMERIC(6,3),
    dias_abono       INTEGER,
    cuenta_abono_id  UUID REFERENCES cuenta_dinero (id),
    activo           BOOLEAN       NOT NULL DEFAULT TRUE,
    creado_por       UUID,
    creado_en        TIMESTAMPTZ,
    modificado_por   UUID,
    modificado_en    TIMESTAMPTZ
);
CREATE UNIQUE INDEX ux_cuenta_dinero_nombre ON cuenta_dinero (lower(nombre)) WHERE activo;

CREATE TABLE medio_cuenta (
    id          UUID PRIMARY KEY,
    medio_pago  VARCHAR(40) NOT NULL,
    sede_id     UUID,
    cuenta_id   UUID        NOT NULL REFERENCES cuenta_dinero (id)
);
CREATE UNIQUE INDEX ux_medio_cuenta ON medio_cuenta (medio_pago, coalesce(sede_id, '00000000-0000-0000-0000-000000000000'));

CREATE TABLE liquidacion_tarjeta (
    id              UUID PRIMARY KEY,
    cuenta_id       UUID          NOT NULL REFERENCES cuenta_dinero (id),
    fecha_venta     DATE          NOT NULL,
    bruto           NUMERIC(14,2) NOT NULL DEFAULT 0,
    estado          VARCHAR(15)   NOT NULL,
    monto_recibido  NUMERIC(14,2),
    comision        NUMERIC(14,2),
    fecha_abono     DATE,
    confirmado_por  UUID,
    confirmado_en   TIMESTAMPTZ
);
CREATE UNIQUE INDEX ux_liquidacion_pendiente ON liquidacion_tarjeta (cuenta_id, fecha_venta) WHERE estado = 'PENDIENTE';

CREATE TABLE cuenta_movimiento (
    id              UUID PRIMARY KEY,
    cuenta_id       UUID          NOT NULL REFERENCES cuenta_dinero (id),
    fecha           DATE          NOT NULL,
    tipo            VARCHAR(10)   NOT NULL,
    monto           NUMERIC(14,2) NOT NULL CHECK (monto > 0),
    naturaleza      VARCHAR(30)   NOT NULL,
    categoria       VARCHAR(60),
    origen          VARCHAR(40)   NOT NULL,
    referencia_id   UUID,
    referencia      VARCHAR(100),
    medio_pago      VARCHAR(40),
    proveedor_id    UUID,
    proveedor       VARCHAR(200),
    liquidacion_id  UUID REFERENCES liquidacion_tarjeta (id),
    revierte_id     UUID REFERENCES cuenta_movimiento (id),
    revertido       BOOLEAN       NOT NULL DEFAULT FALSE,
    motivo          VARCHAR(300),
    usuario_id      UUID,
    registrado_en   TIMESTAMPTZ   NOT NULL
);
CREATE INDEX ix_cuenta_movimiento_cuenta ON cuenta_movimiento (cuenta_id, fecha);
CREATE INDEX ix_cuenta_movimiento_origen ON cuenta_movimiento (origen, referencia_id);

-- Lo que cada reporte diario ya aportó a una cuenta por medio de pago
CREATE TABLE aporte_reporte (
    reporte_id  UUID          NOT NULL,
    medio_pago  VARCHAR(40)   NOT NULL,
    cuenta_id   UUID          NOT NULL REFERENCES cuenta_dinero (id),
    monto       NUMERIC(14,2) NOT NULL,
    PRIMARY KEY (reporte_id, medio_pago)
);

CREATE TABLE prestamo (
    id                  UUID PRIMARY KEY,
    numero              VARCHAR(12)   NOT NULL UNIQUE,
    direccion           VARCHAR(10)   NOT NULL,
    contraparte         VARCHAR(200)  NOT NULL,
    documento           VARCHAR(20),
    telefono            VARCHAR(30),
    sede_id             UUID          NOT NULL,
    fecha_desembolso    DATE          NOT NULL,
    capital             NUMERIC(14,2) NOT NULL CHECK (capital > 0),
    capital_pendiente   NUMERIC(14,2) NOT NULL,
    modalidad           VARCHAR(20)   NOT NULL,
    total_devolver      NUMERIC(14,2),
    frecuencia          VARCHAR(15),
    salta_domingos      BOOLEAN       NOT NULL DEFAULT FALSE,
    tasa_tipo           VARCHAR(5),
    tasa                NUMERIC(12,6),
    cargos_cuota        NUMERIC(14,2),
    numero_cuotas       INTEGER,
    primer_vencimiento  DATE,
    destino             VARCHAR(10)   NOT NULL,
    caja_id             UUID,
    sesion_id           UUID,
    apartado_id         UUID,
    cuenta_id           UUID,
    movimiento_id       UUID,
    medio               VARCHAR(60),
    referencia          VARCHAR(100),
    estado              VARCHAR(12)   NOT NULL,
    nota                VARCHAR(300),
    motivo_anulacion    VARCHAR(300),
    anulado_por         UUID,
    anulado_en          TIMESTAMPTZ,
    idempotencia        VARCHAR(100)  UNIQUE,
    creado_por          UUID,
    creado_en           TIMESTAMPTZ,
    modificado_por      UUID,
    modificado_en       TIMESTAMPTZ
);
CREATE INDEX ix_prestamo_estado ON prestamo (direccion, estado);

-- Interés pactado de los préstamos INTERES_MENSUAL, vigente desde el inicio de un período
CREATE TABLE prestamo_interes (
    id           UUID PRIMARY KEY,
    prestamo_id  UUID          NOT NULL REFERENCES prestamo (id),
    desde        DATE          NOT NULL,
    tipo         VARCHAR(12)   NOT NULL,
    valor        NUMERIC(14,4) NOT NULL,
    usuario_id   UUID,
    registrado_en TIMESTAMPTZ  NOT NULL
);

-- Cuotas de los préstamos con cronograma y períodos de interés de los INTERES_MENSUAL
CREATE TABLE prestamo_cuota (
    id              UUID PRIMARY KEY,
    prestamo_id     UUID          NOT NULL REFERENCES prestamo (id),
    numero          INTEGER       NOT NULL,
    inicio          DATE,
    vencimiento     DATE          NOT NULL,
    capital         NUMERIC(14,2) NOT NULL DEFAULT 0,
    interes         NUMERIC(14,2) NOT NULL DEFAULT 0,
    cargos          NUMERIC(14,2) NOT NULL DEFAULT 0,
    pagado_capital  NUMERIC(14,2) NOT NULL DEFAULT 0,
    pagado_interes  NUMERIC(14,2) NOT NULL DEFAULT 0,
    pagado_cargos   NUMERIC(14,2) NOT NULL DEFAULT 0,
    condonado       NUMERIC(14,2) NOT NULL DEFAULT 0,
    -- Interés del período fijado por una cancelación (PROPORCIONAL, COMPLETO o SIN_INTERES)
    fijado          BOOLEAN       NOT NULL DEFAULT FALSE,
    reemplazada     BOOLEAN       NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX ux_prestamo_cuota ON prestamo_cuota (prestamo_id, numero) WHERE NOT reemplazada;

CREATE TABLE prestamo_pago (
    id                UUID PRIMARY KEY,
    prestamo_id       UUID          NOT NULL REFERENCES prestamo (id),
    fecha             DATE          NOT NULL,
    monto             NUMERIC(14,2) NOT NULL CHECK (monto > 0),
    cargos            NUMERIC(14,2) NOT NULL DEFAULT 0,
    interes           NUMERIC(14,2) NOT NULL DEFAULT 0,
    capital           NUMERIC(14,2) NOT NULL DEFAULT 0,
    eleccion          VARCHAR(15),
    origen            VARCHAR(10)   NOT NULL,
    sede_id           UUID          NOT NULL,
    caja_id           UUID,
    apartado_id       UUID,
    cuenta_id         UUID,
    medio             VARCHAR(60),
    referencia        VARCHAR(100),
    mov_interes_id    UUID,
    mov_capital_id    UUID,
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
CREATE INDEX ix_prestamo_pago ON prestamo_pago (prestamo_id);

CREATE TABLE prestamo_pago_aplicacion (
    id        UUID PRIMARY KEY,
    pago_id   UUID          NOT NULL REFERENCES prestamo_pago (id),
    cuota_id  UUID          NOT NULL REFERENCES prestamo_cuota (id),
    cargos    NUMERIC(14,2) NOT NULL DEFAULT 0,
    interes   NUMERIC(14,2) NOT NULL DEFAULT 0,
    capital   NUMERIC(14,2) NOT NULL DEFAULT 0,
    -- La aplicación fijó el interés del período en curso al cancelar; al anular el pago se libera
    fijo      BOOLEAN       NOT NULL DEFAULT FALSE
);

-- Historial del préstamo: condonaciones, reprogramaciones, cambios de interés y anulaciones
CREATE TABLE prestamo_evento (
    id            UUID PRIMARY KEY,
    prestamo_id   UUID          NOT NULL REFERENCES prestamo (id),
    tipo          VARCHAR(20)   NOT NULL,
    cuota_id      UUID,
    monto         NUMERIC(14,2),
    detalle       VARCHAR(1000),
    usuario_id    UUID,
    registrado_en TIMESTAMPTZ   NOT NULL
);

CREATE TABLE prestamo_compra (
    prestamo_id  UUID          NOT NULL REFERENCES prestamo (id),
    compra_id    UUID          NOT NULL,
    monto        NUMERIC(14,2) NOT NULL CHECK (monto > 0),
    PRIMARY KEY (prestamo_id, compra_id)
);
CREATE INDEX ix_prestamo_compra ON prestamo_compra (compra_id);

-- Empresas existentes: entidades financieras y categorías de caja nuevas (las nuevas las copian del catálogo global)
INSERT INTO lista_valor_item (id, lista, codigo, nombre, orden, activo, atributos, origen, creado_en)
SELECT gen_random_uuid(), v.lista, v.codigo, v.nombre, v.orden, TRUE, v.atributos::jsonb, 'GLOBAL', now()
  FROM (VALUES
        ('ENTIDAD_FINANCIERA', 'BCP', 'BCP', 1, NULL),
        ('ENTIDAD_FINANCIERA', 'BBVA', 'BBVA', 2, NULL),
        ('ENTIDAD_FINANCIERA', 'INTERBANK', 'Interbank', 3, NULL),
        ('ENTIDAD_FINANCIERA', 'SCOTIABANK', 'Scotiabank', 4, NULL),
        ('ENTIDAD_FINANCIERA', 'BN', 'Banco de la Nación', 5, NULL),
        ('ENTIDAD_FINANCIERA', 'MIBANCO', 'Mibanco', 6, NULL),
        ('ENTIDAD_FINANCIERA', 'CAJA_AREQUIPA', 'Caja Arequipa', 7, NULL),
        ('ENTIDAD_FINANCIERA', 'CAJA_HUANCAYO', 'Caja Huancayo', 8, NULL),
        ('ENTIDAD_FINANCIERA', 'CAJA_PIURA', 'Caja Piura', 9, NULL),
        ('ENTIDAD_FINANCIERA', 'YAPE', 'Yape', 10, NULL),
        ('ENTIDAD_FINANCIERA', 'PLIN', 'Plin', 11, NULL),
        ('ENTIDAD_FINANCIERA', 'NIUBIZ', 'Niubiz', 12, NULL),
        ('ENTIDAD_FINANCIERA', 'IZIPAY', 'Izipay', 13, NULL),
        ('ENTIDAD_FINANCIERA', 'OTRA', 'Otra', 14, NULL),
        ('CATEGORIA_EGRESO_CAJA', 'PRESTAMO_OTORGADO', 'Préstamo otorgado', 15, '{"naturaleza": "FINANCIAMIENTO"}'),
        ('CATEGORIA_EGRESO_CAJA', 'COMISION_TARJETA', 'Comisión de tarjeta', 16,
         '{"naturaleza": "GASTO_FINANCIERO", "sistema": true}'),
        ('CATEGORIA_INGRESO_CAJA', 'COBRO_PRESTAMO', 'Cobro de préstamo', 4, '{"naturaleza": "FINANCIAMIENTO"}'),
        ('CATEGORIA_INGRESO_CAJA', 'INTERES_COBRADO', 'Interés cobrado', 5, '{"naturaleza": "INGRESO_FINANCIERO"}'),
        ('CATEGORIA_INGRESO_CAJA', 'RETIRO_BANCO', 'Retiro de banco', 6, '{"naturaleza": "TRASLADO", "sistema": true}')
       ) AS v (lista, codigo, nombre, orden, atributos)
 WHERE EXISTS (SELECT 1 FROM lista_valor_item WHERE lista = 'MEDIO_PAGO')
ON CONFLICT (lista, codigo) DO NOTHING;
