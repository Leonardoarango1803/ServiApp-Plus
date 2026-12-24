-- Caja y fondo: cuenta de dinero a la que fue un depósito (módulo FINANZAS)

ALTER TABLE caja_movimiento ADD COLUMN cuenta_id UUID;
ALTER TABLE fondo_movimiento ADD COLUMN cuenta_id UUID;
