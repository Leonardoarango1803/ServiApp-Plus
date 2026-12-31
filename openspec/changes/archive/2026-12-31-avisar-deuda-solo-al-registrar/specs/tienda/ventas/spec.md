## MODIFIED Requirements

### Requirement: Aviso de deuda del personal
Cuando una compra se carga al sueldo de un empleado, el sistema SHALL avisar si sus cargos pendientes, sumados a esa compra, superan su próximo pago estimado. El aviso aparece al registrar la venta o el consumo del personal. El cálculo previo MUST NOT traerlo, porque permitiría averiguar el sueldo sin registrar nada. MUST NOT impedir la operación ni mostrar el sueldo, el pago estimado o la deuda.

#### Scenario: Deuda mayor al próximo pago
- **WHEN** una empleada con sueldo semanal de 240.00 y 200.00 por descontar lleva una prenda de 60.00 cargada a su sueldo
- **THEN** la venta se registra, su cargo de 60.00 queda pendiente y la respuesta avisa que supera el próximo pago, sin mostrar esos montos

#### Scenario: Cálculo previo sin aviso
- **WHEN** se pide el cálculo previo de esa misma venta con el medio "Descuento por planilla"
- **THEN** la respuesta trae las líneas y los totales, sin el aviso ni otra señal de que la deuda supera el próximo pago

#### Scenario: Deuda dentro del próximo pago
- **WHEN** la misma empleada lleva una prenda de 40.00
- **THEN** la venta se registra sin aviso
