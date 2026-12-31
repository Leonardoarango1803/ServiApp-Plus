-- Un reembolso se anota como PENDIENTE antes de pedirlo a la pasarela y se cierra con su respuesta.
ALTER TABLE reembolso_en_linea DROP CONSTRAINT reembolso_en_linea_resultado_check;
ALTER TABLE reembolso_en_linea ADD CONSTRAINT reembolso_en_linea_resultado_check
    CHECK (resultado IN ('PENDIENTE', 'EXITOSO', 'RECHAZADO'));
-- Cuándo se cerró y, si fue a mano, quién lo cerró.
ALTER TABLE reembolso_en_linea ADD COLUMN resuelto_en TIMESTAMPTZ;
ALTER TABLE reembolso_en_linea ADD COLUMN resuelto_por UUID;
-- Un cobro tiene a lo sumo un reembolso pendiente.
CREATE UNIQUE INDEX ux_reembolso_en_linea_pendiente ON reembolso_en_linea (cobro_id) WHERE resultado = 'PENDIENTE';
