-- Cerrar las sesiones de una persona busca sus tokens vigentes.
CREATE INDEX ix_token_usuario_vigente ON auth.token_renovacion (usuario_id) WHERE NOT revocado;
