## ADDED Requirements

### Requirement: Gastos fijos solo de las sedes del usuario
Un usuario sin acceso a todas las sedes SHALL ver y operar solo los gastos de sus sedes y los que no tienen sede. Leer uno de otra sede MUST responder 404; editarlo, activarlo, registrar su recibo, omitir o reabrir un período, pagarlo o anular su pago MUST responder 403 `SEDE_NO_PERMITIDA` sin guardar nada. Un pago MUST NOT salir de la cuenta de dinero de una sede sin acceso para el usuario. Repetir una `Idempotency-Key` usada en otra sede MUST NOT mostrar ese pago. Crear, editar, activar o desactivar un gasto sin sede, y quitarle o ponerle la sede a un gasto, MUST exigir acceso a todas las sedes.

#### Scenario: Pago del gasto de otra sede
- **WHEN** un usuario de NORTE paga con la caja de NORTE la luz de CENTRO
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y no sale dinero de la caja

#### Scenario: Pago de un gasto de toda la empresa
- **WHEN** un usuario de NORTE paga con la caja de NORTE el internet, que no tiene sede
- **THEN** el sistema registra el pago

#### Scenario: Editar un gasto de toda la empresa
- **WHEN** un usuario de NORTE cambia el monto de un gasto sin sede
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y el gasto no cambia
