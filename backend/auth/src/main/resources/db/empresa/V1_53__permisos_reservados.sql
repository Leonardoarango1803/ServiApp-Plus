-- Los permisos de la plataforma no pertenecen a ningún rol de empresa (corrección de seguridad):
-- se eliminan los que se hayan guardado antes de que la validación los rechazara.
DELETE FROM rol_permiso WHERE permiso LIKE 'PLATAFORMA%';
