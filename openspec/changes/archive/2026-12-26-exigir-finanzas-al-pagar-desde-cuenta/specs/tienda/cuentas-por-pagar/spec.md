# tienda/cuentas-por-pagar (delta)

## ADDED Requirements

### Requirement: Permiso para abonar desde una cuenta
Registrar un abono con origen CUENTA SHALL exigir FINANZAS:OPERAR, además de COMPRAS:PAGAR. Sin él MUST responder 403 `PERMISO_REQUERIDO`, sin guardar el abono ni cambiar la deuda o la cuenta. Anularlo SHALL seguir devolviendo el dinero a la cuenta sin exigir ese permiso.

#### Scenario: Sin permiso de finanzas
- **WHEN** un usuario con COMPRAS:PAGAR y sin FINANZAS:OPERAR abona 50.00 a "Confecciones Rosita" desde "BCP Tienda"
- **THEN** recibe 403 `PERMISO_REQUERIDO`, y la deuda y el saldo de la cuenta no cambian

#### Scenario: Con permiso
- **WHEN** un usuario con COMPRAS:PAGAR y FINANZAS:OPERAR registra ese abono
- **THEN** la deuda y el saldo de la cuenta bajan 50.00

#### Scenario: Anular sin permiso de finanzas
- **WHEN** el usuario sin FINANZAS:OPERAR anula ese abono
- **THEN** el abono queda ANULADO, y la deuda y el saldo de la cuenta vuelven a como estaban
