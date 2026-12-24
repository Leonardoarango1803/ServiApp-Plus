-- Estado de los módulos en la empresa (ACTIVO = visible y funcional)
CREATE TABLE modulo_empresa (
    codigo          VARCHAR(40) PRIMARY KEY,
    estado          VARCHAR(20) NOT NULL,
    contratado      BOOLEAN     NOT NULL,
    actualizado_en  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE sede (
    id              UUID PRIMARY KEY,
    codigo          VARCHAR(30)  NOT NULL UNIQUE,
    nombre          VARCHAR(120) NOT NULL,
    direccion       VARCHAR(300),
    principal       BOOLEAN      NOT NULL DEFAULT FALSE,
    activo          BOOLEAN      NOT NULL DEFAULT TRUE,
    creado_por      UUID,
    creado_en       TIMESTAMPTZ,
    modificado_por  UUID,
    modificado_en   TIMESTAMPTZ
);
CREATE UNIQUE INDEX ux_sede_principal ON sede (principal) WHERE principal;

-- Parámetros propios de la empresa (sede_id NULL) o de una sede
CREATE TABLE parametro (
    id              UUID PRIMARY KEY,
    codigo          VARCHAR(80)  NOT NULL,
    sede_id         UUID REFERENCES sede (id),
    tipo_dato       VARCHAR(20)  NOT NULL,
    valor           TEXT         NOT NULL,
    descripcion     VARCHAR(300),
    creado_por      UUID,
    creado_en       TIMESTAMPTZ,
    modificado_por  UUID,
    modificado_en   TIMESTAMPTZ
);
CREATE UNIQUE INDEX ux_parametro ON parametro (codigo, coalesce(sede_id, '00000000-0000-0000-0000-000000000000'));

CREATE TABLE parametro_historial (
    id              UUID PRIMARY KEY,
    codigo          VARCHAR(80) NOT NULL,
    sede_id         UUID,
    valor_anterior  TEXT,
    valor_nuevo     TEXT        NOT NULL,
    usuario_id      UUID,
    fecha           TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_parametro_historial ON parametro_historial (codigo, fecha);

-- Listas de valores: ítems copiados de la plataforma (GLOBAL) y propios (EMPRESA)
CREATE TABLE lista_valor_item (
    id              UUID PRIMARY KEY,
    lista           VARCHAR(60)  NOT NULL,
    codigo          VARCHAR(60)  NOT NULL,
    nombre          VARCHAR(120) NOT NULL,
    orden           INTEGER      NOT NULL DEFAULT 0,
    activo          BOOLEAN      NOT NULL DEFAULT TRUE,
    atributos       JSONB,
    origen          VARCHAR(20)  NOT NULL,
    creado_por      UUID,
    creado_en       TIMESTAMPTZ,
    modificado_por  UUID,
    modificado_en   TIMESTAMPTZ,
    UNIQUE (lista, codigo)
);
