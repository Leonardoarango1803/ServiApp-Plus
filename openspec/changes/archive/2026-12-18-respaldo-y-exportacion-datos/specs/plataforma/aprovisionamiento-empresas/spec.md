# Spec Delta

## MODIFIED Requirements

### Requirement: Registro de empresa
El sistema SHALL permitir registrar una empresa con razón social, RUC, tipo de contribuyente (RUC 10 persona natural o RUC 20 persona jurídica), rubro, datos de contacto y el usuario administrador inicial. El RUC MUST tener 11 dígitos, empezar en 10 o 20 y ser único entre las empresas de la plataforma que no están ELIMINADA.

#### Scenario: Registro válido
- **WHEN** se envía un registro con RUC 20123456789, rubro "ferretería" y un correo de administrador válido
- **THEN** el sistema crea la empresa en estado PENDIENTE y devuelve su identificador

#### Scenario: RUC duplicado
- **WHEN** se envía un registro con un RUC que ya pertenece a otra empresa
- **THEN** el sistema rechaza el registro con un error de conflicto y no crea nada

#### Scenario: RUC de una empresa dada de baja
- **WHEN** se envía un registro con el RUC de una empresa DADA_DE_BAJA que todavía está en su plazo de retiro
- **THEN** el sistema rechaza el registro con un error de conflicto y no crea nada

#### Scenario: RUC con formato inválido
- **WHEN** se envía un RUC de 10 dígitos o que empieza en 15
- **THEN** el sistema rechaza el registro con un error de validación que indica el campo RUC

### Requirement: Ciclo de vida de la empresa
El sistema SHALL manejar los estados PENDIENTE, ACTIVA, SUSPENDIDA, VENCIDA, ERROR_APROVISIONAMIENTO, DADA_DE_BAJA y ELIMINADA. Solo las empresas ACTIVA SHALL operar. VENCIDA y SUSPENDIDA MUST conservar sus datos para consultarlos y exportarlos; DADA_DE_BAJA, solo durante su plazo de retiro; ELIMINADA MUST NOT ser accesible. Suspender, reactivar, dar de baja y revertir una baja MUST exigir motivo, y cada cambio de estado SHALL quedar en el historial.

#### Scenario: Vencimiento de prueba
- **WHEN** llega la fecha de vencimiento de la prueba y la empresa no contrató un plan
- **THEN** la empresa pasa a VENCIDA y cualquier operación de escritura devuelve un error que indica que la suscripción venció

#### Scenario: Reactivación
- **WHEN** un operador registra el pago de un plan pagado de una empresa VENCIDA
- **THEN** la empresa vuelve a ACTIVA sin pérdida de datos

#### Scenario: Cambio de estado en el historial
- **WHEN** un operador suspende una empresa con motivo "Pedido del cliente"
- **THEN** el historial de la empresa registra el paso de ACTIVA a SUSPENDIDA con el motivo y el operador

#### Scenario: Empresa eliminada inaccesible
- **WHEN** un usuario intenta seleccionar una empresa ELIMINADA
- **THEN** el sistema responde 403 EMPRESA_NO_ACTIVA

#### Scenario: Mantenimiento sin cambio de estado
- **WHEN** se restaura un respaldo de una empresa ACTIVA
- **THEN** la empresa responde 503 EMPRESA_EN_MANTENIMIENTO mientras dura la restauración y sigue ACTIVA al terminar
