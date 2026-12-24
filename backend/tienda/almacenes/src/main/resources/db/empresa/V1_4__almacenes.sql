CREATE TABLE almacen (
    id              UUID PRIMARY KEY,
    codigo          VARCHAR(30)  NOT NULL UNIQUE,
    nombre          VARCHAR(120) NOT NULL,
    tipo            VARCHAR(20)  NOT NULL,
    sede_id         UUID         NOT NULL,
    direccion       VARCHAR(300),
    activo          BOOLEAN      NOT NULL DEFAULT TRUE,
    creado_por      UUID,
    creado_en       TIMESTAMPTZ,
    modificado_por  UUID,
    modificado_en   TIMESTAMPTZ
);
-- Una sola tienda activa por sede
CREATE UNIQUE INDEX ux_almacen_tienda_sede ON almacen (sede_id) WHERE tipo = 'TIENDA' AND activo;

-- Niveles de la jerarquía de ubicaciones definidos por la empresa (1 = más alto)
CREATE TABLE nivel_ubicacion (
    nivel   INTEGER PRIMARY KEY CHECK (nivel > 0),
    nombre  VARCHAR(60) NOT NULL
);
INSERT INTO nivel_ubicacion (nivel, nombre) VALUES (1, 'Zona'), (2, 'Estante'), (3, 'Nivel'), (4, 'Posición');

CREATE TABLE ubicacion (
    id               UUID PRIMARY KEY,
    almacen_id       UUID          NOT NULL REFERENCES almacen (id),
    padre_id         UUID REFERENCES ubicacion (id),
    nivel            INTEGER       NOT NULL,
    codigo           VARCHAR(30)   NOT NULL,
    nombre           VARCHAR(120)  NOT NULL,
    codigo_completo  VARCHAR(300)  NOT NULL,
    pos_x            NUMERIC(10,3),
    pos_y            NUMERIC(10,3),
    pos_z            NUMERIC(10,3),
    ancho            NUMERIC(10,3),
    alto             NUMERIC(10,3),
    profundidad      NUMERIC(10,3),
    activo           BOOLEAN       NOT NULL DEFAULT TRUE,
    creado_por       UUID,
    creado_en        TIMESTAMPTZ,
    modificado_por   UUID,
    modificado_en    TIMESTAMPTZ,
    UNIQUE (almacen_id, codigo_completo)
);
