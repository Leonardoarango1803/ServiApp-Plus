# Design

## Context

`CatalogoApi.paraVender` ya arma tarjetas por producto suelto o modelo, pagina por tarjeta y dice si el texto es un código exacto. `ProductosParaVender` le suma el precio de la sede, el stock vendible del almacén de la venta y la foto principal, en tres lecturas por página. `ConsultasInventario.bajoMinimoEnSede` calcula qué productos de una sede no llegan a su stock mínimo, que se guarda por producto en el catálogo.

La lista nueva combina esas piezas desde `inventario`, que es el módulo dueño del stock y del permiso `INVENTARIO:VER`.

## Goals / Non-Goals

**Goals:** una sola lectura por página con todo lo que muestra una tarjeta, sin costos y sin exigir el permiso de vender.

**Non-Goals:** el detalle por almacén o ubicación, ni cambiar las búsquedas que ya existen.

## Decisions

### D1. Ruta y forma

`GET /api/v1/inventario/existencias?sedeId&q&categoriaId&estado&porReponer&sinPrecio&pagina&tamano`, con `INVENTARIO:VER`. El método del controlador se llama `existencias`.

- `sedeId` es opcional. Sin él se usa la sede del usuario, y una sede que no puede ver responde 403, como el resto del inventario.
- `estado` vale `ACTIVOS` (por omisión) o `INACTIVOS`. Un modelo va según su propio estado: activo, entre los activos y solo con sus variantes activas; inactivo, entre los inactivos. Las variantes inactivas de un modelo activo no salen en la lista, tampoco por el lector.
- `tamano` va hasta 100, como las demás listas.

Respuesta: `{contenido, total, pagina, tamano, exacto, sedeId, almacenTiendaId}`. `total` cuenta tarjetas. `almacenTiendaId` es el almacén de tipo tienda de la sede, el primero por código si hay varios, o vacío si no tiene: así sabe adónde ingresar quien no tiene `ALMACENES:VER`.

Con `exacto`, el código o el código de barras de una variante da una tarjeta `PRODUCTO` de esa variante, con su nombre completo y su `modeloId`. El código de un modelo da la tarjeta `MODELO`. `exacto` respeta `estado`: un producto que ya no se vende no entra por el lector si se piden los activos.

Cada tarjeta:

| Campo | Producto suelto | Modelo |
|---|---|---|
| `id`, `tipo` (`PRODUCTO` o `MODELO`), `codigo`, `nombre`, `unidad`, `categoriaId`, `activo` | sí | sí |
| `precio`, `sinPrecio` | su precio en la sede, o vacío | el menor de sus variantes, o vacío |
| `fotoId`, `fotoProductoId` | su foto principal | la primera variante con foto |
| `stockTienda`, `stockSede` | su stock | la suma de sus variantes |
| `stockMinimo`, `porReponer` | el suyo | la suma de los mínimos, y si alguna variante está por reponer |
| `modeloId` | el de su modelo, si es una variante leída por código | — |
| `variantes` | — | cuántas tiene, según `estado` |
| `creadoPor` (`id`, `nombre`), `creadoEn` | solo si `sinPrecio` | solo si `sinPrecio` |

No trae `costo`, `margen` ni ningún dato que los deje deducir.

Descartado: ampliar `/productos`. Esa ruta es del catálogo, no conoce las sedes ni el stock, y su respuesta ya la usan otras pantallas.

### D2. Stock en la tienda y en la sede

- **Tienda:** lo que se puede vender en los almacenes de tipo tienda de la sede. No cuenta lo que está guardado en una ubicación, igual que `InventarioApi.vendibles`.
- **Sede:** todo lo que hay en los almacenes activos de la sede.
- En un modelo, una variante en negativo cuenta como 0, para no descontar las unidades de otra. Es la regla de `ProductosParaVender`.

No se usa el almacén de la venta, porque lo decide `ventas` y `inventario` no depende de ese módulo. En una sede con una sola tienda el resultado es el mismo.

### D3. Filtros antes de paginar

- **Categoría:** la categoría y todas sus subcategorías.
- **Esperan precio:** solo las tarjetas cuyo precio final queda vacío (D4). `inventario` calcula los productos marcados sin precio que no tienen precio propio en la sede y los pasa a la consulta de tarjetas antes de paginar; un modelo entra si todas sus variantes del estado pedido quedan sin precio. `sinPrecio=false` trae las demás. Con la marca sola, un modelo con una variante con precio o un producto con precio en la sede salían en los pendientes con precio.
- Los ids de los filtros van a la consulta como un arreglo, para no chocar con el límite de parámetros.
- **Por reponer:** los productos cuyo stock en la sede no llega a su mínimo, según `bajoMinimoEnSede`. La lista de ids se pasa a la consulta de tarjetas, así que el total y las páginas son correctos. Un modelo entra si alguna de sus variantes está por reponer.

Descartado: filtrar después de paginar. Dejaría páginas vacías o cortas y un total falso.

### D4. Precio

El precio de la sede si lo tiene, si no el de la ficha. Un producto sin precio lo tiene vacío, salvo que tenga precio propio en esa sede, igual que en la venta.

### D5. Quién lo creó

Solo en las tarjetas sin precio, para la lista de pendientes. Los nombres se leen una vez por página, y si esa lectura falla, la tarjeta sale sin nombre en vez de fallar la lista entera (issue #86).

## Risks / Trade-offs

- [Una empresa con muchos productos con mínimo hace más pesado el filtro por reponer] → `bajoMinimoEnSede` ya lo calcula en dos lecturas. Si hiciera falta, se agrega un índice después.
- [Dos sedes con varias tiendas muestran la suma de todas en `stockTienda`] → Es lo que hay a la venta en la sede. El detalle por almacén sigue en la ficha.

## Migration Plan

Sin migración.
