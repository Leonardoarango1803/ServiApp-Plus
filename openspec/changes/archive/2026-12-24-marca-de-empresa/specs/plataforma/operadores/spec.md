## MODIFIED Requirements

### Requirement: Alcance del rol VENTAS
El rol `VENTAS` SHALL poder listar y ver empresas, registrarlas, asignarles plan, registrar pagos, extender pruebas, suspender y reactivar, registrar notas, gestionar la implementación, asignar su responsable y configurar la marca de la empresa.

#### Scenario: Ventas suspende una empresa
- **WHEN** un operador VENTAS suspende una empresa ACTIVA con motivo
- **THEN** la empresa queda SUSPENDIDA

#### Scenario: Ventas configura la marca
- **WHEN** un operador VENTAS sube el logo de una empresa con plan pagado
- **THEN** el logo queda guardado
