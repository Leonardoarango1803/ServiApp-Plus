# Proposal

## Why

Hoy cualquiera que venda puede bajar un precio a mano, y cualquiera que cobre puede anular un cobro. Son las dos formas más simples de que falte dinero sin que se note.

Además, una compra cargada al sueldo se registra sin avisar que la persona ya debe más de lo que va a cobrar.

El dueño decidió las tres reglas el 25 de diciembre de 2026. Primera parte del issue #26. La segunda, el cambio de productos, va en `cambiar-productos-con-plazo`.

## What Changes

- Permiso nuevo `VENTAS:DESCONTAR`, para poner un descuento a mano.
- **BREAKING**: sin ese permiso, una venta con descuento a mano o con un precio menor al vigente responde 403. El cálculo previo responde igual. Las promociones, los cupones y el descuento de personal siguen como hoy.
- **BREAKING**: anular un cobro pide `VENTAS:ANULAR` en lugar de `VENTAS:COBRAR`.
- El efectivo de un cobro anulado sale de la caja donde entró, si sigue abierta. Hoy sale de la caja de quien anula, y con el permiso nuevo casi nunca será la misma persona.
- Al cargar una compra al sueldo, el sistema avisa si la deuda supera el próximo pago. No bloquea la venta ni dice cuánto gana la persona.

Fuera de alcance:
- un tope de descuento por rol: quien tiene el permiso puede dar cualquier descuento;
- la lista de nombres del equipo para quien vende, que hoy pide ver Personal;
- la caja de la que sale el efectivo al anular una venta;
- la pantalla, que se construye con el frontend.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/ventas`: permiso para el descuento a mano y aviso de deuda del personal.
- `tienda/cuentas-por-cobrar`: permiso para anular un cobro y caja de la que sale el efectivo.

## Impact

- Módulos `ventas`, `personal` y `caja`, y dos contratos de `compartido`: `CargosPersonal` y `RegistroCaja`. Sin rutas nuevas.
- Una migración en la base de control, con el permiso. Sin cambios en las bases de las empresas.
- El rol Administrador recibe el permiso solo. Los demás roles no: cada empresa se lo da a quien corresponda.
- Documentación: `backend/README.md` y los diseños de Ventas y caja y de Ajustes.
