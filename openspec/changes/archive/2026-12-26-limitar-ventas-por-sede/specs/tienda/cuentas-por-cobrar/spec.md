## ADDED Requirements

### Requirement: Deuda y cobros solo de las sedes del usuario
El saldo y el estado de cuenta de un cliente SHALL contar solo los documentos de las sedes del usuario, también en el saldo inicial, y los cobros por la parte que pagó esos documentos. Un usuario sin acceso a todas las sedes MUST cobrar solo documentos de sus sedes. El límite de crédito MUST seguir comprobándose contra la deuda total del cliente.

#### Scenario: Cliente con deuda en dos tiendas
- **WHEN** un cliente debe S/ 300 en CENTRO y S/ 100 en NORTE, y un usuario de NORTE pide su estado de cuenta
- **THEN** ve una deuda de S/ 100 y ningún movimiento de CENTRO

#### Scenario: Cobro mayor que la deuda de la tienda
- **WHEN** ese usuario registra un cobro de S/ 200 al cliente
- **THEN** el sistema lo rechaza indicando una deuda de S/ 100, y la de CENTRO no cambia

#### Scenario: Límite con deuda en otra tienda
- **WHEN** el cliente tiene un límite de S/ 500 y el usuario de NORTE le vende S/ 150 a cuenta
- **THEN** el sistema rechaza la venta e indica S/ 100 disponibles

### Requirement: Cobros de otra sede
Leer un cobro de otra sede MUST responder 404. Anularlo MUST exigir acceso a la sede del cobro y a las de los documentos que pagó; sin él MUST responder 403 `SEDE_NO_PERMITIDA` sin devolver dinero. Repetir una `Idempotency-Key` usada en un cobro de otra sede MUST responder 403 y MUST NOT mostrarlo.

#### Scenario: Anular un cobro de otra tienda
- **WHEN** un usuario de NORTE anula un cobro de CENTRO
- **THEN** recibe 403, el cobro sigue vigente y la deuda del cliente no cambia
