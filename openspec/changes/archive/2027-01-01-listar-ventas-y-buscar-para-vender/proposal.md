# Proposal

## Why

Las pantallas Vender y Ventas no se pueden construir con lo que hay. No existe la lista de ventas: se puede pedir una venta por su identificador o el resumen, que el cajero no ve. Y buscar un producto exige `INVENTARIO:VER`, que además abre el kárdex, los traslados y el stock de la empresa. Esa búsqueda tampoco trae lo que se necesita para vender: el precio de la sede y cuánto queda en la tienda.

## What Changes

- **Lista de ventas de una sede**, con `VENTAS:VER`: número, hora, cliente, productos, medios de pago, total, estado y comprobante. Se filtra por medio de pago y por estado. No trae totales del día.
- **El cajero ve las ventas de hoy.** Para pedir otras fechas hace falta `VENTAS:REPORTE`, "Ver el resumen de ventas".
- **Una venta de otro día se busca por su número** o por el de su comprobante, como está en el papel del cliente. Basta `VENTAS:VER`.
- **Búsqueda de productos para vender**, con `VENTAS:CREAR`: nombre, código, precio de la sede, cuánto queda en la tienda y, si no queda, dónde hay. Sin costos ni kárdex.
- Un producto con tallas y colores sale una sola vez, con su precio más bajo. Al buscar "polo m azul" salen esas variantes.
- **El cajero deja de necesitar `INVENTARIO:VER`.** Con `VENTAS:CREAR` también ve las categorías y las fotos de los productos.

Fuera de alcance:
- las ventas en espera, el efectivo recibido y el vuelto, el efectivo cobrado fuera de caja y la marca de quien se cobra a sí mismo;
- buscar al personal sin ver sueldos;
- mostrar la promoción en la búsqueda: aparece al agregar el producto, con el cálculo que ya existe;
- quitar `INVENTARIO:VER` a los roles ya creados, que decide cada empresa;
- las pantallas, que se construyen con el frontend.

## Capabilities

### New Capabilities

### Modified Capabilities
- `tienda/ventas`: lista de ventas, búsqueda por número y búsqueda de productos para vender.
- `tienda/catalogo-productos`: quién ve las categorías y las fotos.

## Impact

- `ventas`: dos servicios de consulta y tres rutas: `GET /ventas`, `GET /ventas/busqueda` y `GET /ventas/productos`.
- `catalogo`: búsqueda agrupada por modelo en `CatalogoApi`, y los permisos de consulta de categorías y fotos.
- `inventario`: stock de varios productos por sede y almacén en una sola consulta, en `InventarioApi`.
- `compartido` y `facturacion`: números de comprobante de varias ventas, y la venta de un comprobante.
- API: rutas nuevas. Las actuales no cambian su respuesta.
- Base de datos: sin migraciones ni permisos nuevos.
- Frontend: se regenera el contrato.
- `backend/README.md` y los diseños de Ventas y caja y de Ajustes.
