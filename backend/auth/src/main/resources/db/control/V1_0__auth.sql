-- Identidades de la plataforma (base de control, esquema auth)
CREATE SCHEMA IF NOT EXISTS auth;

CREATE TABLE auth.usuario (
    id                 UUID PRIMARY KEY,
    correo             VARCHAR(200) NOT NULL,
    nombre             VARCHAR(200) NOT NULL,
    hash_clave         VARCHAR(200) NOT NULL,
    activo             BOOLEAN      NOT NULL DEFAULT TRUE,
    operador           BOOLEAN      NOT NULL DEFAULT FALSE,
    intentos_fallidos  INTEGER      NOT NULL DEFAULT 0,
    bloqueado_hasta    TIMESTAMPTZ,
    creado_en          TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_usuario_correo ON auth.usuario (lower(correo));

-- Pertenencia de un usuario a una empresa
CREATE TABLE auth.membresia (
    usuario_id  UUID        NOT NULL REFERENCES auth.usuario (id),
    empresa_id  UUID        NOT NULL,
    activo      BOOLEAN     NOT NULL DEFAULT TRUE,
    creado_en   TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (usuario_id, empresa_id)
);
CREATE INDEX ix_membresia_empresa ON auth.membresia (empresa_id);

-- Tokens de renovación (solo se guarda el hash). Una familia agrupa las rotaciones de una sesión.
CREATE TABLE auth.token_renovacion (
    id          UUID PRIMARY KEY,
    usuario_id  UUID         NOT NULL REFERENCES auth.usuario (id),
    empresa_id  UUID,
    hash        VARCHAR(100) NOT NULL UNIQUE,
    familia     UUID         NOT NULL,
    usado       BOOLEAN      NOT NULL DEFAULT FALSE,
    revocado    BOOLEAN      NOT NULL DEFAULT FALSE,
    expira_en   TIMESTAMPTZ  NOT NULL,
    creado_en   TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_token_familia ON auth.token_renovacion (familia);
