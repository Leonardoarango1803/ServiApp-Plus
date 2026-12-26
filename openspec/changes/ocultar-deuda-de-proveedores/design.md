# Diseño: Ocultar la deuda de los proveedores a quien no la maneja

## Context

Leído en `main` de GitHub (`a4ae74f`); no se ha reproducido.

`ProveedoresServicio.vista` arma la respuesta de todas las rutas de proveedores y siempre incluye la deuda. La lista admite cuatro permisos: `COMPRAS:VER`, `ANOTAR`, `GESTIONAR` y `PAGAR`. La ficha, todos menos `ANOTAR`. Las cuentas por pagar solo se abren con `VER` o `PAGAR`.

## Goals / Non-Goals

**Goals:** que la deuda se vea en proveedores con los mismos permisos que en cuentas por pagar.

**Non-Goals:** cambiar quién puede buscar o editar proveedores.

## Decisions

### D1. Se decide en un solo lugar

`vista` pregunta si la persona tiene `COMPRAS:VER` o `COMPRAS:PAGAR`. Si no, no consulta la deuda ni la incluye. Así vale para la lista, la ficha y las tres operaciones que devuelven un proveedor, y una ruta nueva no la muestra por descuido.

Descartado: quitarle a quien anota el acceso a la lista. La necesita para enviar un pedido a un proveedor.

Descartado: una ruta aparte sin deuda. Dejaría la ficha y las ediciones sin corregir.

### D2. El dato falta, no vale cero

El campo `deuda` no se envía. Un cero diría que no se le debe nada, y esa persona podría darlo por cierto. Solo ese campo se omite: los demás datos vacíos siguen llegando como hoy.

### D3. Quien solo gestiona proveedores

Una persona con `COMPRAS:GESTIONAR` y sin `VER` ni `PAGAR` hoy ve la deuda en la ficha, pero no puede abrir las cuentas por pagar. Pasa a no verla en ningún lado, como pide el issue.

## Risks / Trade-offs

- [Un rol con `COMPRAS:GESTIONAR` pero sin `COMPRAS:VER` deja de ver la deuda] → Se anota en `backend/README.md`; se corrige dándole `COMPRAS:VER`.
- [Una pantalla que espere siempre el campo] → Todavía no hay frontend. El README dice que puede faltar.

## Migration Plan

Sin migraciones. Para volver atrás basta revertir el commit.
