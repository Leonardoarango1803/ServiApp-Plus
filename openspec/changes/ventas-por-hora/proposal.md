# Proposal

## Why

El resumen de ventas llega hasta el día, así que la tienda no puede ver a qué hora vende más. Ese dato sirve para decidir horarios y turnos. El diseño de reportes (`PROTOTYPE/diseno/10-reportes/DISENO.md`) ya muestra las ventas por hora al elegir un solo día, y hoy el backend no las entrega. El dueño pidió agregarlas.

## What Changes

- El resumen de ventas (`GET /api/v1/ventas/resumen`) agrega `porHora`: lo vendido en cada hora de Lima, el número de ventas y lo devuelto.
- Agrega también `sinHora`: la parte del total que no tiene hora, como un reporte diario o una venta sin registro. Así las horas y el total siempre cuadran.
- Respeta los filtros que ya existen: fechas, sede y canal, y las sedes del usuario.
- En un rango de varios días, cada hora suma lo vendido a esa hora en todos los días.

Fuera de alcance:
- horas dentro de cada día de un rango, o promedios por día de la semana;
- medios de pago por hora;
- un campo de hora agrupable en los reportes personalizados;
- la pantalla, que se construye con el frontend.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/ventas`: el resumen de ventas agrega las ventas por hora.

## Impact

- Módulo `ventas`: `ResumenVentas`. La respuesta solo suma dos campos, así que no rompe a quien ya la usa.
- Sin rutas, permisos, migraciones ni dependencias nuevas. Sigue pidiendo `VENTAS:REPORTE`.
- Sin consultas nuevas a la base: usa las ventas y devoluciones que el resumen ya lee.
- Documentación: `backend/README.md` y `PROTOTYPE/diseno/10-reportes/DISENO.md`.
