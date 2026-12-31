-- Primer acceso que entrega el equipo de la plataforma: la persona crea su propia contraseña.
-- acceso_pendiente_hasta: con fecha, todavía no la crea y su acceso vence entonces. Las cuentas de antes ya la tienen.
ALTER TABLE auth.usuario ADD COLUMN acceso_pendiente_hasta TIMESTAMPTZ;
-- La cuenta la creó el equipo y no el registro público.
ALTER TABLE auth.usuario ADD COLUMN creada_por_plataforma BOOLEAN NOT NULL DEFAULT FALSE;

-- Enlaces de un solo uso para crear la contraseña; solo se guarda la huella del token.
CREATE TABLE auth.enlace_contrasena (
    id         UUID        PRIMARY KEY,
    usuario_id UUID        NOT NULL REFERENCES auth.usuario (id),
    hash_token VARCHAR(64) NOT NULL,
    expira_en  TIMESTAMPTZ NOT NULL,
    usado_en   TIMESTAMPTZ,
    anulado_en TIMESTAMPTZ,
    creado_en  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_enlace_contrasena_hash ON auth.enlace_contrasena (hash_token);
CREATE INDEX ix_enlace_contrasena_abierto ON auth.enlace_contrasena (usuario_id)
    WHERE usado_en IS NULL AND anulado_en IS NULL;
