# Proposal

## Why

La revisión de seguridad de personal encontró tres errores en la planilla, que se ven al leer el código y todavía no se han reproducido:

- Si dos personas anulan a la vez el mismo pago, el dinero puede volver dos veces a la caja o al fondo (issue #35).
- Un pago nuevo puede tomarse por repetido y no hacerse, si su `Idempotency-Key` se parece a otra ya usada (issue #36).
- Generar la planilla de una sede y proponer su asistencia a la vez pueden chocar, y la base de datos cancela una de las dos (issue #37).

Al revisar esto aparecieron otros dos casos parecidos. Usar la misma clave para pagar otros periodos devuelve el pago anterior, como si el nuevo se hubiera hecho. Y dos pagos a la vez de varios periodos de los mismos empleados también pueden chocar entre sí.

## What Changes

- La segunda anulación del mismo pago responde 409 y no devuelve dinero otra vez.
- Un pago se toma por repetido solo si la clave es exactamente la misma.
- **BREAKING**: usar una clave ya usada para pagar otros periodos, o con otro origen, responde 409 `CONFLICTO`. Hoy devuelve el pago anterior con 200.
- **BREAKING**: la clave admite hasta 100 caracteres, como en finanzas. Una más larga responde 400.
- Si el mismo pago se envía dos veces a la vez con la misma clave, los dos reciben el mismo resultado. Hoy el segundo recibe un 409.
- Generar la planilla de una sede, proponer su asistencia y pagar varios periodos bloquean los registros siempre en el mismo orden. Una operación espera a la otra y las dos terminan.

Fuera de alcance:
- revisar si en datos ya guardados hay algún pago devuelto dos veces;
- repetir sola una operación que la base cancele por un choque;
- dos propuestas de asistencia a la vez para los mismos días: una responde 409, como hoy, y se repite;
- anulaciones de otros módulos con un patrón parecido: el pago de un préstamo, un movimiento manual de una cuenta y un consumo del personal. Necesitan su propia revisión.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/planilla`: anulación única de un pago, comparación exacta de la clave de idempotencia y operaciones a la vez sobre los mismos empleados.

## Impact

- Módulo `personal`: `PagosPlanillaServicio`, `PlanillaServicio.generarLote`, `AsistenciaServicio.proponer` y `RepositoriosPersonal`.
- Sin migraciones, rutas, permisos ni dependencias nuevas.
- Se programa sobre `limitar-personal-por-sede` (#14), que ya está en `main` de GitHub y cambia esas mismas clases. Los tres errores siguen en esa versión. Antes hay que traer esos commits a esta copia y resolver `filtrar-personal-por-sede`, un segundo intento del mismo issue que está aquí sin guardar.
- Documentación: `backend/README.md`, en la sección de planilla, y `docs/seguridad/REGISTRO-AUDITORIA.md`.
