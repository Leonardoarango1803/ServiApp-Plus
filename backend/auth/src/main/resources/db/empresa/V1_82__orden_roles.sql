-- Orden en que se dieron los roles a cada persona: el primero es su rol principal (cambio inicio-por-rol-y-persona).
-- El orden real de quienes ya tienen varios roles no se guardó: va primero el rol de sistema (Administrador) y después
-- los demás, del rol más antiguo de la empresa al más nuevo, y por nombre si empatan.
ALTER TABLE usuario_rol ADD COLUMN orden INT;

UPDATE usuario_rol ur
SET orden = n.orden
FROM (SELECT x.usuario_id, x.rol_id,
             row_number() OVER (PARTITION BY x.usuario_id
                                ORDER BY r.sistema DESC, r.creado_en ASC NULLS LAST, r.nombre, r.id) AS orden
      FROM usuario_rol x
      JOIN rol r ON r.id = x.rol_id) n
WHERE n.usuario_id = ur.usuario_id AND n.rol_id = ur.rol_id;

ALTER TABLE usuario_rol ALTER COLUMN orden SET NOT NULL;
ALTER TABLE usuario_rol ADD CONSTRAINT ck_usuario_rol_orden CHECK (orden >= 1);
ALTER TABLE usuario_rol ADD CONSTRAINT ux_usuario_rol_orden UNIQUE (usuario_id, orden);
