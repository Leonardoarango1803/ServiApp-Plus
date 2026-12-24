# Tasks

## 1. Autenticación y plataforma

- [x] 1.1 Renombrar las rutas de `AuthController` según D2 y actualizar `PruebaIntegracion.login` y `token`, las pruebas de autenticación y el limitador por IP si nombra rutas.
- [x] 1.2 Renombrar las operaciones de la plataforma según D4: aprovisionamiento, reintento, extensión de prueba, vencimientos, migraciones, envío de prueba y cronograma tributario.
- [x] 1.3 Cambiar el estado de operadores y planes a `PATCH /estado` según D3, con las mismas reglas que hoy.

## 2. Módulos de la tienda

- [x] 2.1 Cambiar a `PATCH /estado` los proveedores, las cuentas de dinero, los gastos fijos, los cupones (solo `false`; `true` responde 422) y las promociones (`PAUSADA` o `ACTIVA`).
- [x] 2.2 Renombrar según D5 las listas de valores, la asistencia por día y el kárdex, el stock y la disponibilidad de inventario. Pasar el costo de proveedores a `?productoId=`.
- [x] 2.3 Declarar las rutas de adjuntos por tipo de documento y quitar `/compras/{tipo}/{id}/adjuntos`. Probar que `/compras/pedidos/{pedidoId}/adjuntos` no choca con `/compras/{compraId}/adjuntos`.
- [x] 2.4 Renombrar las simulaciones de precio y de promoción, el reporte de uso de promociones y la cantidad de avisos no leídos.
- [x] 2.5 Poner el nombre del recurso a los parámetros de las rutas anidadas, según D6.

## 3. Verificación y documentación

- [x] 3.1 Actualizar todas las pruebas a las rutas nuevas y comprobar con una búsqueda que ninguna prueba usa una ruta antigua.
- [x] 3.2 Agregar una prueba que recorra las rutas antiguas y espere 404, y otra que verifique el inicio de sesión, el cambio de estado de una promoción y la cantidad de avisos no leídos con las rutas nuevas.
- [x] 3.3 Actualizar las rutas de cada sección de `backend/README.md` y quitar el aviso de rutas pendientes de la convención. Correr la suite completa (`mvn -o test`) sin fallos.
