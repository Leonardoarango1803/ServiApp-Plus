## ADDED Requirements

### Requirement: Deuda y abonos solo de las sedes del usuario
Un usuario sin acceso a todas las sedes SHALL ver y anular solo los abonos de sus sedes, y el estado de cuenta de un proveedor SHALL contar solo los documentos y abonos de esas sedes, también en el saldo inicial. Leer un abono de otra sede MUST responder 404; anularlo MUST responder 403 `SEDE_NO_PERMITIDA` sin devolver dinero. Repetir una `Idempotency-Key` usada en otra sede MUST NOT mostrar ese abono. Un abono MUST NOT salir de la cuenta de dinero de una sede sin acceso para el usuario.

#### Scenario: Estado de cuenta con deuda en dos sedes
- **WHEN** se debe S/ 300 al proveedor en CENTRO y S/ 100 en NORTE, y un usuario de NORTE pide su estado de cuenta
- **THEN** ve una deuda de S/ 100 y ningún movimiento de CENTRO

#### Scenario: Anular un abono de otra sede
- **WHEN** un usuario de NORTE anula un abono de CENTRO
- **THEN** recibe 403, el abono sigue vigente y la deuda no cambia
