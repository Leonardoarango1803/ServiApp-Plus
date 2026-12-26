# tienda/planilla (delta)

## ADDED Requirements

### Requirement: Periodos y pagos de otra sede
La sede de un periodo, de sus pagos y de su boleta es la que tenía el empleado al generarlo. Consultar por identificador un periodo o su boleta MUST responder 404 si esa sede no es accesible para el usuario. Recalcular, editar, eliminar, confirmar, anular o pagar un periodo, cambiar sus conceptos o anular su pago MUST responder 403 `SEDE_NO_PERMITIDA` sin guardar nada. Generar el periodo o la liquidación de un empleado SHALL exigir acceso a la sede actual del empleado.

#### Scenario: Boleta de otra sede
- **WHEN** un usuario con acceso solo a "NORTE" pide la boleta de un periodo de "CENTRO"
- **THEN** el sistema responde 404

#### Scenario: Pago con un periodo de otra sede
- **WHEN** ese usuario paga juntos un periodo de "NORTE" y uno de "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA`, ninguno queda pagado y no sale dinero de la caja

#### Scenario: Repetición de un pago de otra sede
- **WHEN** ese usuario repite la `Idempotency-Key` con la que se pagó un periodo de "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y no muestra el pago

#### Scenario: Liquidación en otra sede
- **WHEN** ese usuario genera la liquidación de un empleado cesado de "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA`

### Requirement: Periodos de un empleado que cambió de sede
Si el empleado pasó a una sede sin acceso para el usuario, los periodos de su sede anterior y sus boletas SHALL mostrar el total de sus cargos pendientes y su descuento, sin el detalle de los cargos, en cualquier estado.

#### Scenario: Consumo en la sede nueva
- **WHEN** un empleado con un borrador en "CENTRO" pasa a "NORTE", consume S/ 25 allí, y un usuario con acceso solo a "CENTRO" recalcula el borrador
- **THEN** ve S/ 25 de cargos pendientes y ningún cargo detallado, tampoco al confirmarlo, pagarlo o ver su boleta

### Requirement: Historial de pagos de un empleado que cambió de sede
El historial de pagos de un empleado SHALL incluir solo los pagos de periodos de las sedes del usuario. Si el empleado es de una sede sin acceso, MUST responder 404.

#### Scenario: Empleado que se mudó
- **WHEN** un empleado cobró dos periodos en "CENTRO", pasó a "NORTE" y cobró uno allí, y lo consulta un usuario con acceso solo a "NORTE"
- **THEN** el historial muestra solo el pago de "NORTE"
