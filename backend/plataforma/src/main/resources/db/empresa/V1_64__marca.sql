-- Cambio marca-de-empresa: nombre comercial y logo con que la empresa ve la aplicación. Una sola fila, que existe
-- desde la migración: los cambios la bloquean, así que dos a la vez no se pisan. El archivo del logo está en la
-- carpeta de archivos de la empresa y viaja con esta fila en los respaldos.
CREATE TABLE marca_empresa (
    id                SMALLINT PRIMARY KEY CHECK (id = 1),
    nombre_comercial  VARCHAR(60),
    logo_ruta         VARCHAR(200),
    logo_tipo         VARCHAR(40),
    logo_sha256       CHAR(64),
    modificado_en     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK ((logo_ruta IS NULL) = (logo_tipo IS NULL) AND (logo_ruta IS NULL) = (logo_sha256 IS NULL))
);
INSERT INTO marca_empresa (id) VALUES (1);
