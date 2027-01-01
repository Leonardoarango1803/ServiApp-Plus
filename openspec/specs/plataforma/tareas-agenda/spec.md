# plataforma/tareas-agenda Specification

## Purpose
Calcula las tareas de hoy y la agenda de la semana de cada persona con los datos de los módulos, según sus permisos, los módulos activos y sus sedes, sin guardar listas aparte.

## Requirements

### Requirement: Tareas de hoy
El sistema SHALL entregar a cada usuario de una empresa sus tareas de hoy, calculadas al momento de los datos de los módulos. Cada tarea MUST indicar su código, su sede, cuánto queda pendiente, cuánto se hizo hoy y su estado. La respuesta MUST incluir el total de tareas y las hechas. Una tarea sin nada pendiente ni hecho hoy MUST omitirse.

#### Scenario: Traslados por recibir
- **WHEN** un almacenero de Sede Norte consulta sus tareas y hay dos traslados en tránsito hacia Sede Norte
- **THEN** recibe la tarea de recibir traslados con 2 pendientes y estado PENDIENTE

#### Scenario: Sin nada por hacer
- **WHEN** consulta sus tareas una persona cuyos módulos no tienen nada pendiente ni hecho hoy
- **THEN** recibe una lista vacía con total 0

### Requirement: Tareas según permisos, módulos y sedes
Una tarea SHALL mostrarse solo a quien tiene el permiso para completarla, con su módulo activo y en una de sus sedes. Lo que no pertenece a una sede MUST mostrarse solo a quien accede a todas, salvo los mensajes de la mesa de ayuda, que siguen solo su permiso. Con una sede indicada, MUST limitarse a ella y responder 403 `SEDE_NO_PERMITIDA` si no tiene acceso.

#### Scenario: Solo puede ver cajas
- **WHEN** consulta sus tareas alguien con CAJA:VER y sin CAJA:OPERAR
- **THEN** no recibe las tareas de abrir ni cerrar la caja

#### Scenario: Módulo inactivo
- **WHEN** la empresa deja de tener el módulo COMPRAS y consulta sus tareas quien tiene COMPRAS:RECIBIR
- **THEN** no recibe ninguna tarea de compras

#### Scenario: Otra sede
- **WHEN** una persona con acceso solo a Sede Centro pide las tareas de Sede Norte
- **THEN** el sistema responde 403 SEDE_NO_PERMITIDA

#### Scenario: Varios roles
- **WHEN** consulta sus tareas una persona con los roles Cajero y Almacenero
- **THEN** recibe las tareas que le permiten los dos roles, sin repetir

### Requirement: Tarea hecha
Una tarea SHALL quedar hecha cuando no queda nada pendiente y hoy se completó al menos una vez, según los registros del módulo. El sistema MUST NOT ofrecer una forma de marcarla a mano.

#### Scenario: Abrir la caja
- **WHEN** un cajero abre la caja de su sede y vuelve a consultar sus tareas
- **THEN** la tarea de abrir la caja está HECHA y aparece la de cerrarla como PENDIENTE

#### Scenario: Queda parte del trabajo
- **WHEN** se recibió uno de dos traslados en tránsito
- **THEN** la tarea de recibir traslados sigue PENDIENTE, con 1 pendiente y 1 hecho

### Requirement: Tareas de caja sin montos
Las tareas de caja MUST NOT incluir montos ni cuánto debe haber en el cajón. Quien no tiene `CAJA:SUPERVISAR` SHALL ver solo el cierre de su propia caja.

#### Scenario: Caja de otra persona
- **WHEN** un cajero sin caja abierta consulta sus tareas y otra persona tiene una abierta en la misma sede
- **THEN** no recibe la tarea de cerrar la caja

### Requirement: Mensajes por responder
La tarea de responder mensajes SHALL contar las conversaciones abiertas cuyo último mensaje es del cliente y que están asignadas al usuario o sin asignar.

#### Scenario: Conversación de otra persona
- **WHEN** la única conversación que espera respuesta está asignada a otra persona
- **THEN** quien atiende no recibe la tarea de responder mensajes

### Requirement: Agenda de la semana
El sistema SHALL entregar la agenda de una semana, de lunes a domingo, según los permisos, módulos y sedes del usuario: vencimientos, recepciones por llegar, turnos y comprobantes por enviar. Sin fecha indicada MUST usar la semana actual en hora de Lima. Lo vencido sin resolver MUST aparecer en el día de hoy, marcado como vencido. Cada día MUST entregar hasta 50 eventos e indicar su total.

#### Scenario: Semana actual
- **WHEN** quien tiene FINANZAS:VER consulta la agenda y un alquiler de su sede vence el viernes
- **THEN** el alquiler aparece el viernes, con su monto

#### Scenario: Vencido
- **WHEN** un crédito venció la semana pasada y sigue con saldo
- **THEN** quien tiene VENTAS:COBRAR lo ve en el día de hoy, marcado como vencido, y no lo ve al consultar la semana siguiente

#### Scenario: Compra por llegar
- **WHEN** una recepción en camino hacia Sede Centro se espera para el jueves
- **THEN** quien tiene COMPRAS:VER en Sede Centro la ve el jueves

### Requirement: Turnos en la agenda
Quien tiene `PERSONAL:VER` SHALL ver los turnos de sus sedes, agrupados por sede, día y turno. Los demás usuarios SHALL ver solo los turnos del empleado vinculado a su usuario.

#### Scenario: Cajero vinculado
- **WHEN** un cajero sin PERSONAL:VER, vinculado a un empleado con turno el sábado, consulta la agenda
- **THEN** ve su turno del sábado y ningún turno de otra persona

#### Scenario: Usuario sin empleado
- **WHEN** consulta la agenda alguien sin PERSONAL:VER ni empleado vinculado
- **THEN** no recibe turnos

### Requirement: Comprobantes por enviar en la agenda
Quien tiene `FACTURACION:EMITIR` SHALL ver los comprobantes sin aceptar y las ventas por emitir en el último día de su plazo de envío.

#### Scenario: Último día para enviar
- **WHEN** una factura pendiente de envío llega al fin de su plazo el viernes
- **THEN** aparece en la agenda del viernes, aunque la bandeja todavía no avise de ella

### Requirement: Disponibles en todos los planes
Las tareas y la agenda SHALL estar disponibles sin el módulo `NOTIFICACIONES`. Si un módulo falla al calcular lo suyo, el sistema MUST entregar lo de los demás e indicar cuál quedó incompleto.

#### Scenario: Plan Básico
- **WHEN** consulta sus tareas el administrador de una empresa con plan Básico y productos bajo su mínimo
- **THEN** recibe la tarea de reponer productos

#### Scenario: Falla un módulo
- **WHEN** la consulta de compras falla
- **THEN** la respuesta es 200, trae las tareas de los demás módulos y señala COMPRAS como incompleto
