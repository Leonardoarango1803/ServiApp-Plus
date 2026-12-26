## ADDED Requirements

### Requirement: Cargos usados a la vez
Un cargo del personal SHALL quedar anulado o descontado, nunca las dos cosas, aunque se anule mientras se confirma el periodo que lo descuenta. El saldo de un cargo no anulado MUST ser siempre su monto menos los descuentos vigentes.

#### Scenario: La planilla se confirma primero
- **WHEN** se anula un consumo de 40.00 mientras termina de confirmarse el periodo que lo descuenta
- **THEN** la anulación se rechaza con la regla CONSUMO_DESCONTADO y el descuento sigue vigente

#### Scenario: El consumo se anula primero
- **WHEN** se confirma un periodo que descuenta un consumo de 40.00, el único cargo pendiente del empleado, mientras termina de anularse ese consumo
- **THEN** la confirmación se rechaza con la regla PERIODO_DESACTUALIZADO y el consumo queda anulado sin descuentos

#### Scenario: Un cargo repartido en dos periodos
- **WHEN** un adelanto de 100.00 tiene 60.00 descontados en un periodo, y ese periodo se anula mientras se confirma otro que descuenta los 40.00 restantes
- **THEN** quedan 60.00 por descontar del adelanto
