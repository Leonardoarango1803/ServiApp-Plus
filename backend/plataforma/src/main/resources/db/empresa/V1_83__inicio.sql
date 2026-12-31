-- Inicio de cada rol y de cada persona (cambio inicio-por-rol-y-persona). Se guarda entero: los accesos en orden y
-- las tarjetas en orden con su ancho. Sin fila, la persona ve el de su rol principal y, si tampoco hay, el original.
CREATE TABLE inicio_rol (
    rol_id          UUID PRIMARY KEY REFERENCES rol (id) ON DELETE CASCADE,
    contenido       JSONB       NOT NULL,
    modificado_por  UUID,
    modificado_en   TIMESTAMPTZ NOT NULL
);

CREATE TABLE inicio_usuario (
    usuario_id      UUID PRIMARY KEY,
    contenido       JSONB       NOT NULL,
    modificado_en   TIMESTAMPTZ NOT NULL
);
