# Proposal

## Why

Cambiar una talla es de lo más común en una tienda y hoy el sistema no lo tiene. Hay que devolver y vender aparte: las dos operaciones quedan sin unir, la caja mueve el importe completo en vez de la diferencia, y el cajero no puede hacerlo porque devolver pide el permiso de anular.

Tampoco hay forma de decir hasta cuándo se cambia algo ni qué no se cambia. El dueño decidió el 25 de diciembre de 2026 que cada empresa pone esas dos reglas y que el plazo empieza en 7 días.

Segunda parte del issue #26. La primera está en `permisos-ventas-y-aviso-deuda` y no depende de esta.

## What Changes

- Operación nueva para cambiar un producto vendido por otro o por varios. Devuelve lo anterior, registra una venta nueva unida a la original y mueve solo la diferencia.
- El cajero la hace si no hay que devolver dinero. Si lo hay, se pide además `VENTAS:ANULAR`.
- Un cálculo previo dice la diferencia sin guardar nada.
- Dos reglas por empresa y por sede: `PLAZO_CAMBIO_DIAS`, que empieza en 7, y `CATEGORIAS_SIN_CAMBIO`, que empieza vacía. El plazo se cuenta desde la primera venta.
- **BREAKING**: una venta con cambios no se anula. Se puede devolver lo que queda o volver a cambiarlo.
- El cambio no cuenta como otra venta en los resúmenes ni en el uso del plan. Los totales suman o restan solo la diferencia.
- Con comprobante electrónico, el cambio emite una nota de crédito por lo devuelto y un comprobante nuevo por lo entregado. **Falta confirmarlo con el contador antes de programar.**

Fuera de alcance:
- cambiar en una sede algo comprado en otra;
- cambiar una compra cargada al sueldo, que se anula completa;
- vales o saldo a favor del cliente;
- devolver por Yape o tarjeta: el dinero sale en efectivo, como en una devolución;
- la pantalla, que se construye con el frontend.

## Capabilities

### New Capabilities

- `tienda/cambios-producto`: qué se puede cambiar, cómo se calcula la diferencia, quién puede hacerlo y qué queda registrado.

### Modified Capabilities

- `tienda/ventas`: anular una venta con cambios, reembolso de lo que vino de un cambio y conteo en los reportes.
- `tienda/comprobantes-electronicos`: comprobantes de un cambio.

## Impact

- Módulo `ventas`, con un servicio nuevo que reutiliza la venta y la devolución. Contratos de `inventario` y `catalogo`.
- Dos rutas nuevas: `POST /api/v1/ventas/{id}/cambios` y `POST /api/v1/ventas/{id}/cambios/calculo`.
- Migraciones: en la base de control, las dos reglas y el medio de pago interno `CAMBIO`; en la de cada empresa, columnas en `venta` y `venta_devolucion` y las vistas de reportes. Sin permisos ni dependencias nuevas.
- Resumen de ventas, comparativo de sedes, reportes personalizados y contador de ventas del plan.
- Documentación: `backend/README.md` y los diseños de Ventas y caja y de Ajustes.
