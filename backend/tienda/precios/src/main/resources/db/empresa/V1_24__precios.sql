-- Precios y promociones: márgenes objetivo, cambios programados y en lote, promociones, cupones y sus usos

CREATE TABLE margen_objetivo (
    id              UUID PRIMARY KEY,
    categoria_id    UUID,
    producto_id     UUID,
    porcentaje      NUMERIC(7,2) NOT NULL CHECK (porcentaje >= 0 AND porcentaje <= 1000),
    creado_por      UUID,
    creado_en       TIMESTAMPTZ,
    modificado_por  UUID,
    modificado_en   TIMESTAMPTZ,
    CHECK ((categoria_id IS NULL) <> (producto_id IS NULL))
);
CREATE UNIQUE INDEX ux_margen_categoria ON margen_objetivo (categoria_id) WHERE categoria_id IS NOT NULL;
CREATE UNIQUE INDEX ux_margen_producto ON margen_objetivo (producto_id) WHERE producto_id IS NOT NULL;

CREATE TABLE precio_lote (
    id          UUID PRIMARY KEY,
    modo        VARCHAR(20)  NOT NULL CHECK (modo IN ('PORCENTAJE', 'SUGERIDO')),
    porcentaje  NUMERIC(7,2),
    desde       DATE,
    criterio    JSONB        NOT NULL,
    productos   INTEGER      NOT NULL,
    motivo      VARCHAR(300),
    creado_por  UUID,
    creado_en   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE precio_programado (
    id           UUID PRIMARY KEY,
    producto_id  UUID          NOT NULL,
    precio       NUMERIC(14,2) NOT NULL CHECK (precio >= 0),
    desde        DATE          NOT NULL,
    estado       VARCHAR(20)   NOT NULL CHECK (estado IN ('PENDIENTE', 'APLICADO', 'CANCELADO')),
    motivo       VARCHAR(300),
    lote_id      UUID REFERENCES precio_lote (id),
    creado_por   UUID,
    creado_en    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    aplicado_en  TIMESTAMPTZ,
    cancelado_por UUID,
    cancelado_en TIMESTAMPTZ
);
CREATE UNIQUE INDEX ux_precio_programado_pendiente ON precio_programado (producto_id, desde) WHERE estado = 'PENDIENTE';
CREATE INDEX ix_precio_programado_desde ON precio_programado (desde) WHERE estado = 'PENDIENTE';

CREATE TABLE promocion (
    id              UUID PRIMARY KEY,
    nombre          VARCHAR(120)  NOT NULL,
    tipo            VARCHAR(20)   NOT NULL CHECK (tipo IN ('DESCUENTO', 'NXM', 'PRECIO_CANTIDAD')),
    porcentaje      NUMERIC(7,3),
    monto           NUMERIC(14,2),
    lleva           INTEGER,
    paga            INTEGER,
    desde           DATE          NOT NULL,
    hasta           DATE          NOT NULL,
    dias_semana     SMALLINT,
    estado          VARCHAR(20)   NOT NULL CHECK (estado IN ('ACTIVA', 'PAUSADA')),
    creado_por      UUID,
    creado_en       TIMESTAMPTZ,
    modificado_por  UUID,
    modificado_en   TIMESTAMPTZ,
    CHECK (hasta >= desde)
);
CREATE INDEX ix_promocion_vigencia ON promocion (desde, hasta);

CREATE TABLE promocion_producto (
    promocion_id  UUID NOT NULL REFERENCES promocion (id) ON DELETE CASCADE,
    producto_id   UUID NOT NULL,
    PRIMARY KEY (promocion_id, producto_id)
);

CREATE TABLE promocion_categoria (
    promocion_id  UUID NOT NULL REFERENCES promocion (id) ON DELETE CASCADE,
    categoria_id  UUID NOT NULL,
    PRIMARY KEY (promocion_id, categoria_id)
);

CREATE TABLE promocion_sede (
    promocion_id  UUID NOT NULL REFERENCES promocion (id) ON DELETE CASCADE,
    sede_id       UUID NOT NULL,
    PRIMARY KEY (promocion_id, sede_id)
);

CREATE TABLE promocion_escala (
    promocion_id    UUID          NOT NULL REFERENCES promocion (id) ON DELETE CASCADE,
    desde_cantidad  NUMERIC(14,3) NOT NULL CHECK (desde_cantidad > 0),
    precio          NUMERIC(14,2) NOT NULL CHECK (precio >= 0),
    PRIMARY KEY (promocion_id, desde_cantidad)
);

CREATE TABLE cupon (
    id                  UUID PRIMARY KEY,
    codigo              VARCHAR(40)   NOT NULL,
    codigo_normalizado  VARCHAR(40)   NOT NULL UNIQUE,
    tipo                VARCHAR(20)   NOT NULL CHECK (tipo IN ('PORCENTAJE', 'MONTO')),
    valor               NUMERIC(14,2) NOT NULL CHECK (valor > 0),
    tope                NUMERIC(14,2) CHECK (tope > 0),
    minimo              NUMERIC(14,2) CHECK (minimo >= 0),
    limite_usos         INTEGER       CHECK (limite_usos > 0),
    acumulable          BOOLEAN       NOT NULL,
    desde               DATE          NOT NULL,
    hasta               DATE          NOT NULL,
    activo              BOOLEAN       NOT NULL DEFAULT TRUE,
    creado_por          UUID,
    creado_en           TIMESTAMPTZ,
    modificado_por      UUID,
    modificado_en       TIMESTAMPTZ,
    CHECK (hasta >= desde)
);

CREATE TABLE uso_promocion (
    id              UUID PRIMARY KEY,
    venta_id        UUID          NOT NULL,
    venta_linea_id  UUID,
    promocion_id    UUID          NOT NULL REFERENCES promocion (id),
    sede_id         UUID          NOT NULL,
    fecha           DATE          NOT NULL,
    unidades        NUMERIC(14,3) NOT NULL,
    descuento       NUMERIC(14,2) NOT NULL,
    anulado         BOOLEAN       NOT NULL DEFAULT FALSE
);
CREATE INDEX ix_uso_promocion_promocion ON uso_promocion (promocion_id);
CREATE INDEX ix_uso_promocion_venta ON uso_promocion (venta_id);
CREATE INDEX ix_uso_promocion_fecha ON uso_promocion (fecha);

CREATE TABLE uso_cupon (
    venta_id   UUID PRIMARY KEY,
    cupon_id   UUID          NOT NULL REFERENCES cupon (id),
    sede_id    UUID          NOT NULL,
    fecha      DATE          NOT NULL,
    descuento  NUMERIC(14,2) NOT NULL,
    anulado    BOOLEAN       NOT NULL DEFAULT FALSE
);
CREATE INDEX ix_uso_cupon_cupon ON uso_cupon (cupon_id) WHERE NOT anulado;
CREATE INDEX ix_uso_cupon_fecha ON uso_cupon (fecha);
