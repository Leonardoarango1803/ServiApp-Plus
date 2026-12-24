# Spec Delta

## MODIFIED Requirements

### Requirement: Ciclo de vida de la empresa
El sistema SHALL manejar los estados PENDIENTE, ACTIVA, SUSPENDIDA, VENCIDA y ERROR_APROVISIONAMIENTO. Solo las empresas ACTIVA SHALL poder operar; una empresa VENCIDA o SUSPENDIDA MUST conservar sus datos y poder consultarlos en modo solo lectura. Suspender y reactivar MUST exigir un motivo, y cada cambio de estado SHALL quedar en el historial de la empresa.

#### Scenario: Vencimiento de prueba
- **WHEN** llega la fecha de vencimiento de la prueba y la empresa no contrató un plan
- **THEN** la empresa pasa a VENCIDA y cualquier operación de escritura devuelve un error que indica que la suscripción venció

#### Scenario: Reactivación
- **WHEN** un operador registra el pago de un plan pagado de una empresa VENCIDA
- **THEN** la empresa vuelve a ACTIVA sin pérdida de datos

#### Scenario: Cambio de estado en el historial
- **WHEN** un operador suspende una empresa con motivo "Pedido del cliente"
- **THEN** el historial de la empresa registra el paso de ACTIVA a SUSPENDIDA con el motivo y el operador

## ADDED Requirements

### Requirement: Vencimiento y reactivación por la suscripción
Toda empresa ACTIVA SHALL pasar a VENCIDA al día siguiente del fin de su prueba, o al día siguiente del fin del período de gracia en un plan pagado. Una empresa VENCIDA SHALL volver a ACTIVA cuando se registra un pago que cubre desde hoy o se extiende su prueba.

#### Scenario: Vencimiento de plan pagado tras la gracia
- **WHEN** el período de una empresa con plan pagado terminó hace más días que `DIAS_GRACIA` sin un pago nuevo
- **THEN** la empresa pasa a VENCIDA y el historial registra el vencimiento

#### Scenario: Empresas con plan pagado sin vencimiento
- **WHEN** se aplica la migración de este cambio a una empresa ACTIVA con plan pagado y sin fecha de vencimiento
- **THEN** la empresa recibe una suscripción mensual de su plan cuyo período termina 30 días después de la migración
