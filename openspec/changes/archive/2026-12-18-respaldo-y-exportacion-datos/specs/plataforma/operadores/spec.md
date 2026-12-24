# Spec Delta

## MODIFIED Requirements

### Requirement: Alcance del rol SOPORTE
El rol `SOPORTE` SHALL poder listar y ver empresas con su historial, registrar notas, gestionar la implementación, abrir accesos de soporte, reintentar aprovisionamientos, ver inconsistencias de módulos, recalcular saldos, ver respaldos, restauraciones y respaldos fallidos, y pedir respaldos manuales. Restaurar respaldos, eliminarlos, dar de baja empresas y revertir bajas MUST quedar reservados al rol `ADMIN`.

#### Scenario: Soporte no registra pagos
- **WHEN** un operador SOPORTE intenta registrar un pago
- **THEN** el sistema responde 403

#### Scenario: Ventas registra un pago
- **WHEN** un operador VENTAS registra el pago de una empresa
- **THEN** el pago queda registrado con ese operador como autor

#### Scenario: Soporte pide un respaldo manual
- **WHEN** un operador SOPORTE pide un respaldo manual de una empresa con motivo
- **THEN** el sistema responde 202 con el respaldo EN_CURSO

#### Scenario: Soporte no restaura ni da de baja
- **WHEN** un operador SOPORTE intenta restaurar un respaldo o dar de baja una empresa
- **THEN** el sistema responde 403
