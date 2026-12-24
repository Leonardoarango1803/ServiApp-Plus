-- Asistencia diaria, condiciones de pago por empleado, cargos al personal y periodos de pago (planilla)

-- ---------- Empleado: régimen y condiciones de pago ----------

ALTER TABLE empleado
    ADD COLUMN regimen_laboral VARCHAR(20) NOT NULL DEFAULT 'SIN_PLANILLA'
        CHECK (regimen_laboral IN ('SIN_PLANILLA', 'MYPE_MICRO', 'MYPE_PEQUENA', 'GENERAL')),
    ADD COLUMN sistema_pension VARCHAR(10) NOT NULL DEFAULT 'NINGUNO'
        CHECK (sistema_pension IN ('NINGUNO', 'ONP', 'AFP')),
    ADD COLUMN afp VARCHAR(20) CHECK (afp IN ('INTEGRA', 'PRIMA', 'PROFUTURO', 'HABITAT')),
    ADD COLUMN cuspp VARCHAR(20),
    ADD COLUMN tipo_empleado VARCHAR(20) NOT NULL DEFAULT 'PERMANENTE'
        CHECK (tipo_empleado IN ('PERMANENTE', 'EVENTUAL')),
    ADD COLUMN fin_previsto DATE,
    ADD COLUMN frecuencia_pago VARCHAR(20) NOT NULL DEFAULT 'SEMANAL'
        CHECK (frecuencia_pago IN ('DIARIA', 'SEMANAL', 'QUINCENAL', 'MENSUAL', 'AL_TERMINO')),
    ADD COLUMN dia_pago SMALLINT CHECK (dia_pago BETWEEN 1 AND 7),
    ADD COLUMN inicio_pagos DATE;

-- Empleados existentes: frecuencia según su puesto y pagos desde hoy, sin reclamar periodos anteriores al sistema
UPDATE empleado e
   SET frecuencia_pago = CASE p.tipo_remuneracion WHEN 'MENSUAL' THEN 'MENSUAL'
                                                  WHEN 'QUINCENAL' THEN 'QUINCENAL' ELSE 'SEMANAL' END,
       dia_pago = CASE WHEN p.tipo_remuneracion IN ('MENSUAL', 'QUINCENAL') THEN NULL
                       ELSE extract(isodow FROM e.fecha_ingreso - 1)::smallint END,
       inicio_pagos = greatest(e.fecha_ingreso, (now() AT TIME ZONE 'America/Lima')::date)
  FROM puesto p
 WHERE p.id = e.puesto_id;

ALTER TABLE empleado ALTER COLUMN inicio_pagos SET NOT NULL;

-- Historial de tarifas o sueldo por fecha de vigencia
CREATE TABLE condicion_pago (
    id                 UUID PRIMARY KEY,
    empleado_id        UUID          NOT NULL REFERENCES empleado (id),
    vigente_desde      DATE          NOT NULL,
    modalidad          VARCHAR(20)   NOT NULL CHECK (modalidad IN ('POR_DIA', 'SUELDO_FIJO')),
    tarifa_completo    NUMERIC(14,2) CHECK (tarifa_completo >= 0),
    tarifa_medio       NUMERIC(14,2) CHECK (tarifa_medio >= 0),
    tarifa_hora_extra  NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (tarifa_hora_extra >= 0),
    sueldo             NUMERIC(14,2) CHECK (sueldo >= 0),
    registrado_en      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    usuario_id         UUID,
    UNIQUE (empleado_id, vigente_desde)
);

INSERT INTO condicion_pago (id, empleado_id, vigente_desde, modalidad, tarifa_completo, tarifa_medio, sueldo)
SELECT gen_random_uuid(), e.id, e.fecha_ingreso,
       CASE WHEN p.tipo_remuneracion IN ('MENSUAL', 'QUINCENAL', 'SEMANAL') THEN 'SUELDO_FIJO' ELSE 'POR_DIA' END,
       CASE p.tipo_remuneracion WHEN 'DIARIA' THEN p.monto_base WHEN 'POR_HORA' THEN 0 END,
       CASE p.tipo_remuneracion WHEN 'DIARIA' THEN round(p.monto_base / 2, 2) WHEN 'POR_HORA' THEN 0 END,
       CASE WHEN p.tipo_remuneracion IN ('MENSUAL', 'QUINCENAL', 'SEMANAL') THEN p.monto_base END
  FROM empleado e JOIN puesto p ON p.id = e.puesto_id;

-- ---------- Turnos: jornada completa o media ----------

