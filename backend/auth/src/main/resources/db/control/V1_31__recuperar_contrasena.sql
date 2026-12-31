-- Recuperación de la contraseña: usa los enlaces del primer acceso y distingue de dónde sale cada uno.
ALTER TABLE auth.enlace_contrasena ADD COLUMN origen VARCHAR(12) NOT NULL DEFAULT 'ACCESO'
    CHECK (origen IN ('ACCESO', 'RECUPERACION', 'OPERADOR'));
-- Solo en los que pide un operador: quién y por qué.
ALTER TABLE auth.enlace_contrasena ADD COLUMN pedido_por UUID REFERENCES auth.usuario (id);
ALTER TABLE auth.enlace_contrasena ADD COLUMN motivo VARCHAR(300);

-- Para contar los enlaces de una cuenta en la última hora.
CREATE INDEX ix_enlace_contrasena_recuperacion ON auth.enlace_contrasena (usuario_id, creado_en)
    WHERE origen <> 'ACCESO';
