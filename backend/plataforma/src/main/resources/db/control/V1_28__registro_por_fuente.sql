-- Cambio limite-registro-por-fuente: tope diario del registro público por IP y por correo del administrador.
-- Solo se guardan huellas SHA-256 (hex), y se borran pasadas 24 horas: sirven únicamente para el tope.
ALTER TABLE plataforma.empresa ADD COLUMN huella_ip_registro CHAR(64);
ALTER TABLE plataforma.empresa ADD COLUMN huella_correo_registro CHAR(64);

CREATE INDEX empresa_huella_ip_registro_idx ON plataforma.empresa (huella_ip_registro, creado_en)
    WHERE origen = 'REGISTRO' AND huella_ip_registro IS NOT NULL;
CREATE INDEX empresa_huella_correo_registro_idx ON plataforma.empresa (huella_correo_registro, creado_en)
    WHERE origen = 'REGISTRO' AND huella_correo_registro IS NOT NULL;

INSERT INTO plataforma.parametro_global (codigo, tipo_dato, valor, protegido, descripcion, minimo, maximo) VALUES
    ('REGISTROS_PUBLICOS_POR_FUENTE_DIA', 'ENTERO', '3', TRUE,
     'Máximo de empresas que se pueden registrar por el registro público en 24 horas desde una misma IP '
         || '(o red /64) y para un mismo correo de administrador', 1, 50)
ON CONFLICT (codigo) DO UPDATE SET protegido = TRUE, minimo = 1, maximo = 50;
