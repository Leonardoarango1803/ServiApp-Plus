# Proposal

## Why

La pantalla de Productos y almacén (`crear-e-ingresar-productos`, D2) necesita una lista que muestre, por cada producto o modelo, su stock en la tienda y en toda la sede, su foto principal y su precio. Hoy ninguna ruta sirve para eso:

- `GET /api/v1/productos` no trae ni stock ni foto.
- `GET /api/v1/ventas/productos` trae las dos cosas, pero exige `VENTAS:CREAR` y obliga a usar el almacén de la venta. El almacenero no debería necesitar el permiso de vender.
- Pedir el stock y la foto de cada tarjeta por separado haría decenas de llamadas por página.

## What Changes

- Ruta nueva `GET /api/v1/inventario/existencias` con `INVENTARIO:VER`, paginada y por sede. Da una tarjeta por producto suelto y otra por modelo, con sus variantes sumadas.
- Cada tarjeta trae código, nombre, unidad, categoría, si está activo, precio o "sin precio", foto principal, stock en la tienda, stock en toda la sede, stock mínimo y si está por reponer. Un modelo trae además cuántas variantes tiene.
- Búsqueda `q` igual a la de `/productos`, con `exacto` cuando el texto es un código o un código de barras, para el lector. La variante leída sale como su propia tarjeta, y un producto que ya no se vende no entra si se piden los activos.
- La respuesta dice cuál es el almacén de la tienda de la sede, para saber adónde ingresar sin el permiso de ver almacenes.
- Filtros: categoría con sus subcategorías, activos o ya no se venden, por reponer y esperan precio. Esta última muestra quién creó el producto y cuándo.
- Sin costos ni márgenes en la respuesta.

Fuera de alcance:
- cambiar `/productos` o `/ventas/productos`;
- el stock por almacén o por ubicación, que ya da `/inventario/productos/{id}/stock`;
- la pantalla, que la construye la sesión de frontend.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/movimientos-inventario`: lista de productos con su stock en la sede.

## Impact

- Módulo `inventario`: controlador y servicio nuevos. Lee el catálogo, los precios de la sede y las fotos por sus API, sin depender de `ventas`.
- Módulo `catalogo`: `CatalogoApi` suma una búsqueda de tarjetas con los filtros nuevos. Reutiliza la consulta de `paraVender` y la lectura de nombres de quien creó el producto.
- Sin migraciones, permisos ni dependencias nuevas.
- Contrato del frontend: una operación nueva, con nombre propio (`existencias`), para no renumerar las demás.
- Documentación: `backend/README.md`.
