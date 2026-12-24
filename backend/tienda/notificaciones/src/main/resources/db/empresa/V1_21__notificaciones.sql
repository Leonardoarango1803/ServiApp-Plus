-- Notificaciones y tributos: perfil y declaraciones tributarias, avisos, preferencias y envíos

CREATE TABLE regimen_tributario (
    id             UUID PRIMARY KEY,
    desde          DATE        NOT NULL,
    regimen        VARCHAR(10) NOT NULL CHECK (regimen IN ('NRUS', 'RER', 'RMT', 'GENERAL')),
    nota           VARCHAR(300),
    estado         VARCHAR(12) NOT NULL DEFAULT 'VIGENTE' CHECK (estado IN ('VIGENTE', 'REEMPLAZADO')),
    usuario_id     UUID,
    registrado_en  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_regimen_vigente ON regimen_tributario (desde) WHERE estado = 'VIGENTE';

CREATE TABLE perfil_tributario (
    id                  SMALLINT PRIMARY KEY CHECK (id = 1),
    buen_contribuyente  BOOLEAN     NOT NULL DEFAULT FALSE,
    plame               BOOLEAN     NOT NULL DEFAULT FALSE,
    usuario_id          UUID,
    actualizado_en      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE declaracion (
    id             UUID PRIMARY KEY,
    obligacion     VARCHAR(20)  NOT NULL CHECK (obligacion IN ('CUOTA_NRUS', 'IGV_RENTA', 'PLAME', 'RENTA_ANUAL')),
    periodo        VARCHAR(7)   NOT NULL,
    presentada_en  DATE         NOT NULL,
    numero_orden   VARCHAR(30),
    nota           VARCHAR(300),
    estado         VARCHAR(10)  NOT NULL DEFAULT 'VIGENTE' CHECK (estado IN ('VIGENTE', 'DESHECHA')),
    motivo         VARCHAR(300),
    usuario_id     UUID,
    registrado_en  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    deshecha_por   UUID,
    deshecha_en    TIMESTAMPTZ
);
CREATE UNIQUE INDEX ux_declaracion_vigente ON declaracion (obligacion, periodo) WHERE estado = 'VIGENTE';

CREATE TABLE aviso (
    id             UUID PRIMARY KEY,
    fuente         VARCHAR(30)   NOT NULL,
    referencia_id  UUID          NOT NULL,
    huella         VARCHAR(64)   NOT NULL,
    titulo         VARCHAR(300)  NOT NULL,
    contraparte    VARCHAR(200),
    monto          NUMERIC(14,2),
    vencimiento    DATE          NOT NULL,
    estado         VARCHAR(10)   NOT NULL DEFAULT 'ACTIVO' CHECK (estado IN ('ACTIVO', 'RESUELTO')),
    creado_en      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    resuelto_en    TIMESTAMPTZ
);
CREATE UNIQUE INDEX ux_aviso_activo ON aviso (huella) WHERE estado = 'ACTIVO';
CREATE INDEX ix_aviso_estado ON aviso (estado, vencimiento);

CREATE TABLE aviso_usuario (
    id             UUID PRIMARY KEY,
    aviso_id       UUID        NOT NULL REFERENCES aviso (id),
    usuario_id     UUID        NOT NULL,
    leido_en       TIMESTAMPTZ,
    descartado_en  TIMESTAMPTZ,
    UNIQUE (aviso_id, usuario_id)
);
CREATE INDEX ix_aviso_usuario ON aviso_usuario (usuario_id);

CREATE TABLE preferencia_notificacion (
    usuario_id         UUID PRIMARY KEY,
    correo_activo      BOOLEAN     NOT NULL DEFAULT FALSE,
    whatsapp_activo    BOOLEAN     NOT NULL DEFAULT FALSE,
    telefono           VARCHAR(15),
    consentimiento_en  TIMESTAMPTZ,
    actualizado_en     TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE envio_notificacion (
    id              UUID PRIMARY KEY,
    usuario_id      UUID        NOT NULL,
    canal           VARCHAR(10) NOT NULL CHECK (canal IN ('CORREO', 'WHATSAPP')),
    fecha           DATE        NOT NULL,
    estado          VARCHAR(10) NOT NULL CHECK (estado IN ('PENDIENTE', 'ENVIADO', 'FALLIDO', 'OMITIDO')),
    intentos        INTEGER     NOT NULL DEFAULT 0,
    motivo          VARCHAR(300),
    destino         VARCHAR(120),
    vencidos        INTEGER     NOT NULL DEFAULT 0,
    por_vencer      INTEGER     NOT NULL DEFAULT 0,
    registrado_en   TIMESTAMPTZ NOT NULL DEFAULT now(),
    actualizado_en  TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (usuario_id, canal, fecha)
);
CREATE INDEX ix_envio_fecha ON envio_notificacion (fecha, estado);
