# Proposal

## Why

Quien recibe la mercadería necesita crear el producto antes de saber a cuánto se venderá. Hoy puede dejar el precio vacío, pero el sistema guarda 0: el producto se vende a S/ 0.00, o al precio que escriba quien vende, y nadie se entera de que falta completarlo.

Además, cualquiera que edite fichas puede cambiar costos y precios.

El dueño decidió el 25 de diciembre de 2026 que el almacenero crea productos sin costo ni precio, que los completa quien administra y que hasta entonces no se venden. Corresponde al issue #27.

## What Changes

- Un producto o un modelo creado sin precio queda **sin precio**, que ya no es lo mismo que precio 0.
- **BREAKING**: un producto sin precio no se vende (422 `PRODUCTO_SIN_PRECIO`), aunque quien vende escriba uno. En la tienda web no aparece hasta que lo tenga.
- Permiso nuevo `INVENTARIO:PRECIOS`, para poner costo y precio en la ficha.
- **BREAKING**: con solo `INVENTARIO:EDITAR` ya no se puede poner ni cambiar el costo o el precio de un producto, un modelo o una variante (403).
- **BREAKING**: al editar una ficha, no enviar el costo o el precio los deja como están. Hoy los pone en 0.
- Se pueden listar los productos que esperan precio, con quién los creó y cuándo.
- Poner precio al modelo completa todas sus variantes. Ponerle costo completa las que no lo tienen.
- El primer costo conocido de un producto vale para todo su stock. Hoy las unidades sin costo cuentan como 0 y bajan el promedio.
- Los productos que hoy están en 0 y nunca se vendieron quedan sin precio. Los que ya se vendieron siguen igual, con precio 0.

Fuera de alcance:
- ocultar el costo a quien puede ver el inventario: hoy todos los que lo ven lo reciben;
- el costo que se escribe al ingresar mercadería, que sigue con `INVENTARIO:INGRESAR`;
- crear productos desde un archivo;
- la pantalla, que se construye con el frontend.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/catalogo-productos`: productos y modelos sin precio, permiso para el costo y el precio, y lista de pendientes.
- `tienda/ventas`: rechazo de productos sin precio.
- `tienda/tienda-web`: productos publicados sin precio.
- `tienda/precios`: cambios en lote y margen bajo con productos sin precio.
- `tienda/movimientos-inventario`: costo promedio de un producto que no tenía costo.

## Impact

- Módulos `catalogo`, `ventas`, `tiendaweb`, `precios` e `inventario`. Sin rutas ni dependencias nuevas: la lista es un filtro de `GET /api/v1/productos`.
- Migraciones: en la base de control, el permiso; en la de cada empresa, una columna en `producto` y otra en `modelo`.
- El rol Administrador recibe el permiso solo. Los demás roles no: cada empresa se lo da a quien corresponda.
- Documentación: `backend/README.md` y los diseños de Productos y almacén y de Ajustes.
