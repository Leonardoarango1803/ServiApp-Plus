-- Invitación con verificación del correo (corrección de seguridad).

-- El correo de una cuenta queda verificado solo al aceptar una invitación desde el enlace enviado a ese correo.
ALTER TABLE auth.usuario ADD COLUMN correo_verificado BOOLEAN NOT NULL DEFAULT FALSE;

-- Una membresía pendiente espera la aceptación de la invitación; mientras tanto no está activa.
ALTER TABLE auth.membresia ADD COLUMN pendiente BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE auth.membresia ADD CONSTRAINT ck_membresia_pendiente CHECK (NOT (pendiente AND activo));

-- Enlaces de invitación: solo se guarda la huella SHA-256 del token.
CREATE TABLE auth.invitacion (
    id          UUID        PRIMARY KEY,
    usuario_id  UUID        NOT NULL REFERENCES auth.usuario (id),
    empresa_id  UUID        NOT NULL,
    hash_token  VARCHAR(64) NOT NULL,
    expira_en   TIMESTAMPTZ NOT NULL,
    usada_en    TIMESTAMPTZ,
    anulada_en  TIMESTAMPTZ,
    creada_por  UUID,
    creada_en   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_invitacion_hash ON auth.invitacion (hash_token);
CREATE INDEX ix_invitacion_usuario_empresa ON auth.invitacion (usuario_id, empresa_id);
