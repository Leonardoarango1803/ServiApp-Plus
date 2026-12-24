## MODIFIED Requirements

### Requirement: Historial de la empresa
La plataforma SHALL registrar cada acción de operador y cada cambio automático sobre una empresa (registro, aprovisionamiento, cambio de plan, cambio de estado, vencimiento, extensión de prueba, pago registrado o anulado, cambio de módulos, nota, paso de implementación, acceso de soporte, cambio de marca) con tipo, detalle, operador (nulo si fue automático) y fecha, y SHALL mostrarlo paginado del más reciente al más antiguo, filtrable por tipo. El historial MUST ser de solo lectura.

#### Scenario: Historial de un vencimiento
- **WHEN** el proceso nocturno pasa una empresa a VENCIDA
- **THEN** el historial de la empresa registra el cambio de estado sin operador y con el fin de período y de gracia

#### Scenario: Filtrar por tipo
- **WHEN** un operador pide el historial de una empresa filtrado por PAGO
- **THEN** recibe solo los pagos registrados y anulados de esa empresa

#### Scenario: Cambio de marca
- **WHEN** un operador cambia el nombre comercial de una empresa de "Don Julio" a "Mercado Don Julio"
- **THEN** el historial registra un evento MARCA con el operador, el nombre anterior y el nuevo
