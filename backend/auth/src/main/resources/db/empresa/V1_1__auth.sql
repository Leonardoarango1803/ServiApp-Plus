-- Roles y permisos de la empresa
CREATE TABLE rol (
    id              UUID PRIMARY KEY,
    nombre          VARCHAR(80)  NOT NULL UNIQUE,
    descripcion     VARCHAR(300),
    sistema         BOOLEAN      NOT NULL DEFAULT FALSE,
    creado_por      UUID,
    creado_en       TIMESTAMPTZ,
    modificado_por  UUID,
    modificado_en   TIMESTAMPTZ
);

CREATE TABLE rol_permiso (
    rol_id   UUID        NOT NULL REFERENCES rol (id) ON DELETE CASCADE,
    permiso  VARCHAR(80) NOT NULL,
    PRIMARY KEY (rol_id, permiso)
);

-- usuario_id referencia a auth.usuario de la base de control
CREATE TABLE usuario_rol (
    usuario_id  UUID NOT NULL,
    rol_id      UUID NOT NULL REFERENCES rol (id),
    PRIMARY KEY (usuario_id, rol_id)
);
