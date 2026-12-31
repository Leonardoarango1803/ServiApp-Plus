-- Anular, revertir o recibir un movimiento busca su kárdex.
CREATE INDEX ix_kardex_movimiento ON kardex (movimiento_id);
