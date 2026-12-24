# Design

## Context

`ResumenVentas` ya lee las ventas y devoluciones del rango con su `fechaHora` y las agrupa por fecha y sede. La hora se pierde al agrupar. Una sede también puede registrar solo el total del día, que no tiene hora.

## Goals / Non-Goals

**Goals:** saber cuánto se vendió en cada hora, con cifras que cuadren con el total del resumen.

**Non-Goals:** cambiar cómo se calcula el total, o estimar la hora de lo que no la tiene.

## Decisions

### D1. Dos campos en el resumen, no una ruta nueva

`Resumen` agrega `porHora: [{hora, total, ventas, devoluciones}]` y `sinHora`. La pantalla ya pide este resumen, y los permisos, las sedes y el canal se resuelven igual.

Descartado: `GET /ventas/por-hora`. Repetiría los filtros y las consultas, y podría dar cifras distintas.

### D2. La hora es la de Lima, de 0 a 23

Una venta de las 18:59 va en la hora 18. Se usa `Fechas.ZONA`, igual que para el día. Solo vienen las horas con ventas o devoluciones, en orden. La pantalla completa las que faltan con cero.

### D3. `total` es neto y la devolución resta en su propia hora

Es la misma regla que ya aplica por día: una devolución resta cuando se hace, no cuando se vendió. `total` puede ser negativo si en una hora solo hubo devoluciones. `ventas` cuenta las ventas no anuladas de esa hora, y `devoluciones` es el monto devuelto.

### D4. `sinHora` es el total del resumen menos la suma de las horas

| Caso del día | Las horas | `sinHora` |
|---|---|---|
| Solo ventas detalladas | Todo | 0.00 |
| Solo reporte diario | Vacías | El total del reporte |
| Ventas detalladas y ventas sin registro | Las detalladas | Lo que no tiene registro |
| Reporte diario y ventas detalladas (modo AMBOS) | Las detalladas | La diferencia, que puede ser negativa |

Descartado: ocultar las horas en el modo AMBOS. Se perdería un dato real, y `sinHora` ya avisa que no son todo el día.

### D5. Un rango de varios días suma por hora

No hay un caso especial para un solo día. Con un mes se ve a qué hora se vende más, que es lo que ayuda a decidir turnos.

## Risks / Trade-offs

- [Se lee `porHora` como todo lo vendido] → `sinHora` viene siempre en la respuesta y se documenta.
- [Una caja que registra tarde sus ventas mueve la hora] → Se acepta: es la hora del registro, la única que se guarda.

## Migration Plan

Sin migración. Las ventas existentes ya tienen su hora.
