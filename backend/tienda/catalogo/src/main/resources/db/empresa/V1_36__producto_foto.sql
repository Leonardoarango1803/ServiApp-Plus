-- Fotos de productos: el archivo va en el almacenamiento de archivos; aquí su ruta, tipo detectado y huella.
CREATE TABLE producto_foto (
    id           UUID PRIMARY KEY,
    producto_id  UUID         NOT NULL REFERENCES producto (id),
    orden        INTEGER      NOT NULL,
    tipo         VARCHAR(20)  NOT NULL,
    tamano       INTEGER      NOT NULL,
    ancho        INTEGER      NOT NULL,
    alto         INTEGER      NOT NULL,
    ruta         VARCHAR(200) NOT NULL,
    sha256       VARCHAR(64)  NOT NULL,
    creado_en    TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_producto_foto_producto ON producto_foto (producto_id, orden);
