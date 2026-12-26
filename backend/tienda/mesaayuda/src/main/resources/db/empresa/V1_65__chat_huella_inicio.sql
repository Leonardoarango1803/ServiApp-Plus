-- Chat web: hash de la IP, el nombre, el teléfono y el primer mensaje del visitante que creó la conversación. Repetir
-- la clave de idempotencia del inicio solo devuelve el token a quien coincide con esta huella (cambio
-- atar-chat-web-al-visitante). Las conversaciones de antes quedan sin huella y su clave ya no se repite.
ALTER TABLE conversacion ADD COLUMN huella_inicio VARCHAR(64);
