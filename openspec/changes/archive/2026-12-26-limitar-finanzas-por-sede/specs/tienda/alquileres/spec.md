## ADDED Requirements

### Requirement: Alquileres solo de las sedes del usuario
Un usuario sin acceso a todas las sedes SHALL ver y cambiar solo los contratos de sus sedes, con sus cuotas, cargos, garantía, cobros y pagos, y el neto de un local SHALL sumar solo los subarriendos de esas sedes. Leer uno de otra sede MUST responder 404; cambiarlo MUST responder 403 `SEDE_NO_PERMITIDA` sin guardar nada ni mover dinero. Un cobro, pago o garantía MUST NOT usar la cuenta de dinero de una sede sin acceso para el usuario. El contrato del local y los gastos que se reparten MUST ser visibles para el usuario; uno de otra sede MUST responder como inexistente, salvo el gasto que ya se repartía y se envía sin cambios, que MUST conservarse sin recalcular sus cargos. Repetir una `Idempotency-Key` usada en otra sede MUST NOT mostrar ese contrato o cobro.

#### Scenario: Cobro de un contrato de otra sede
- **WHEN** un usuario de NORTE cobra con la caja de NORTE un alquiler de CENTRO
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y la cuota sigue pendiente

#### Scenario: Cargo de un contrato de otra sede
- **WHEN** un usuario de NORTE quita un cargo de una cuota de CENTRO
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y el cargo se conserva

#### Scenario: Repartir el gasto de otra sede
- **WHEN** un usuario de NORTE reparte en su contrato un gasto fijo de CENTRO
- **THEN** el sistema responde 400 y no crea cargos
