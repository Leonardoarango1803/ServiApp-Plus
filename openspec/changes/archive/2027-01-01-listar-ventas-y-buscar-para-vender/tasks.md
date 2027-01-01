# Tasks

## 1. Pruebas primero

- [x] 1.1 Crear `ListaVentasTest` en `app/src/test/java/pe/gestion/ventas`, con un caso por escenario de la lista y de la búsqueda por número. Incluir la medianoche de Perú, una venta web, una cargada al sueldo y otra sede.
- [x] 1.2 Crear `BuscarParaVenderTest`, con un caso por escenario de la búsqueda de productos y de las categorías y fotos. El usuario solo tiene `VENTAS:CREAR`.
- [x] 1.3 Comprobar que ninguna respuesta trae costos ni totales del día, y que el precio y el stock coinciden con los de una venta registrada después.
- [x] 1.4 Verificar que fallan antes de implementar.

## 2. Lista de ventas

- [x] 2.1 Consulta paginada por sede, fechas, medio de pago y estado, sin una consulta por cada venta (D1, D2).
- [x] 2.2 Números de comprobante de varias ventas y venta de un comprobante, en `compartido` y `facturacion` (D3).
- [x] 2.3 `GET /ventas` y `GET /ventas/busqueda`. Verificar que no chocan con `GET /ventas/{id}`.

## 3. Búsqueda para vender

- [x] 3.1 Búsqueda agrupada por modelo en `CatalogoApi` (D5, D6). Verificar que las páginas no repiten ni saltan.
- [x] 3.2 Stock por sede y almacén de varios productos en `InventarioApi` (D7).
- [x] 3.3 `GET /ventas/productos`, con el precio de la sede (D4, D8).
- [x] 3.4 Permisos de consulta de categorías y fotos (D9).

## 4. Documentación y verificación

- [x] 4.1 `backend/README.md`: las tres rutas, el permiso para otras fechas y que el cajero ya no necesita `INVENTARIO:VER`. En el diseño de Ventas y caja, quitar "Lista de ventas" y "Buscar productos" de lo que falta. En el prototipo de Ajustes, quitar `INVENTARIO:VER` al rol Cajero.
- [x] 4.2 Medir la lista con 2 000 ventas en un día y la búsqueda con 10 000 productos. Cada página debe responder en menos de 300 ms en el equipo de pruebas.
- [x] 4.3 Correr los paquetes `ventas`, `catalogo`, `inventario` y `facturacion`, más `RutasApiTest`, `ArquitecturaModulosTest` e `IndicesConsultasTest`.
- [x] 4.4 Regenerar el contrato del frontend y correr sus pruebas.
- [x] 4.5 Correr la suite completa, con las correcciones de la revisión: 1344 pruebas en 235 clases. Fallaron dos ajenas al cambio, que pasan al repetirlas: `ComprasPorSedeTest` busca "890" en una respuesta con identificadores al azar (issue #59) y `NumerosAcotadosTest` mide tiempo (135 ms, con tope de 100) mientras corrían otras pruebas a la vez. El último ajuste (el stock de un modelo no resta tallas en negativo) entró después de la suite: se repitieron las 101 pruebas de ventas, sin fallos.
- [x] 4.6 Revisión de seguridad del diff, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- El dueño aprobó la propuesta y las dos reglas el 1 de enero de 2027: el cajero lista solo las ventas de hoy, y deja de necesitar `INVENTARIO:VER`.
- Medido con 2 000 ventas en un día y 10 000 productos: ninguna página tardó más de 160 ms, incluida la primera petición.
- La revisión encontró 2 puntos medios y 6 bajos; quedan corregidos todos menos dos bajos, aceptados. El stock que muestra la búsqueda ya no cuenta lo que está en una ubicación.
- El dueño autorizó archivar y subir el cambio el 1 de enero de 2027.
