# tienda/asistencia Specification

## Purpose

Registra día a día cómo trabajó cada empleado (día completo, medio día, descanso o falta) y sus horas extra, como la libreta de asistencia de la tienda. Es la base del cálculo del pago y avisa cuando alguien deja de venir.

## Requirements

### Requirement: Marcas de asistencia
Un usuario con PERSONAL:ASISTENCIA SHALL registrar una sola marca por empleado y día, con observación opcional:
- COMPLETO;
- MEDIO_DIA;
- DESCANSO: acordado con el empleador, no se paga;
- FALTA_JUSTIFICADA o FALTA_INJUSTIFICADA: ninguna se paga.

Registrar una marca de nuevo la reemplaza. Solo DESCANSO MAY registrarse en una fecha futura. Un día anterior al ingreso o posterior al cese MUST rechazarse con la regla FUERA_DE_VINCULO.

#### Scenario: Día completo
- **WHEN** la cajera marca a Brígida COMPLETO el lunes 1
- **THEN** la asistencia de Brígida del lunes 1 queda como día completo

#### Scenario: Descanso acordado por adelantado
- **WHEN** el miércoles se registra DESCANSO para Melany el viernes de esa semana
- **THEN** el descanso queda registrado para el viernes

#### Scenario: Trabajo en fecha futura
- **WHEN** se intenta marcar COMPLETO para mañana
- **THEN** el sistema rechaza la marca con un error de validación

#### Scenario: Antes del ingreso
- **WHEN** Showy ingresó el miércoles 3 y se intenta marcarla el martes 2
- **THEN** el sistema rechaza la marca con la regla FUERA_DE_VINCULO

### Requirement: Extensión pasado el cambio de turno
Al marcar MEDIO_DIA con hora de salida posterior al fin del turno del empleado ese día, el sistema SHALL exigir una decisión. Sin turno programado, se toma HORA_CAMBIO_TURNO de la sede. Las opciones son:
- CONTAR_COMPLETO: la marca pasa a COMPLETO;
- HORAS_EXTRA: se registran las horas pasadas el fin, editables, que se pagan a la tarifa de hora extra.

Sin decisión, la marca MUST rechazarse con la regla DECISION_REQUERIDA, que indica las horas calculadas. Un día COMPLETO MAY llevar horas extra.

#### Scenario: Apoyo contado como día completo
- **WHEN** Anyi tiene turno de medio día hasta las 14:00, sale a las 18:00 y se elige CONTAR_COMPLETO
- **THEN** su marca del día queda COMPLETO

#### Scenario: Apoyo pagado como horas extra
- **WHEN** Anyi sale a las 16:00 de un turno de medio día que termina a las 14:00 y se elige HORAS_EXTRA
- **THEN** su marca queda MEDIO_DIA con 2 horas extra

#### Scenario: Sin decisión
- **WHEN** se marca MEDIO_DIA con salida a las 16:00 y fin de turno a las 14:00 sin indicar la decisión
- **THEN** el sistema rechaza la marca con la regla DECISION_REQUERIDA y 2 horas calculadas

### Requirement: Propuesta de marcas desde horarios
Un usuario con PERSONAL:ASISTENCIA SHALL pedir que se propongan marcas para una sede, o un empleado, en un rango de fechas hasta hoy. Cada día sin marca y con turno programado recibe COMPLETO si el turno es de jornada completa, o MEDIO_DIA si es de media jornada. Los días sin turno quedan sin marca, y las marcas existentes MUST NOT reemplazarse.

#### Scenario: Semana rotativa propuesta
- **WHEN** Melany tiene turnos completos lunes, martes y jueves, medio turno el miércoles y el sábado, y se proponen las marcas de esa semana
- **THEN** quedan COMPLETO lunes, martes y jueves, MEDIO_DIA miércoles y sábado, y los demás días sin marca

#### Scenario: Marca existente
- **WHEN** el martes ya estaba marcado como FALTA_JUSTIFICADA y se proponen las marcas de la semana
- **THEN** el martes conserva FALTA_JUSTIFICADA

### Requirement: Grilla de asistencia
Un usuario con PERSONAL:VER SHALL consultar la grilla de una sede en un rango de fechas. Por empleado y día, la grilla muestra:
- la marca, "sin marcar" o "fuera de vínculo";
- las horas extra;
- los cargos registrados ese día con su monto;
- si ese día cobró.

Por empleado, la grilla MUST totalizar los días completos, medios días, descansos, faltas y horas extra.

#### Scenario: Semana de Brígida
- **WHEN** se consulta la grilla de la semana en que Brígida tuvo un descanso, un adelanto de 41.00 el martes y cobró ese martes
- **THEN** la fila de Brígida muestra el descanso, el cargo de 41.00 y el pago en el martes, con sus totales de días

#### Scenario: Personal que ya no labora
- **WHEN** se consulta un rango que incluye días posteriores al cese de un empleado
- **THEN** esos días aparecen como fuera de vínculo

### Requirement: Alertas de ausencia
El sistema SHALL generar una alerta cuando un empleado activo acumula dos o más días seguidos, hasta ayer y dentro de su vínculo, con falta (justificada o no) o sin marcar. Los descansos se saltan: no cortan la racha ni suman a ella.

Un usuario con PERSONAL:VER MUST poder consultar las alertas de la sede, que también aparecen en la grilla. Un usuario con PERSONAL:ASISTENCIA MAY marcar una alerta como atendida con una nota.

#### Scenario: Dos faltas seguidas
- **WHEN** la Sra. Lucy tiene falta el lunes 8 y el martes 9
- **THEN** la sede tiene una alerta de ausencia de la Sra. Lucy del 8 al 9

#### Scenario: Descanso entre faltas
- **WHEN** un empleado tiene falta el jueves, descanso el viernes y queda sin marcar el sábado
- **THEN** se genera una alerta, porque el descanso no corta la racha

#### Scenario: Una sola falta
- **WHEN** un empleado tiene una falta y al día siguiente vuelve a trabajar
- **THEN** no se genera alerta

### Requirement: Cierre de la asistencia por periodo
Las marcas de los días incluidos en un periodo de pago confirmado o pagado MUST NOT modificarse; el intento se rechaza con la regla ASISTENCIA_CERRADA. Al anular el periodo, sus días SHALL volver a ser editables.

#### Scenario: Corregir una semana ya pagada
- **WHEN** se intenta cambiar una marca de un día de la semana que ya se pagó a Leonardo
- **THEN** el sistema rechaza el cambio con la regla ASISTENCIA_CERRADA

### Requirement: Asistencia de empleados de otra sede
Marcar o borrar la asistencia de un empleado, proponer sus marcas o atender una de sus alertas MUST responder 403 `SEDE_NO_PERMITIDA`, sin guardar nada, si el empleado es de una sede sin acceso para el usuario.

#### Scenario: Marca en otra sede
- **WHEN** un usuario con acceso solo a "NORTE" marca COMPLETO a un empleado de "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y el día sigue sin marca

#### Scenario: Propuesta para un empleado de otra sede
- **WHEN** ese usuario pide proponer las marcas de la semana de ese empleado
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y no crea ninguna marca