ALTER TABLE turno
    ADD COLUMN jornada VARCHAR(10) NOT NULL DEFAULT 'COMPLETA' CHECK (jornada IN ('COMPLETA', 'MEDIA'));

-- ---------- Adelantos → cargos al personal ----------

ALTER TABLE adelanto RENAME TO cargo_personal;
ALTER TABLE cargo_personal RENAME COLUMN movimiento_caja_id TO referencia_id;
ALTER INDEX ix_adelanto_empleado RENAME TO ix_cargo_personal_empleado;
ALTER TABLE cargo_personal
    ADD COLUMN tipo VARCHAR(20) NOT NULL DEFAULT 'ADELANTO' CHECK (tipo IN ('ADELANTO', 'CONSUMO')),
    ADD COLUMN descripcion VARCHAR(300),
    ADD COLUMN origen VARCHAR(30),
    ADD COLUMN motivo_condonacion VARCHAR(300),
    ADD CONSTRAINT ck_cargo_personal_estado CHECK (estado IN ('PENDIENTE', 'DESCONTADO', 'CONDONADO', 'ANULADO'));
UPDATE cargo_personal SET origen = 'CAJA', descripcion = 'Adelanto entregado desde la caja';

-- ---------- Asistencia diaria ----------

CREATE TABLE asistencia (
    id              UUID PRIMARY KEY,
    empleado_id     UUID         NOT NULL REFERENCES empleado (id),
    fecha           DATE         NOT NULL,
    marca           VARCHAR(25)  NOT NULL CHECK (marca IN ('COMPLETO', 'MEDIO_DIA', 'DESCANSO', 'FALTA_JUSTIFICADA',
                                                           'FALTA_INJUSTIFICADA')),
    hora_salida     TIME,
    decision        VARCHAR(20)  CHECK (decision IN ('CONTAR_COMPLETO', 'HORAS_EXTRA')),
    horas_extra     NUMERIC(5,2) NOT NULL DEFAULT 0 CHECK (horas_extra >= 0),
    observacion     VARCHAR(300),
    periodo_id      UUID,
    creado_por      UUID,
    creado_en       TIMESTAMPTZ,
    modificado_por  UUID,
    modificado_en   TIMESTAMPTZ,
    UNIQUE (empleado_id, fecha)
);

CREATE TABLE alerta_atendida (
    id              UUID PRIMARY KEY,
    empleado_id     UUID         NOT NULL REFERENCES empleado (id),
    desde           DATE         NOT NULL,
    nota            VARCHAR(300),
    creado_por      UUID,
    creado_en       TIMESTAMPTZ,
    modificado_por  UUID,
    modificado_en   TIMESTAMPTZ,
    UNIQUE (empleado_id, desde)
);

-- ---------- Periodos de pago ----------

CREATE TABLE periodo_pago (
    id                       UUID PRIMARY KEY,
    empleado_id              UUID          NOT NULL REFERENCES empleado (id),
    sede_id                  UUID          NOT NULL,
    tipo                     VARCHAR(20)   NOT NULL CHECK (tipo IN ('REGULAR', 'LIQUIDACION')),
    frecuencia               VARCHAR(20)   NOT NULL,
    modalidad                VARCHAR(20)   NOT NULL,
    desde                    DATE          NOT NULL,
    hasta                    DATE          NOT NULL,
    estado                   VARCHAR(20)   NOT NULL CHECK (estado IN ('BORRADOR', 'CONFIRMADO', 'PAGADO', 'ANULADO')),
    dias_completos           INTEGER       NOT NULL DEFAULT 0,
    medios_dias              INTEGER       NOT NULL DEFAULT 0,
    descansos                INTEGER       NOT NULL DEFAULT 0,
    faltas                   INTEGER       NOT NULL DEFAULT 0,
    sin_marcar               INTEGER       NOT NULL DEFAULT 0,
    horas_extra              NUMERIC(7,2)  NOT NULL DEFAULT 0,
    base                     NUMERIC(14,2) NOT NULL DEFAULT 0,
    descuento_faltas         NUMERIC(14,2) NOT NULL DEFAULT 0,
    descuento_medios         NUMERIC(14,2) NOT NULL DEFAULT 0,
    importe_horas_extra      NUMERIC(14,2) NOT NULL DEFAULT 0,
    bonos                    NUMERIC(14,2) NOT NULL DEFAULT 0,
    otros_descuentos         NUMERIC(14,2) NOT NULL DEFAULT 0,
    pagos_a_cuenta           NUMERIC(14,2) NOT NULL DEFAULT 0,
    cargos_pendientes        NUMERIC(14,2) NOT NULL DEFAULT 0,
    descuento_cargos         NUMERIC(14,2) NOT NULL DEFAULT 0,
    descuento_cargos_fijado  BOOLEAN       NOT NULL DEFAULT FALSE,
    neto                     NUMERIC(14,2) NOT NULL DEFAULT 0,
    condonar_no_cubierto     BOOLEAN,
    motivo_condonacion       VARCHAR(300),
    motivo_anulacion         VARCHAR(300),
    confirmado_por           UUID,
    confirmado_en            TIMESTAMPTZ,
    creado_por               UUID,
    creado_en                TIMESTAMPTZ,
    modificado_por           UUID,
    modificado_en            TIMESTAMPTZ,
    CHECK (hasta >= desde OR tipo = 'LIQUIDACION')
);
CREATE UNIQUE INDEX ux_periodo_pago_empleado_desde ON periodo_pago (empleado_id, desde) WHERE estado <> 'ANULADO';
CREATE INDEX ix_periodo_pago_sede ON periodo_pago (sede_id, hasta);

