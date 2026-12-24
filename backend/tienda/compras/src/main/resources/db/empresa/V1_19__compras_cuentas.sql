-- Compras y cuentas por pagar: pagos y abonos desde una cuenta de dinero (módulo FINANZAS)

ALTER TABLE compra_pago ADD COLUMN cuenta_id UUID;
ALTER TABLE abono_proveedor ADD COLUMN cuenta_id UUID;
