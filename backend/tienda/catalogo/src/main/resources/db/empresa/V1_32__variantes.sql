-- Variantes de producto: atributos (talla, color), modelos y variantes como productos.

CREATE TABLE atributo (
    id              UUID PRIMARY KEY,
    codigo          VARCHAR(30)  NOT NULL UNIQUE,
    nombre          VARCHAR(60)  NOT NULL,
    orden           INTEGER      NOT NULL DEFAULT 0,
    creado_por      UUID,
    creado_en       TIMESTAMPTZ,
    modificado_por  UUID,
    modificado_en   TIMESTAMPTZ
);

CREATE TABLE atributo_valor (
    id           UUID PRIMARY KEY,
    atributo_id  UUID         NOT NULL REFERENCES atributo (id),
    codigo       VARCHAR(20)  NOT NULL,
    nombre       VARCHAR(60)  NOT NULL,
    orden        INTEGER      NOT NULL DEFAULT 0,
    activo       BOOLEAN      NOT NULL DEFAULT TRUE,
    UNIQUE (atributo_id, codigo)
);

CREATE TABLE modelo (
    id              UUID PRIMARY KEY,
    codigo          VARCHAR(40)   NOT NULL UNIQUE,
    nombre          VARCHAR(160)  NOT NULL,
    descripcion     VARCHAR(1000),
    categoria_id    UUID REFERENCES categoria (id),
    unidad          VARCHAR(60)   NOT NULL,
    costo           NUMERIC(14,4) NOT NULL DEFAULT 0,
    precio          NUMERIC(14,2) NOT NULL DEFAULT 0,
    activo          BOOLEAN       NOT NULL DEFAULT TRUE,
    creado_por      UUID,
    creado_en       TIMESTAMPTZ,
    modificado_por  UUID,
    modificado_en   TIMESTAMPTZ
);

CREATE TABLE modelo_atributo (
    modelo_id    UUID     NOT NULL REFERENCES modelo (id) ON DELETE CASCADE,
    atributo_id  UUID     NOT NULL REFERENCES atributo (id),
    orden        SMALLINT NOT NULL,
    PRIMARY KEY (modelo_id, atributo_id)
);

ALTER TABLE producto
    ADD COLUMN modelo_id     UUID REFERENCES modelo (id),
    ADD COLUMN precio_propio BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN combinacion   VARCHAR(200),
    ADD COLUMN busqueda      TEXT GENERATED ALWAYS AS (
        lower(translate(codigo || ' ' || nombre, 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun'))) STORED;

CREATE INDEX ix_producto_modelo ON producto (modelo_id);
CREATE UNIQUE INDEX ux_producto_modelo_combinacion ON producto (modelo_id, combinacion) WHERE modelo_id IS NOT NULL;

CREATE TABLE producto_atributo (
    producto_id  UUID NOT NULL REFERENCES producto (id) ON DELETE CASCADE,
    atributo_id  UUID NOT NULL REFERENCES atributo (id),
    valor_id     UUID NOT NULL REFERENCES atributo_valor (id),
    PRIMARY KEY (producto_id, atributo_id)
);
CREATE INDEX ix_producto_atributo_valor ON producto_atributo (valor_id);

-- El precio heredado del modelo queda en el historial con origen MODELO
ALTER TABLE producto_precio_historial DROP CONSTRAINT producto_precio_historial_origen_check;
ALTER TABLE producto_precio_historial ADD CONSTRAINT producto_precio_historial_origen_check
    CHECK (origen IN ('CATALOGO', 'CAMBIO', 'PROGRAMADO', 'LOTE', 'MODELO'));

-- Atributos iniciales
INSERT INTO atributo (id, codigo, nombre, orden, creado_en) VALUES
    (gen_random_uuid(), 'TALLA', 'Talla', 1, now()),
    (gen_random_uuid(), 'COLOR', 'Color', 2, now());

INSERT INTO atributo_valor (id, atributo_id, codigo, nombre, orden)
SELECT gen_random_uuid(), a.id, v.codigo, v.nombre, v.orden
  FROM atributo a
  JOIN (VALUES ('TALLA', 'XS', 'XS', 1), ('TALLA', 'S', 'S', 2), ('TALLA', 'M', 'M', 3),
               ('TALLA', 'L', 'L', 4), ('TALLA', 'XL', 'XL', 5), ('TALLA', 'XXL', 'XXL', 6),
               ('COLOR', 'NEG', 'Negro', 1), ('COLOR', 'BLA', 'Blanco', 2), ('COLOR', 'GRI', 'Gris', 3),
               ('COLOR', 'AZU', 'Azul', 4), ('COLOR', 'ROJ', 'Rojo', 5), ('COLOR', 'VER', 'Verde', 6),
               ('COLOR', 'AMA', 'Amarillo', 7), ('COLOR', 'ROS', 'Rosado', 8), ('COLOR', 'MAR', 'Marrón', 9),
               ('COLOR', 'BEI', 'Beige', 10))
       AS v (atributo, codigo, nombre, orden) ON v.atributo = a.codigo;
