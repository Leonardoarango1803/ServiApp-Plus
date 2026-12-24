CREATE TABLE puesto (
    id                  UUID PRIMARY KEY,
    nombre              VARCHAR(120)  NOT NULL UNIQUE,
    descripcion         VARCHAR(500),
    tipo_remuneracion   VARCHAR(20)   NOT NULL,
    monto_base          NUMERIC(14,2) NOT NULL,
    activo              BOOLEAN       NOT NULL DEFAULT TRUE,
    creado_por          UUID,
    creado_en           TIMESTAMPTZ,
    modificado_por      UUID,
    modificado_en       TIMESTAMPTZ
);

CREATE TABLE puesto_remuneracion (
    id             UUID PRIMARY KEY,
    puesto_id      UUID          NOT NULL REFERENCES puesto (id),
    monto          NUMERIC(14,2) NOT NULL,
    vigente_desde  DATE          NOT NULL,
    registrado_en  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    usuario_id     UUID
);

CREATE TABLE empleado (
    id                UUID PRIMARY KEY,
    tipo_documento    VARCHAR(20)  NOT NULL,
    numero_documento  VARCHAR(20)  NOT NULL,
    nombres           VARCHAR(120) NOT NULL,
    apellidos         VARCHAR(120) NOT NULL,
    telefono          VARCHAR(30),
    fecha_ingreso     DATE         NOT NULL,
    puesto_id         UUID         NOT NULL REFERENCES puesto (id),
    sede_id           UUID         NOT NULL,
    estado            VARCHAR(20)  NOT NULL,
    fecha_cese        DATE,
    motivo_cese       VARCHAR(300),
    usuario_id        UUID,
    creado_por        UUID,
    creado_en         TIMESTAMPTZ,
    modificado_por    UUID,
    modificado_en     TIMESTAMPTZ,
    UNIQUE (tipo_documento, numero_documento)
);

CREATE TABLE turno (
    id                UUID PRIMARY KEY,
    nombre            VARCHAR(60) NOT NULL UNIQUE,
    hora_inicio       TIME        NOT NULL,
    hora_fin          TIME        NOT NULL,
    descanso_minutos  INTEGER     NOT NULL DEFAULT 0,
    activo            BOOLEAN     NOT NULL DEFAULT TRUE,
    creado_por        UUID,
    creado_en         TIMESTAMPTZ,
    modificado_por    UUID,
    modificado_en     TIMESTAMPTZ
);

-- Asignación de un turno a un empleado en una fecha; inicio/fin permiten detectar superposiciones
CREATE TABLE horario (
    id           UUID PRIMARY KEY,
    empleado_id  UUID      NOT NULL REFERENCES empleado (id),
    turno_id     UUID      NOT NULL REFERENCES turno (id),
    fecha        DATE      NOT NULL,
    inicio       TIMESTAMP NOT NULL,
    fin          TIMESTAMP NOT NULL,
    creado_por      UUID,
    creado_en       TIMESTAMPTZ,
    modificado_por  UUID,
    modificado_en   TIMESTAMPTZ
);
CREATE INDEX ix_horario_empleado ON horario (empleado_id, inicio);
