-- Corrección de seguridad (hallazgos bajos 24, 25, 35 y 40).

-- RUC verificado: un RUC registrado desde el formulario público queda sin verificar y no impide otro registro con el
-- mismo RUC. Las empresas que ya existen y las que registra un operador quedan verificadas.
ALTER TABLE plataforma.empresa ADD COLUMN ruc_verificado BOOLEAN NOT NULL DEFAULT TRUE;

DROP INDEX plataforma.ux_empresa_ruc_vigente;
CREATE UNIQUE INDEX ux_empresa_ruc_verificado ON plataforma.empresa (ruc)
    WHERE estado <> 'ELIMINADA' AND ruc_verificado;
CREATE INDEX empresa_ruc_idx ON plataforma.empresa (ruc);

-- Huella SHA-256 del token con que el registro público consulta el estado de su registro.
ALTER TABLE plataforma.empresa ADD COLUMN hash_token_registro VARCHAR(64);

-- Los límites públicos de la tienda web y el captcha protegen a toda la plataforma: ninguna empresa los cambia.
UPDATE plataforma.parametro_global SET protegido = TRUE
WHERE codigo IN ('TIENDA_WEB_CONSULTAS_MINUTO', 'TIENDA_WEB_PEDIDOS_HORA', 'TIENDA_WEB_SEGUIMIENTO_HORA',
                 'TIENDA_WEB_MAX_PEDIDOS_TELEFONO_DIA', 'TIENDA_WEB_MAX_PENDIENTES_TELEFONO', 'CAPTCHA_OBLIGATORIO');

INSERT INTO plataforma.parametro_global (codigo, tipo_dato, valor, protegido, descripcion) VALUES
    ('TIENDA_WEB_CHATS_HORA', 'ENTERO', '5', TRUE, 'Chats que una IP puede iniciar por hora en una tienda web'),
    ('TIENDA_WEB_CHAT_MENSAJES_MINUTO', 'ENTERO', '30', TRUE, 'Mensajes de chat por minuto y por IP'),
    ('TIENDA_WEB_CHAT_CONVERSACION_MINUTO', 'ENTERO', '10', TRUE, 'Mensajes por minuto en una misma conversación'),
    ('TIENDA_WEB_IMAGENES_MINUTO', 'ENTERO', '600', TRUE,
     'Fotos, logos y banners por minuto y por IP en las tiendas web')
ON CONFLICT (codigo) DO UPDATE SET protegido = TRUE;
