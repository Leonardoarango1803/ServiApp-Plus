# Spec Delta

## ADDED Requirements

### Requirement: Abono desde una cuenta de dinero
Con el módulo FINANZAS activo, un abono a un proveedor SHALL poder tener origen CUENTA, con una cuenta BANCO, BILLETERA u OTRA activa y una referencia opcional. El abono sale de la cuenta como egreso COMPRA_MERCADERIA con el proveedor y la referencia al abono, sin superar su saldo (SALDO_CUENTA_INSUFICIENTE). Al anular el abono se registra su reversión. Sin el módulo, el origen CUENTA se rechaza con FINANZAS_NO_DISPONIBLE.

#### Scenario: Abono por transferencia desde el banco
- **WHEN** se abonan 1000.00 a "Confecciones Rosita" desde "BCP Tienda" con la referencia "OP-889305"
- **THEN** la deuda baja en 1000.00 y "BCP Tienda" registra un egreso COMPRA_MERCADERIA de 1000.00 con el proveedor y la referencia al abono

#### Scenario: Anulación del abono desde la cuenta
- **WHEN** se anula ese abono
- **THEN** la deuda vuelve a subir en 1000.00 y "BCP Tienda" registra un ingreso de reversión de 1000.00

#### Scenario: Cuenta inactiva
- **WHEN** se intenta abonar desde una cuenta desactivada
- **THEN** el sistema rechaza el abono con un error de validación de la cuenta
