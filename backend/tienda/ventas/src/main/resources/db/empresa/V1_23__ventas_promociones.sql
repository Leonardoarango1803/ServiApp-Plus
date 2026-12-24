-- Precios y promociones: promoción por línea, cupón por venta y descuentos declarados del día

ALTER TABLE venta_linea
    ADD COLUMN promocion_id      UUID,
    ADD COLUMN promocion_nombre  VARCHAR(120),
    ADD COLUMN origen_descuento  VARCHAR(20)
        CHECK (origen_descuento IN ('PROMOCION', 'PERSONAL', 'MANUAL', 'NINGUNO'));

ALTER TABLE venta
    ADD COLUMN cupon_id         UUID,
    ADD COLUMN cupon_codigo     VARCHAR(40),
    ADD COLUMN descuento_cupon  NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (descuento_cupon >= 0);

ALTER TABLE reporte_diario
    ADD COLUMN descuentos NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (descuentos >= 0);
