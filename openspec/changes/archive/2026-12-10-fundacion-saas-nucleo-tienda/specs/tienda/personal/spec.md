# Spec Delta

## Purpose

Registra a los trabajadores de la empresa, sus puestos con la remuneración base que usará la futura planilla, y los horarios y turnos que cumplen en cada sede.

## ADDED Requirements

### Requirement: Gestión de empleados
El sistema SHALL permitir crear, editar y dar de baja empleados con tipo y número de documento único por empresa, nombres, apellidos, teléfono, fecha de ingreso, puesto, sede y estado (ACTIVO, CESADO). Dar de baja MUST registrar fecha y motivo de cese y conservar el historial.

#### Scenario: Alta de empleado
- **WHEN** se registra un empleado con DNI 40123456, puesto "Cajero" y sede principal
- **THEN** el empleado queda ACTIVO en la empresa

#### Scenario: Cese
- **WHEN** se cesa a un empleado con fecha y motivo
- **THEN** el empleado queda CESADO, deja de aparecer en la programación de horarios y su historial se conserva

### Requirement: Vínculo con usuario del sistema
Un empleado SHALL poder vincularse opcionalmente a un usuario del sistema; al cesar al empleado el sistema MUST desactivar el acceso de ese usuario a la empresa.

#### Scenario: Cese con usuario vinculado
- **WHEN** se cesa a un empleado vinculado a un usuario
- **THEN** el usuario ya no puede iniciar sesión en esa empresa

### Requirement: Puestos
El sistema SHALL permitir definir puestos con nombre, descripción, tipo de remuneración (mensual, quincenal, semanal, diaria o por hora) y monto base. Cambiar el monto base MUST conservar el historial con fecha de vigencia.

#### Scenario: Cambio de remuneración
- **WHEN** el puesto "Cajero" cambia de 1130.00 a 1200.00 mensuales desde el 1 de enero
- **THEN** el historial del puesto muestra ambos montos con sus fechas de vigencia

### Requirement: Turnos
El sistema SHALL permitir definir turnos con nombre, hora de inicio, hora de fin y descanso, admitiendo turnos que cruzan la medianoche.

#### Scenario: Turno nocturno
- **WHEN** se define el turno "Noche" de 22:00 a 06:00
- **THEN** el turno se guarda con duración de 8 horas

### Requirement: Horarios del personal
El sistema SHALL asignar turnos a empleados por fecha o con un patrón semanal y MUST impedir asignar a un mismo empleado turnos que se superpongan.

#### Scenario: Patrón semanal
- **WHEN** se asigna a un empleado el turno "Mañana" de lunes a sábado por el mes de enero
- **THEN** el horario del empleado muestra ese turno en cada lunes a sábado del mes

#### Scenario: Superposición
- **WHEN** se asigna a un empleado un turno de 14:00 a 22:00 el mismo día que ya tiene uno de 08:00 a 16:00
- **THEN** el sistema rechaza la asignación indicando el turno en conflicto

### Requirement: Consulta de horarios
El sistema SHALL mostrar el horario por empleado y por sede para un rango de fechas, con las horas programadas totales por empleado.

#### Scenario: Horario semanal de sede
- **WHEN** se consulta el horario de la sede principal para una semana
- **THEN** el sistema devuelve por día los empleados programados y sus turnos, y las horas totales por empleado
