# Proposal

## Why

Tiendas de ropa, calzado o accesorios venden un mismo artículo en varias tallas y colores. Hoy cada combinación se registra como un producto suelto, así que no hay forma de ver "el polo básico" como un todo: su stock por talla, una promoción para todas sus tallas, o un selector de talla y color en la tienda web. La tienda web y las ventas en línea necesitan esa estructura antes de construirse.

## What Changes

- **Modelos de producto con atributos.** Un modelo, por ejemplo "Polo básico", agrupa variantes que se distinguen por atributos como talla o color, con valores ordenados. Los atributos y sus valores los configura la empresa.
- **Cada variante es un producto.** Tiene su código, sus códigos de barras, su precio, su costo, su stock y su kárdex. Inventario, ventas, compras, caja y reportes siguen funcionando igual, porque ya trabajan por producto.
- **Generación de variantes.** Se eligen los valores de cada atributo y el sistema crea las combinaciones, con códigos sugeridos y el precio y el costo del modelo. Se pueden ajustar o desactivar variantes una por una.
- **Datos heredados del modelo.** Las variantes toman del modelo la categoría, la unidad y la descripción. Su precio puede ser el del modelo o uno propio.
- **Búsqueda por modelo.** Una variante se encuentra por su modelo y sus atributos, por ejemplo "polo básico m negro".
- **Stock por modelo.** Se consulta en una matriz de atributos (talla × color) por almacén.
- **Promociones por modelo.** Una promoción puede aplicarse a un modelo completo, con todas sus variantes actuales y futuras.

## Capabilities

### New Capabilities
<!-- ninguna: las variantes amplían el catálogo -->

### Modified Capabilities
- `tienda/catalogo-productos`: se agregan los modelos con atributos, la generación de variantes, la herencia de datos y la búsqueda por atributos.
- `tienda/movimientos-inventario`: se agrega la consulta de stock de un modelo por atributos.
- `tienda/promociones`: se agrega el modelo como alcance de una promoción.

## Impact

- **Catálogo:**
  - migración de empresa con las tablas `atributo`, `atributo_valor`, `modelo`, `modelo_atributo` y `producto_atributo`, y la columna `producto.modelo_id`;
  - semilla de los atributos TALLA (XS a XXL) y COLOR (colores comunes);
  - servicio y rutas de modelos;
  - `CatalogoApi.ProductoInfo` gana el modelo y los atributos.
- **Inventario:** una consulta nueva de stock por modelo.
- **Precios:** alcance `MODELO` en las promociones y en el simulador, que usa la misma validación.
- **Compatibilidad:** sin cambios incompatibles. Los productos existentes siguen sin modelo, y los datos y las rutas actuales no cambian.
- **Fuera de alcance:**
  - compras por matriz de tallas;
  - fotos por variante (las fotos llegan con la tienda web);
  - convertir productos sueltos existentes en variantes de un modelo, que queda como mejora.
