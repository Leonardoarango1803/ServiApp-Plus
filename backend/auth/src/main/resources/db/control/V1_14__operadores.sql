-- Roles de los operadores de la plataforma.
ALTER TABLE auth.usuario ADD COLUMN rol_operador VARCHAR(20)
    CHECK (rol_operador IS NULL OR rol_operador IN ('ADMIN', 'SOPORTE', 'VENTAS'));

UPDATE auth.usuario SET rol_operador = 'ADMIN' WHERE operador;
