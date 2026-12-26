# tienda/compras (delta)

## ADDED Requirements

### Requirement: Permiso para pagar una compra desde una cuenta
Registrar una compra con algún pago de origen CUENTA SHALL exigir FINANZAS:OPERAR, además de los permisos de compras. Sin él MUST responder 403 `PERMISO_REQUERIDO`, sin guardar la compra ni mover dinero de ningún origen. Anularla SHALL seguir devolviendo el dinero a la cuenta sin exigir ese permiso.

#### Scenario: Sin permiso de finanzas
- **WHEN** un usuario con COMPRAS:GESTIONAR y sin FINANZAS:OPERAR registra una compra de 100.00 pagada desde "BCP Tienda"
- **THEN** recibe 403 `PERMISO_REQUERIDO`, la compra no existe y el saldo de la cuenta no cambia

#### Scenario: Un solo pago desde la cuenta
- **WHEN** ese usuario registra una compra con 40.00 por un medio externo y 60.00 desde la cuenta
- **THEN** recibe 403 `PERMISO_REQUERIDO` y no se guarda ninguno de los dos pagos

#### Scenario: Con permiso
- **WHEN** un usuario con COMPRAS:GESTIONAR y FINANZAS:OPERAR registra la misma compra
- **THEN** la compra se guarda y la cuenta baja 60.00

#### Scenario: Otros orígenes
- **WHEN** el usuario sin FINANZAS:OPERAR registra la compra pagada por un medio externo
- **THEN** la compra se guarda como hoy

#### Scenario: Anular sin permiso de finanzas
- **WHEN** ese usuario anula una compra que otra persona pagó con 60.00 desde la cuenta
- **THEN** la compra queda ANULADA y los 60.00 vuelven a la cuenta
