# plataforma/suscripciones-cobros Specification

## Purpose

Lleva la suscripción de cada empresa a la plataforma: el plan y el ciclo que paga, los períodos cubiertos por pagos registrados a mano, el vencimiento con período de gracia y los avisos para que la empresa renueve a tiempo.

## Requirements

### Requirement: Suscripción de la empresa
Cada empresa SHALL tener una suscripción con plan, ciclo (`MENSUAL` o `ANUAL`), precio del ciclo, inicio y fin del período vigente y las condiciones del período (módulos y límites del plan) copiadas al iniciar el período. Al activarse una empresa en prueba, su suscripción SHALL empezar con el plan de prueba, sin precio y con fin según la duración del plan.

#### Scenario: Suscripción inicial de prueba
- **WHEN** se activa una empresa registrada el 2027-01-01 con la prueba de 30 días
- **THEN** su suscripción tiene el plan de prueba, precio 0 y fin de período 2027-01-31

#### Scenario: Condiciones congeladas
- **WHEN** una empresa paga el plan BASICO con límite de 3 usuarios y luego un operador sube ese límite a 5
- **THEN** la empresa conserva el límite de 3 hasta que empiece su siguiente período

### Requirement: Registro de pagos
Un operador SHALL poder registrar un pago manual de una empresa con fecha (no futura), monto mayor que cero, medio (`TRANSFERENCIA`, `YAPE`, `PLIN`, `EFECTIVO`, `TARJETA` u `OTRO`), referencia opcional, plan, ciclo y cantidad de períodos (de 1 a 12). El pago SHALL cubrir los períodos desde el día siguiente al fin del período vigente o, si la empresa está vencida o en prueba, desde la fecha del pago.

#### Scenario: Renovación mensual a tiempo
- **WHEN** una empresa con BASICO mensual que vence el 2027-03-31 paga 49.90 por Yape el 2027-03-28 por 1 período
- **THEN** el pago cubre del 2027-04-01 al 2027-04-30 y el fin del período pasa a 2027-04-30

#### Scenario: Pago anual
- **WHEN** una empresa paga el plan PRO anual con precio anual 999.00 el 2027-05-10 estando en prueba
- **THEN** el pago cubre del 2027-05-10 al 2028-05-09, la empresa queda con PRO anual y las condiciones de PRO

### Requirement: Monto esperado del pago
El monto esperado de un pago SHALL ser el precio del ciclo del plan por la cantidad de períodos. Si el monto registrado difiere, el pago SHALL exigir una observación y registrar la diferencia.

#### Scenario: Monto distinto con observación
- **WHEN** un operador registra 40.00 por un período de BASICO mensual con la observación "Descuento de lanzamiento"
- **THEN** el pago queda con monto 40.00, esperado 49.90 y diferencia −9.90

#### Scenario: Monto distinto sin observación
- **WHEN** un operador registra 40.00 por un período de BASICO mensual sin observación
- **THEN** el sistema responde un error de validación en `observacion` indicando el monto esperado de 49.90

#### Scenario: Plan sin precio anual
- **WHEN** un operador registra un pago anual de un plan sin precio anual
- **THEN** el sistema responde un error de validación en `ciclo`

### Requirement: Cambio de plan con el pago
Un pago con un plan distinto al vigente SHALL cambiar el plan al iniciar el período que cubre: si cubre desde hoy (empresa vencida o en prueba), el cambio SHALL aplicarse de inmediato, con sus módulos y límites; si cubre un período futuro, el plan vigente SHALL mantenerse hasta su fin.

#### Scenario: Subir de plan al renovar
- **WHEN** una empresa con BASICO que vence el 2027-03-31 paga el 2027-03-20 un período de PRO
- **THEN** la empresa sigue con BASICO hasta el 2027-03-31 y desde el 2027-04-01 tiene PRO con sus módulos y límites

### Requirement: Cambio de plan sin pago
Un operador ADMIN o VENTAS SHALL poder asignar a una empresa ACTIVA o SUSPENDIDA un plan pagado activo sin registrar un pago: el plan, sus módulos, sus límites y el precio del ciclo SHALL reemplazar los del período vigente sin cambiar su fin. La asignación MUST NOT reactivar una empresa VENCIDA, que necesita un pago.

#### Scenario: Cambio de plan a mitad de período
- **WHEN** un operador asigna PRO a una empresa con BASICO cuyo período termina el 2027-04-30
- **THEN** la empresa tiene de inmediato los módulos y límites de PRO y su período sigue terminando el 2027-04-30

