-- Plataforma SaaS (base de control, esquema plataforma)
CREATE SCHEMA IF NOT EXISTS plataforma;

CREATE TABLE plataforma.rubro (
    codigo  VARCHAR(40) PRIMARY KEY,
    nombre  VARCHAR(100) NOT NULL
);

CREATE TABLE plataforma.modulo (
    codigo       VARCHAR(40) PRIMARY KEY,
    nombre       VARCHAR(100) NOT NULL,
    descripcion  VARCHAR(500),
    base         BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE plataforma.modulo_dependencia (
    modulo      VARCHAR(40) NOT NULL REFERENCES plataforma.modulo (codigo),
    depende_de  VARCHAR(40) NOT NULL REFERENCES plataforma.modulo (codigo),
    PRIMARY KEY (modulo, depende_de)
);

CREATE TABLE plataforma.modulo_permiso (
    modulo   VARCHAR(40) NOT NULL REFERENCES plataforma.modulo (codigo),
    permiso  VARCHAR(80) NOT NULL,
    PRIMARY KEY (modulo, permiso)
);

CREATE TABLE plataforma.plan (
    id             UUID PRIMARY KEY,
    codigo         VARCHAR(40)   NOT NULL UNIQUE,
    nombre         VARCHAR(100)  NOT NULL,
    precio         NUMERIC(12,2) NOT NULL DEFAULT 0,
    duracion_dias  INTEGER,
    es_prueba      BOOLEAN       NOT NULL DEFAULT FALSE,
    activo         BOOLEAN       NOT NULL DEFAULT TRUE
);

CREATE TABLE plataforma.plan_modulo (
    plan_id  UUID        NOT NULL REFERENCES plataforma.plan (id),
    modulo   VARCHAR(40) NOT NULL REFERENCES plataforma.modulo (codigo),
    PRIMARY KEY (plan_id, modulo)
);

CREATE TABLE plataforma.plan_limite (
    plan_id  UUID        NOT NULL REFERENCES plataforma.plan (id),
    recurso  VARCHAR(40) NOT NULL,
    maximo   INTEGER     NOT NULL,
    PRIMARY KEY (plan_id, recurso)
);

CREATE TABLE plataforma.empresa (
    id                  UUID PRIMARY KEY,
    ruc                 CHAR(11)     NOT NULL UNIQUE,
    razon_social        VARCHAR(200) NOT NULL,
    tipo_contribuyente  VARCHAR(20)  NOT NULL,
    rubro               VARCHAR(40)  NOT NULL REFERENCES plataforma.rubro (codigo),
    correo_contacto     VARCHAR(200) NOT NULL,
    telefono            VARCHAR(30),
    estado              VARCHAR(30)  NOT NULL,
    plan_id             UUID         NOT NULL REFERENCES plataforma.plan (id),
    prioritaria         BOOLEAN      NOT NULL DEFAULT FALSE,
    nombre_bd           VARCHAR(63)  NOT NULL UNIQUE,
    vence_en            DATE,
    activada_en         TIMESTAMPTZ,
    error               TEXT,
    creado_en           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    modificado_en       TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Módulos contratados por empresa: fuente de verdad del acceso
CREATE TABLE plataforma.empresa_modulo (
    empresa_id  UUID        NOT NULL REFERENCES plataforma.empresa (id),
    modulo      VARCHAR(40) NOT NULL REFERENCES plataforma.modulo (codigo),
    origen      VARCHAR(20) NOT NULL,
    inicio      DATE        NOT NULL,
    fin         DATE,
    PRIMARY KEY (empresa_id, modulo)
);

CREATE TABLE plataforma.empresa_esquema (
    empresa_id      UUID PRIMARY KEY REFERENCES plataforma.empresa (id),
    version         VARCHAR(50),
    estado          VARCHAR(20) NOT NULL,
    error           TEXT,
    actualizado_en  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE plataforma.trabajo_aprovisionamiento (
    id              UUID PRIMARY KEY,
    empresa_id      UUID        NOT NULL REFERENCES plataforma.empresa (id),
    prioridad       INTEGER     NOT NULL DEFAULT 0,
    estado          VARCHAR(20) NOT NULL,
    intentos        INTEGER     NOT NULL DEFAULT 0,
    administrador   UUID        NOT NULL,
    error           TEXT,
    creado_en       TIMESTAMPTZ NOT NULL DEFAULT now(),
    actualizado_en  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_trabajo_cola ON plataforma.trabajo_aprovisionamiento (estado, prioridad DESC, creado_en);

CREATE TABLE plataforma.parametro_global (
    codigo       VARCHAR(80) PRIMARY KEY,
    tipo_dato    VARCHAR(20) NOT NULL,
    valor        TEXT        NOT NULL,
    protegido    BOOLEAN     NOT NULL DEFAULT FALSE,
    descripcion  VARCHAR(300)
);

CREATE TABLE plataforma.parametro_global_historial (
    id              UUID PRIMARY KEY,
    codigo          VARCHAR(80) NOT NULL,
    valor_anterior  TEXT,
    valor_nuevo     TEXT        NOT NULL,
    usuario_id      UUID,
    fecha           TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Ítems de listas de valores globales y semillas por rubro (rubro NULL = todos los rubros)
CREATE TABLE plataforma.lista_valor_global (
    id         UUID PRIMARY KEY,
    lista      VARCHAR(60)  NOT NULL,
    codigo     VARCHAR(60)  NOT NULL,
    nombre     VARCHAR(120) NOT NULL,
    orden      INTEGER      NOT NULL DEFAULT 0,
    atributos  JSONB,
    rubro      VARCHAR(40) REFERENCES plataforma.rubro (codigo)
);
CREATE UNIQUE INDEX ux_lista_global ON plataforma.lista_valor_global (lista, codigo, coalesce(rubro, ''));

CREATE TABLE plataforma.inconsistencia_modulo (
    id          UUID PRIMARY KEY,
    empresa_id  UUID        NOT NULL,
    modulo      VARCHAR(40) NOT NULL,
    detalle     VARCHAR(300) NOT NULL,
    fecha       TIMESTAMPTZ NOT NULL DEFAULT now()
);
