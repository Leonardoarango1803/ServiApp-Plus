# Spec Delta

## ADDED Requirements

### Requirement: Salidas registradas por compras
Las compras SHALL registrar salidas del fondo con naturaleza COMPRA_MERCADERIA por los pagos de compras al contado y los abonos a proveedores. Cada salida lleva el proveedor del catálogo, cuyo nombre también queda en el campo de proveedor, y la referencia a la compra o al abono. Sigue el control de saldo (SALDO_INSUFICIENTE). Al anular, se registra una entrada de reversión al apartado de origen, o al saldo general si el apartado está cerrado, y el resumen por naturaleza MUST restarla.

#### Scenario: Abono desde un apartado
- **WHEN** se abonan 500.00 a "Textil Norte" desde el apartado "Mercadería" con saldo 900.00
- **THEN** el apartado registra una salida COMPRA_MERCADERIA de 500.00 con el proveedor y la referencia al abono, y su saldo queda en 400.00

#### Scenario: Anulación del abono
- **WHEN** se anula ese abono de 500.00
- **THEN** el apartado recibe una entrada de 500.00 y el resumen por naturaleza ya no la cuenta como COMPRA_MERCADERIA

#### Scenario: Saldo insuficiente
- **WHEN** se intenta pagar una compra con 900.00 de un fondo con 700.00 de saldo general
- **THEN** el sistema rechaza el pago con la regla SALDO_INSUFICIENTE
