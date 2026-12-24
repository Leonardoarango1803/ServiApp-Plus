-- Auditoría y observabilidad.

-- Rango permitido de un parámetro global numérico (opcional): fuera de él, el cambio se rechaza.
ALTER TABLE plataforma.parametro_global ADD COLUMN minimo NUMERIC;
ALTER TABLE plataforma.parametro_global ADD COLUMN maximo NUMERIC;

-- Meses que se conserva la auditoría de cada empresa. Lo fija la plataforma, no la empresa.
INSERT INTO plataforma.parametro_global (codigo, tipo_dato, valor, protegido, descripcion, minimo, maximo) VALUES
    ('AUDITORIA_RETENCION_MESES', 'ENTERO', '12', TRUE,
     'Meses que se conservan los registros de auditoría de cada empresa', 3, 60)
ON CONFLICT (codigo) DO UPDATE SET protegido = TRUE, minimo = 3, maximo = 60;

-- Consulta de la auditoría. El rol Administrador lo recibe al sincronizar los módulos de cada empresa.
INSERT INTO plataforma.modulo_permiso (modulo, permiso) VALUES
    ('CONFIGURACION', 'CONFIGURACION:AUDITORIA');
