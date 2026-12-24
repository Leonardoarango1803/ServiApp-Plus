CREATE TABLE categoria (
    id              UUID PRIMARY KEY,
    nombre          VARCHAR(120) NOT NULL,
    padre_id        UUID REFERENCES categoria (id),
    activo          BOOLEAN      NOT NULL DEFAULT TRUE,
    creado_por      UUID,
    creado_en       TIMESTAMPTZ,
    modificado_por  UUID,
    modificado_en   TIMESTAMPTZ
);

CREATE TABLE producto (
    id              UUID PRIMARY KEY,
    codigo          VARCHAR(60)   NOT NULL UNIQUE,
    nombre          VARCHAR(200)  NOT NULL,
    descripcion     VARCHAR(1000),
    categoria_id    UUID REFERENCES categoria (id),
    unidad          VARCHAR(60)   NOT NULL,
    costo           NUMERIC(14,4) NOT NULL DEFAULT 0,
    precio          NUMERIC(14,2) NOT NULL DEFAULT 0,
    stock_minimo    NUMERIC(14,3) NOT NULL DEFAULT 0,
    rubro           VARCHAR(40),
    activo          BOOLEAN       NOT NULL DEFAULT TRUE,
    creado_por      UUID,
    creado_en       TIMESTAMPTZ,
    modificado_por  UUID,
    modificado_en   TIMESTAMPTZ
);
CREATE INDEX ix_producto_nombre ON producto (lower(nombre));
CREATE INDEX ix_producto_categoria ON producto (categoria_id);

CREATE TABLE producto_codigo_barras (
    codigo       VARCHAR(60) PRIMARY KEY,
    producto_id  UUID NOT NULL REFERENCES producto (id) ON DELETE CASCADE
);

CREATE TABLE presentacion (
    id           UUID PRIMARY KEY,
    producto_id  UUID          NOT NULL REFERENCES producto (id) ON DELETE CASCADE,
    nombre       VARCHAR(60)   NOT NULL,
    factor       NUMERIC(14,3) NOT NULL CHECK (factor > 0),
    UNIQUE (producto_id, nombre)
);
