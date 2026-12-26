## ADDED Requirements

### Requirement: Préstamos solo de las sedes del usuario
Un usuario sin acceso a todas las sedes SHALL ver, pagar y cambiar solo los préstamos de sus sedes, y la lista, los vencimientos y el resumen de intereses SHALL contar solo esos. Leer uno de otra sede MUST responder 404; pagarlo, anularlo, condonarlo, reprogramarlo, cambiar su interés o sus compras MUST responder 403 `SEDE_NO_PERMITIDA` sin guardar nada. Un desembolso, pago o cobro MUST NOT usar la cuenta de dinero de una sede sin acceso para el usuario. Repetir una `Idempotency-Key` usada en otra sede MUST NOT mostrar ese préstamo o pago.

#### Scenario: Totales de la lista
- **WHEN** CENTRO debe 1000.00 y NORTE 200.00, y un usuario de NORTE lista los préstamos
- **THEN** ve solo el de NORTE, con un total pendiente de 200.00

#### Scenario: Pago de un préstamo de otra sede
- **WHEN** un usuario de NORTE paga una cuota de un préstamo de CENTRO
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y la cuota y el dinero no cambian

#### Scenario: Compra de otra sede vinculada
- **WHEN** un préstamo de NORTE financia una compra de CENTRO y lo consulta un usuario de NORTE
- **THEN** ve el monto asignado, sin la fecha, el total ni el proveedor de la compra
