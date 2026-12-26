# Proposal

## Why

Una persona limitada a una sede solo ve en las listas a los empleados de su sede. Pero si usa el identificador de un empleado, un horario, un periodo o un pago de otra sede, el sistema la deja verlo y cambiarlo: documentos, sueldos, asistencia, planilla y hasta el cese. Es el issue #14, con 6 hallazgos medios.

## What Changes

- **Leer** algo del personal de otra sede responde 404, como si no existiera.
- **Cambiarlo** responde 403 `SEDE_NO_PERMITIDA` y no guarda nada.
- El historial de pagos de un empleado que cambió de sede muestra solo los pagos de las sedes de quien consulta.
- Un pago de varios periodos se rechaza completo si uno es de otra sede. Repetir una `Idempotency-Key` tampoco muestra pagos de otra sede.
- Los errores por documento o usuario repetido ya no dicen quién es el empleado de otra sede.
- Quien tiene acceso a todas las sedes no nota ningún cambio.
- Crear o cambiar puestos, sus sueldos base y los turnos exige acceso a todas las sedes, porque son de toda la empresa. Lo decidió el dueño (ver design, D5).

Fuera de alcance:
- los adelantos desde la caja y los consumos desde ventas a nombre de un empleado de otra sede: son de los issues #15 y #16;
- la caja o el apartado del fondo de donde sale un pago: es del #15;
- que cada persona vea menos datos dentro de su propia sede, como los sueldos.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/personal`: empleados, condiciones de pago, cargos, horarios, puestos y turnos por sede.
- `tienda/asistencia`: marcas, propuestas y alertas por sede.
- `tienda/planilla`: periodos, pagos, boletas e historial por sede.

## Impact

- Módulo `personal`: `PersonalServicio`, `CondicionesPagoServicio`, `CargosServicio`, `HorariosServicio`, `AsistenciaServicio`, `PlanillaServicio` y `PagosPlanillaServicio`.
- Las rutas y la forma de las respuestas no cambian. Hay respuestas 403 y 404 nuevas para quien no tiene la sede.
- Sin migraciones ni dependencias nuevas.
- Documentación: `backend/README.md`.