-- Foto de cada día al calcular, para la boleta
CREATE TABLE periodo_dia (
    id           UUID PRIMARY KEY,
    periodo_id   UUID          NOT NULL REFERENCES periodo_pago (id) ON DELETE CASCADE,
    fecha        DATE          NOT NULL,
    marca        VARCHAR(25),
    horas_extra  NUMERIC(5,2)  NOT NULL DEFAULT 0,
    tarifa       NUMERIC(14,2),
    importe      NUMERIC(14,2) NOT NULL DEFAULT 0
);
CREATE INDEX ix_periodo_dia ON periodo_dia (periodo_id, fecha);

CREATE TABLE periodo_concepto (
    id           UUID PRIMARY KEY,
    periodo_id   UUID          NOT NULL REFERENCES periodo_pago (id) ON DELETE CASCADE,
    tipo         VARCHAR(20)   NOT NULL CHECK (tipo IN ('BONO', 'DESCUENTO')),
    descripcion  VARCHAR(200)  NOT NULL,
    monto        NUMERIC(14,2) NOT NULL CHECK (monto > 0)
);

CREATE TABLE periodo_pago_cuenta (
    id                  UUID PRIMARY KEY,
    periodo_id          UUID          NOT NULL REFERENCES periodo_pago (id) ON DELETE CASCADE,
    movimiento_caja_id  UUID          NOT NULL,
    fecha               DATE          NOT NULL,
    monto               NUMERIC(14,2) NOT NULL,
    excluido            BOOLEAN       NOT NULL DEFAULT FALSE,
    vigente             BOOLEAN       NOT NULL DEFAULT TRUE
);
CREATE UNIQUE INDEX ux_pago_cuenta_movimiento ON periodo_pago_cuenta (movimiento_caja_id)
    WHERE vigente AND NOT excluido;

CREATE TABLE periodo_descuento_cargo (
    id          UUID PRIMARY KEY,
    periodo_id  UUID          NOT NULL REFERENCES periodo_pago (id),
    cargo_id    UUID          NOT NULL REFERENCES cargo_personal (id),
    monto       NUMERIC(14,2) NOT NULL CHECK (monto > 0),
    vigente     BOOLEAN       NOT NULL DEFAULT TRUE,
    creado_en   TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX ix_descuento_cargo ON periodo_descuento_cargo (cargo_id);

CREATE TABLE pago_planilla (
    id                        UUID PRIMARY KEY,
    periodo_id                UUID          NOT NULL REFERENCES periodo_pago (id),
    origen                    VARCHAR(20)   NOT NULL CHECK (origen IN ('CAJA', 'FONDO', 'EXTERNO')),
    monto                     NUMERIC(14,2) NOT NULL,
    fecha                     DATE          NOT NULL,
    medio                     VARCHAR(100),
    numero_operacion          VARCHAR(60),
    caja_id                   UUID,
    sesion_caja_id            UUID,
    movimiento_id             UUID,
    apartado_id               UUID,
    estado                    VARCHAR(20)   NOT NULL CHECK (estado IN ('VIGENTE', 'ANULADO')),
    motivo_anulacion          VARCHAR(300),
    movimiento_reversion_id   UUID,
    idempotencia              VARCHAR(200) UNIQUE,
    creado_por                UUID,
    creado_en                 TIMESTAMPTZ,
    modificado_por            UUID,
    modificado_en             TIMESTAMPTZ
);
CREATE INDEX ix_pago_planilla_periodo ON pago_planilla (periodo_id);
