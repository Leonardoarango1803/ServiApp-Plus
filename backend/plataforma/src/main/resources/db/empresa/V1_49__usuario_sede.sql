-- Gestión multi-sede: teléfono de la sede y sedes de cada usuario.
ALTER TABLE sede ADD COLUMN telefono VARCHAR(30);

-- usuario_id referencia a auth.usuario de la base de control.
CREATE TABLE usuario_sede (
    usuario_id   UUID    NOT NULL,
    sede_id      UUID    NOT NULL REFERENCES sede (id),
    por_defecto  BOOLEAN NOT NULL DEFAULT FALSE,
    PRIMARY KEY (usuario_id, sede_id)
);
CREATE UNIQUE INDEX ux_usuario_sede_defecto ON usuario_sede (usuario_id) WHERE por_defecto;
CREATE INDEX ix_usuario_sede_sede ON usuario_sede (sede_id);

-- Nadie pierde acceso: cada usuario que ya pertenece a la empresa queda en todas las sedes activas, con la
-- principal por defecto.
INSERT INTO usuario_sede (usuario_id, sede_id, por_defecto)
SELECT u.usuario_id, s.id, s.principal
FROM (SELECT DISTINCT usuario_id FROM usuario_rol) u
CROSS JOIN sede s
WHERE s.activo;
