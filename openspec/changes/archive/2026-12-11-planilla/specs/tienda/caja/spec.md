# tienda/caja (delta)

## ADDED Requirements

### Requirement: Operaciones de otros módulos con naturaleza
Una operación que otro módulo registra en caja SHALL poder indicar una naturaleza y un empleado, como el pago de planilla con PAGO_PERSONAL. El movimiento MUST guardarlos y el resumen MUST contarlo en esa naturaleza y, si corresponde, en el gasto del negocio. En modo DETALLADO o AMBOS, un egreso con naturaleza MUST NOT superar el efectivo esperado de la sesión (regla EFECTIVO_INSUFICIENTE).

#### Scenario: Pago de planilla en la caja
- **WHEN** la planilla paga 230.00 a Ángel desde una sesión con 500.00 de efectivo esperado
- **THEN** la sesión registra un egreso de 230.00 con naturaleza PAGO_PERSONAL y referencia al pago, y el resumen lo suma al gasto del negocio

#### Scenario: Pago de planilla mayor que el efectivo
- **WHEN** en modo DETALLADO la planilla intenta pagar 600.00 desde una sesión con 500.00 de efectivo esperado
- **THEN** el sistema rechaza el pago con la regla EFECTIVO_INSUFICIENTE

### Requirement: Reversiones en el resumen de la sesión
Un ingreso que revierte un egreso de otro módulo, como la anulación de un pago de planilla, SHALL llevar la naturaleza del egreso y marcarse como reversión. El resumen de la sesión MUST restarlo de esa naturaleza y del gasto del negocio, sin contarlo como ingreso que no es venta. El efectivo esperado MUST subir en su monto.

#### Scenario: Reversión de un pago de planilla
- **WHEN** se anula el pago de 230.00 a Ángel y la sesión abierta registra el ingreso de reversión
- **THEN** el resumen de la sesión ya no cuenta esos 230.00 en PAGO_PERSONAL ni en el gasto del negocio, y el efectivo esperado sube en 230.00
