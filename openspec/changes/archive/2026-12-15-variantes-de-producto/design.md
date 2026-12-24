# Design

## Context

Hoy inventario (`stock`, `movimiento`), ventas, compras, precios y reportes trabajan por `producto_id`, y `CatalogoApi.ProductoInfo` es la vista que comparten. Las promociones guardan su alcance en `promocion_producto` y `promocion_categoria`. La empresa va en la migración V1_31.

## Goals / Non-Goals

**Goals:**
- Que ningún módulo que trabaja por producto tenga que cambiar para soportar variantes.
- Una variante se vende, compra y cuenta igual que cualquier producto.

**Non-Goals:**
- Un SKU virtual que agrupe stock.
- Matrices en compras.
- Migrar productos sueltos a modelos.

## Decisions

### D1. La variante es una fila de `producto`
`producto` gana `modelo_id` (nullable) y `precio_propio BOOLEAN DEFAULT false`. El nombre de la variante se arma con el del modelo y los nombres de sus valores. La tabla `producto_atributo (producto_id, atributo_id, valor_id)` tiene PK `(producto_id, atributo_id)`. Un índice único sobre la combinación por modelo evita variantes duplicadas: `modelo_id` + valores ordenados, guardados en `producto.combinacion` como texto canónico `TALLA=M;COLOR=NEG`.

*Alternativa descartada:* una tabla `variante` aparte con su propio stock, que obligaría a cambiar inventario, ventas, compras y reportes.

### D2. Herencia aplicada al guardar
Al cambiar el modelo, un servicio de catálogo actualiza en la misma transacción la categoría, la unidad y la descripción de las variantes, y el precio de las que no tienen `precio_propio`. Ese cambio de precio queda en `precio_historial` con origen `MODELO`. Las lecturas no necesitan juntar el modelo, así que la herencia no cuesta nada al consultar.

*Alternativa descartada:* resolver la herencia en cada lectura, que complica todas las consultas existentes.

### D3. Atributos propios del catálogo
Las tablas `atributo (id, codigo UNIQUE, nombre, orden)` y `atributo_valor (id, atributo_id, codigo, nombre, orden, activo, UNIQUE(atributo_id, codigo))` se siembran en la migración con TALLA y COLOR. La tabla `modelo_atributo (modelo_id, atributo_id, orden)` guarda los atributos de cada modelo.

*Alternativa descartada:* `ListasValores`, que es plano (una lista con sus ítems) y no tiene orden por atributo.

### D4. Búsqueda
La columna `producto.busqueda` es una columna generada de PostgreSQL (`GENERATED ALWAYS AS … STORED`): el código y el nombre, sin tildes y en minúsculas. Como el código y el nombre de la variante ya incluyen los del modelo y los valores, no hace falta mantenerla desde el servicio, y los productos cargados por SQL también quedan buscables. La búsqueda separa el texto en palabras y exige todas con `LIKE`. Un índice trigram queda fuera porque exige la extensión `pg_trgm`.

### D5. Matriz de stock
`InventarioApi.stockPorProductos(ids, almacenId?)` hace una sola consulta. La matriz se arma en inventario, que ya depende de catálogo, en `GET /api/v1/modelos-producto/{modeloId}/matriz-stock`, con los atributos y valores que da `CatalogoApi.modelo`. Armarla en catálogo crearía una dependencia circular entre los módulos.

### D6. Alcance MODELO en promociones
La tabla nueva `promocion_modelo` sigue el patrón de las otras. El motor resuelve los productos de la venta con su `modeloId`, que viaja en `ProductoInfo`, así que una variante generada después entra sin tocar la promoción. El simulador usa la misma validación y suma la nueva colección a su solicitud.

## Risks / Trade-offs

- **[Muchas variantes por modelo]** → Tope de 200 combinaciones por generación, con 422 `DEMASIADAS_VARIANTES`.
- **[El límite PRODUCTOS del plan]** → Cada variante cuenta como producto. Se documenta, y la generación respeta el límite y crea lo que cabe informando el resto.
- **[El nombre de una variante desactualizado si cambian el modelo o un valor]** → El servicio regenera nombre y búsqueda de las variantes al renombrar el modelo o un valor.

## Migration Plan

La migración de empresa V1_32 (catálogo, más precios para `promocion_modelo`) es aditiva. Los productos existentes quedan con `modelo_id` nulo. No hay datos que mover.
