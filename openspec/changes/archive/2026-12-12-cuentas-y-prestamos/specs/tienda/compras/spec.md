# Spec Delta

## ADDED Requirements

### Requirement: Pago de compras desde una cuenta de dinero
Con el módulo FINANZAS activo, un pago de compra SHALL poder tener origen CUENTA, con una cuenta BANCO, BILLETERA u OTRA activa y una referencia opcional. El pago sale de la cuenta como egreso COMPRA_MERCADERIA con el proveedor y la referencia a la compra, sin superar su saldo (SALDO_CUENTA_INSUFICIENTE). Al anular la compra se registra su reversión. Sin el módulo, el origen CUENTA se rechaza con FINANZAS_NO_DISPONIBLE.

#### Scenario: Compra pagada por transferencia del banco
- **WHEN** se registra una compra de 1340.00 a "Confecciones Rosita" pagada con 1340.00 desde "BCP Tienda" con la referencia "OP-889201"
- **THEN** "BCP Tienda" registra un egreso COMPRA_MERCADERIA de 1340.00 con el proveedor y la referencia a la compra

#### Scenario: Cuenta sin saldo
- **WHEN** se intenta pagar una compra con 900.00 desde una cuenta con saldo 350.00
- **THEN** el sistema rechaza la compra con SALDO_CUENTA_INSUFICIENTE indicando el saldo disponible

#### Scenario: Anulación de la compra pagada desde la cuenta
- **WHEN** se anula esa compra de 1340.00
- **THEN** "BCP Tienda" registra un ingreso de reversión de 1340.00 con la referencia a la compra

#### Scenario: Sin el módulo de finanzas
- **WHEN** la empresa no tiene FINANZAS activo y se paga una compra con origen CUENTA
- **THEN** el sistema rechaza la compra con FINANZAS_NO_DISPONIBLE
