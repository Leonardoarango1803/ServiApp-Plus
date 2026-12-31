-- Las devoluciones de una venta traen sus líneas.
CREATE INDEX ix_venta_devolucion_linea_devolucion ON venta_devolucion_linea (devolucion_id);
