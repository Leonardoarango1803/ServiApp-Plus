# Propuesta: Ocultar la deuda de los proveedores a quien no la maneja

## Why

Quien solo anota faltantes (`COMPRAS:ANOTAR`) puede listar los proveedores para elegir a quién enviar un pedido, y recibe con ellos cuánto se le debe a cada uno. La regla de búsqueda ya pide mostrar la deuda solo a quien puede ver las cuentas por pagar, pero el sistema no la aplica (issue #43).

## What Changes

- **BREAKING**: la deuda de un proveedor solo se incluye para quien tiene `COMPRAS:VER` o `COMPRAS:PAGAR`, los mismos permisos que abren las cuentas por pagar. A los demás no les llega ese dato: ni en cero ni vacío.
- Vale para la lista, la ficha y la respuesta al registrar, editar o desactivar un proveedor. Quien solo tiene `COMPRAS:GESTIONAR` tampoco la recibe.
- Quien anota sigue pudiendo buscar y elegir proveedores, con sus demás datos.
- Quien ve la deuda sigue viendo solo la de sus sedes (#12).

Fuera de alcance:
- los demás datos del proveedor, como el plazo de crédito y las notas;
- los costos que hoy ve quien anota en un pedido, o quien recibe en una recepción;
- la pantalla, que se construye con el frontend.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/proveedores`: quién ve la deuda de un proveedor.

## Impact

- **Backend:** `ProveedoresServicio`, en el único punto que arma los datos de un proveedor.
- **API:** las mismas rutas. El campo `deuda` falta cuando la persona no puede verla.
- **Base de datos:** sin migraciones.
- **Otros cambios:** se programa sobre `main` de GitHub, que ya incluye `limitar-compras-por-sede` (#12).
- **Issue:** #43.