#### Scenario: Asignar plan a una empresa vencida
- **WHEN** un operador asigna PRO a una empresa VENCIDA
- **THEN** el sistema responde 409 indicando que debe registrarse un pago

### Requirement: Anulación de pagos
Un operador ADMIN SHALL poder anular el último pago vigente de una empresa con motivo. La anulación SHALL devolver el fin del período al que tenía antes de ese pago y, si el período anulado aún no había empezado, restaurar el plan y las condiciones anteriores. Un pago que no es el último MUST NOT poder anularse.

#### Scenario: Anular un pago registrado por error
- **WHEN** un ADMIN anula con motivo "Pago duplicado" el último pago, que había llevado el fin del 2027-04-30 al 2027-05-31
- **THEN** el fin del período vuelve a 2027-04-30 y el pago queda anulado con su motivo

#### Scenario: Anular un pago anterior
- **WHEN** un ADMIN intenta anular un pago que no es el último de la empresa
- **THEN** el sistema responde 409 indicando que primero debe anularse el pago posterior

### Requirement: Listado de pagos
La plataforma SHALL listar los pagos de una empresa y los pagos de todas las empresas en un rango de fechas, con filtros por medio y por plan, y SHALL dar el total cobrado del rango sin contar los anulados.

#### Scenario: Cobrado del mes
- **WHEN** un operador lista los pagos del 2027-04-01 al 2027-04-30 y hay 3 pagos vigentes de 49.90 y uno anulado
- **THEN** recibe los 4 pagos y el total cobrado de 149.70

### Requirement: Período de gracia y vencimiento
Al terminar el período de un plan pagado, la empresa SHALL seguir ACTIVA durante los días del parámetro global `DIAS_GRACIA` (7 por defecto, de 0 a 30) y pasar a VENCIDA al día siguiente del fin de la gracia. El plan de prueba MUST NOT tener gracia. Un pago registrado durante la gracia o estando VENCIDA SHALL dejar la empresa ACTIVA.

#### Scenario: Empresa en gracia
- **WHEN** el período de una empresa con BASICO terminó el 2027-03-31 y hoy es 2027-04-03
- **THEN** la empresa sigue ACTIVA, puede registrar ventas y su suscripción indica gracia hasta el 2027-04-07

#### Scenario: Fin de la gracia
- **WHEN** el proceso nocturno corre el 2027-04-08 para esa empresa sin pago
- **THEN** la empresa pasa a VENCIDA y sus escrituras devuelven 403 SUSCRIPCION_VENCIDA

#### Scenario: Prueba sin gracia
- **WHEN** la prueba de una empresa terminó ayer
- **THEN** el proceso nocturno la pasa a VENCIDA

#### Scenario: Pago estando vencida
- **WHEN** se registra un pago de una empresa VENCIDA
- **THEN** la empresa vuelve a ACTIVA con un período que empieza en la fecha del pago

### Requirement: Consulta de la suscripción por la empresa
Cualquier usuario autenticado de una empresa SHALL poder consultar la suscripción de su empresa: plan, ciclo, fin del período, días restantes, si está en gracia y hasta cuándo, estado y sus últimos pagos (fecha, monto, medio y períodos, sin observaciones internas).

#### Scenario: Consulta en gracia
- **WHEN** un usuario de una empresa en gracia consulta su suscripción
- **THEN** recibe `enGracia` verdadero, la fecha de fin de la gracia y los días que faltan para quedar en solo lectura

### Requirement: Avisos de vencimiento a la empresa
La suscripción SHALL publicarse como fuente de vencimientos `SUSCRIPCION` de la bandeja de avisos, con 7 días de anticipación por defecto (configurables como las demás fuentes) y hasta que se registre el pago, visible para usuarios con permiso `CONFIGURACION:MODULOS`, con el plan y el precio del ciclo como monto, de modo que también llegue en el resumen diario por correo y WhatsApp cuando la empresa tiene notificaciones.

#### Scenario: Aviso previo
- **WHEN** a una empresa con BASICO mensual le faltan 5 días para el fin de su período
- **THEN** la bandeja de un administrador de la empresa muestra el aviso de renovación del plan Básico por 49.90 con su fecha de vencimiento

#### Scenario: Aviso que desaparece al pagar
- **WHEN** se registra el pago que renueva ese período
- **THEN** el aviso deja de aparecer en la bandeja
