-- Compras de una recepción. Las compras sin recepción quedan fuera.
CREATE INDEX ix_compra_recepcion ON compra (recepcion_id) WHERE recepcion_id IS NOT NULL;
