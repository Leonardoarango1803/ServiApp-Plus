# Proposal

## Why

La aplicación ya vende, cobra y cierra caja, pero una tienda no puede corregir una venta sin anularla completa. Tampoco puede cobrar lo que le deben: vender a cuenta funciona, y cobrar esa deuda no tiene pantalla. Las dos cosas aparecen desde los primeros días.

Es el segundo de los tres cambios de Ventas y caja.

## What Changes

**Devolver productos**
- Desde una venta, elegir qué vuelve y cuánto. Antes de confirmar se ve cuánto baja de la deuda del cliente y cuánto sale en efectivo.

**Por cobrar**
- Ver quién debe en la sede, cuánto y qué ya venció.
- Registrar un cobro, completo o en parte, y ver los cobros anteriores de cada cliente.
- Anular un cobro, con motivo. Si una venta no se puede anular porque tiene cobros, llevar a ellos.

**Compras del equipo**
- Elegir a alguien del equipo como comprador, con su descuento de personal, y cargar la compra a su sueldo.

**Descuento a mano y cupones**
- Rebajar una línea de la venta, con el permiso para hacerlo.
- Agregar un cupón y ver por qué no se aplica.

**En el backend**, que programa la otra sesión en su propio cambio, `rutas-para-devolver-y-cobrar`:
- los nombres del equipo para quien vende, sin sueldos ni deudas;
- el cálculo previo de una devolución;
- una clave para que una devolución no se registre dos veces;
- el número de venta en las deudas y los cobros.

### Fuera de este cambio
- **Cambiar un producto por otro:** espera la respuesta del contador. Mientras tanto se devuelve y se vende aparte.
- **Devolver por Yape o tarjeta:** el dinero sale en efectivo, como ya hace el backend.
- **Crear cupones:** va con Promociones, en la etapa 4. Hasta entonces solo sirven los que ya existan.
- **Anotar lo que se llevó el equipo en una sede que registra solo el total del día:** va con ese formulario, en el tercer cambio.
- **Imprimir el recibo de un cobro:** va con el ticket, en el tercer cambio.
- **Editar clientes y su límite de crédito:** va con Clientes, en la etapa 3.

## Capabilities

### New Capabilities
- `aplicacion/por-cobrar`: ver lo que deben los clientes, cobrarlo y anular un cobro desde la aplicación.

### Modified Capabilities
- `aplicacion/ventas`: devolver productos, vender al equipo, rebajar una línea y usar cupones.

## Impact

- `frontend/`: `modulos/ventas` y `base/`. Una pestaña nueva, Por cobrar. Sin dependencias nuevas.
- Backend: el cambio `rutas-para-devolver-y-cobrar`. Por cobrar, los cupones y la rebaja pueden empezar sin él.
- Documentación: `frontend/README.md`, `docs/PLAN-FRONTEND.md` y el `DISENO.md` del prototipo.
- Issues relacionados, que no se resuelven aquí: #26, #52, #56, #69, #70, #78 y #79.
