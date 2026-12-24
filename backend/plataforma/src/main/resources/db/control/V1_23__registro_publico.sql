-- Cambio corregir-hallazgos-medios-seguridad: tope diario del registro público de empresas.
-- Origen de cada empresa: el registro público (cuenta para el tope) o la plataforma (operadores).
ALTER TABLE plataforma.empresa
    ADD COLUMN origen VARCHAR(20) NOT NULL DEFAULT 'PLATAFORMA'
        CHECK (origen IN ('REGISTRO', 'PLATAFORMA'));

CREATE INDEX empresa_registro_publico_idx ON plataforma.empresa (creado_en) WHERE origen = 'REGISTRO';

INSERT INTO plataforma.parametro_global (codigo, tipo_dato, valor, protegido, descripcion) VALUES
    ('REGISTROS_PUBLICOS_POR_DIA', 'ENTERO', '50', TRUE,
     'Máximo de empresas que se pueden registrar por el registro público en 24 horas');
