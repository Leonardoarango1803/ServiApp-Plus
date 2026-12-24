-- Ventas sin registro clasificadas en los cierres de caja y aportes de cierre al reporte diario

CREATE TABLE venta_sin_registro (
    id              UUID PRIMARY KEY,
    sede_id         UUID          NOT NULL,
    fecha           DATE          NOT NULL,
    medio_pago      VARCHAR(60)   NOT NULL,
    monto           NUMERIC(14,2) NOT NULL CHECK (monto > 0),
    sesion_id       UUID          NOT NULL,
    creado_por      UUID,
    creado_en       TIMESTAMPTZ,
    modificado_por  UUID,
    modificado_en   TIMESTAMPTZ
);
CREATE INDEX ix_venta_sin_registro_fecha ON venta_sin_registro (sede_id, fecha);

ALTER TABLE reporte_diario_historial
    ADD COLUMN sesion_id UUID,
    ADD COLUMN origen    VARCHAR(20) NOT NULL DEFAULT 'MANUAL';
