# Design

## Context

`SedeConsulta` ya dice a qué sedes tiene acceso cada persona. Las listas del módulo la usan, pero las operaciones por identificador buscan el registro sin preguntar por la sede. `Empleado` y `PeriodoPago` tienen su propia `sedeId`; horarios, marcas, condiciones y cargos toman la del empleado, y un pago, la de su periodo.

El informe completo de la auditoría está fuera del repositorio. Los puntos de abajo salen de leer el código del módulo; al implementar hay que contrastarlos con los 6 hallazgos del informe.

| Servicio | Lecturas sin revisar la sede | Escrituras sin revisar la sede |
|---|---|---|
| `PersonalServicio` | `consultarEmpleado` | `editarEmpleado` (solo revisa la sede nueva), `cesar` |
| `CondicionesPagoServicio` | `consultar` | `cambiar` |
| `CargosServicio` | `deEmpleado`, `adelantos` | |
| `HorariosServicio` | `programacion` con `empleadoId` | `asignar`, `eliminar` |
| `AsistenciaServicio` | | `marcar`, `eliminar`, `proponer` con `empleadoId`, `atender` |
| `PlanillaServicio` | `consultar` | `generar` con `empleadoId`, `liquidar`, `recalcular`, `eliminar`, `editar`, conceptos, `confirmar`, `anular` |
| `PagosPlanillaServicio` | `boleta`, `historial` | `pagar`, su repetición, `anular` |

## Goals / Non-Goals

**Goals:** la misma regla de `completar-filtros-por-sede` en todo el módulo, con una prueba por cada operación de la tabla.

**Non-Goals:** cambiar permisos o roles, o separar quién ve los sueldos.

## Decisions

### D1. Leer da 404 y escribir da 403

Es la regla ya usada en ventas y compras. Al leer se usa `SedeConsulta.visible`. Al escribir, `SedeConsulta.resolver` con la sede del registro.

No se usa `resolverParaEscribir`, porque también rechaza las sedes cerradas: hay que poder cesar, liquidar y pagar a quien trabajaba en una sede que cerró. Eso lo hace solo quien tiene acceso a todas las sedes, porque los demás pierden una sede al cerrarse. Hasta ahora lo podía hacer cualquiera con el permiso, por la falta de revisión.

### D2. La sede se revisa antes que lo demás

La revisión va justo después de buscar el registro, antes de validar su estado o los datos enviados. Así un mensaje como "Brígida está cesada" no le llega a quien no puede verla. En planilla va después del bloqueo, porque el bloqueo es la lectura.

### D3. Manda la sede del registro

Un periodo conserva la sede donde se generó, aunque el empleado se mude después. Por eso:

- un periodo, sus pagos y su boleta se revisan con la sede del periodo;
- lo demás se revisa con la sede actual del empleado;
- mudar a un empleado exige acceso a la sede donde está y a la nueva;
- los periodos de la sede anterior cuentan la deuda total del empleado, pero no detallan sus cargos a quien ya no lo ve, ni en borrador ni confirmados. La boleta con el detalle la saca quien ve la sede actual y la anterior;
- la boleta usa el puesto y la pensión actuales del empleado, como antes;
- si a un borrador le faltan días por marcar, los marca la sede nueva o quien tiene todas las sedes, porque la asistencia es del empleado;
- el historial de pagos exige ver al empleado, y deja fuera los pagos de periodos de otras sedes.

Editar, cesar, cambiar condiciones y generar periodos leen al empleado ya bloqueado. Así la sede que se revisa es la vigente, y una mudanza simultánea no se deshace. Editar sin `sedeId` deja al empleado en su sede; antes lo pasaba a la sede por defecto de quien editaba.

### D4. Los errores no nombran a personas de otra sede

El documento es único en toda la empresa, así que el conflicto se mantiene. Si el empleado que ya lo tiene es de otra sede, el mensaje dice "de otra sede" y no lleva `empleadoId`. Lo mismo al vincular un usuario ya vinculado.

### D5. Puestos y turnos, solo con todas las sedes

Los puestos, su sueldo base y los turnos son de toda la empresa. Antes los cambiaba cualquiera con el permiso del módulo, aunque tuviera una sola sede. El dueño decidió el 25 de diciembre de 2026 que exijan `CONFIGURACION:TODAS_LAS_SEDES`: sin él, 403 `SEDE_NO_PERMITIDA`. Todos los siguen viendo y usando.

La razón es que el sueldo base de un puesto se usa al dar de alta en cualquier sede.

### D6. Los cálculos internos no se revisan otra vez

`CondicionesPagoServicio.vigente` y `AsistenciaServicio.marcas` son datos para el cálculo de la planilla, que ya revisó el periodo. Revisarlos otra vez impediría recalcular el periodo de un empleado que se mudó.

`CargosApi` tampoco cambia: lo usan caja y ventas, que tienen sus propios issues.

## Risks / Trade-offs

- [Alguien que hoy administra dos sedes con acceso a una deja de poder hacerlo] → Se le asigna la otra sede en Usuarios.
- [Un 403 al escribir confirma que el registro existe] → Es la regla ya aceptada en el sistema. Los identificadores no se pueden adivinar.

## Migration Plan

Sin migración.
