# Design

## Context

- Ya existen las rutas para devolver, cobrar, anular un cobro y ver deudas. Registrar un cobro acepta `Idempotency-Key`. Devolver, no.
- Una devolución resta primero la deuda del cliente. El resto sale en efectivo, aunque la venta se haya pagado con Yape o tarjeta. Con un pago en línea no sale de la caja: queda pendiente de devolver.
- Devolver y anular piden `VENTAS:ANULAR`. Cobrar pide `VENTAS:COBRAR`, y ver deudas `VENTAS:CUENTAS`.
- El descuento a mano pide `VENTAS:DESCONTAR`. El de personal y los cupones, no.
- La lista de empleados pide `PERSONAL:VER` y muestra cuánto debe cada uno. Un cajero no la ve.

## Goals / Non-Goals

**Goals:** corregir una venta y cobrar una deuda sin mover dinero dos veces, y que la persona sepa antes de confirmar cuánto sale de la caja.

**Non-Goals:** unir una devolución con una venta nueva; administrar clientes, promociones o personal.

## Decisions

### D1. Direcciones

`/ventas/por-cobrar` es una pestaña nueva, para quien tiene `VENTAS:CUENTAS` o `VENTAS:COBRAR`. `/ventas/por-cobrar/{clienteId}` abre a un cliente. Devolver se abre desde la venta, como Anular.

### D2. Lo que se necesita del backend

Cuatro cosas, en su propio cambio:

1. **Equipo:** nombres de los empleados activos, cuál es la persona que pregunta y el porcentaje de descuento de la sede, con `VENTAS:CREAR`. Sin sueldo, deuda ni documento.
2. **Cálculo de una devolución:** total, lo que baja de la deuda y lo que sale en efectivo, sin guardar nada.
3. **Clave en la devolución:** repetirla devuelve la que ya se registró. La misma clave con otros datos responde 409.
4. **Número de venta** en las deudas, los movimientos del cliente y lo que pagó cada cobro.

Descartado: calcular la devolución en la pantalla. El cupón se reparte entre las líneas con un redondeo propio, y lo que queda de la deuda depende de los cobros. Serían dos cuentas que tarde o temprano no coincidirían.

Descartado: sin clave, releer la venta después de un corte. Si la primera devolución todavía se está registrando, la lectura no la ve, y repetirla sacaría el dinero dos veces.

### D3. Un dinero que se mueve una sola vez

Devolver y cobrar usan el mismo mecanismo que vender: clave propia, guardado en la pestaña por persona, empresa y sede antes de enviar, y "Comprobar" si no llega la respuesta. Mientras no se sepa, no se puede empezar otra devolución ni otro cobro en esa pestaña.

Anular un cobro no necesita clave, porque no se puede anular dos veces. Tras un corte se lee el cobro y se muestra cómo quedó.

### D4. Devolver

Cada línea muestra lo vendido y lo que queda por devolver. La pantalla empieza con todo en cero, para no devolver de más por descuido, y tiene "Devolver todo". Tras cada cambio se pide el cálculo, como en la venta, y Confirmar espera al resultado. Si al confirmar cambió algo, el cálculo se pide otra vez.

El efectivo sale de la caja que corresponda, con la misma regla que al vender. Si hace falta una caja y no hay ninguna abierta, Confirmar queda deshabilitado con el motivo.

Si parte de la venta se pagó con Yape o tarjeta, la pantalla aclara que igual sale en efectivo.

Una venta cargada al sueldo no se devuelve en partes: solo se ofrece anularla. El envío de un pedido web tampoco se devuelve aquí.

Lo devuelto vuelve al almacén de donde salió. La pantalla lo dice, y avisa que una prenda con falla también cuenta como disponible.

### D5. Por cobrar

La lista sale del reporte de antigüedad de la sede que se ve, con el total y lo vencido. Al abrir un cliente se ven sus ventas pendientes, de la más antigua a la más nueva, y sus movimientos de los últimos tres meses. Se puede ver más atrás.

El cobro se reparte empezando por lo más antiguo, o va a una sola venta si la persona la elige. Siempre se envían las ventas pendientes **de la sede que se ve**: sin indicarlas, el backend cobraría también las de las otras sedes de la persona. El monto empieza con el total y no puede superarlo.

Quien cobra pero no tiene `VENTAS:CUENTAS` busca al cliente por su nombre, ve cuánto debe en las sedes de la persona y cobra desde lo más antiguo. No ve el detalle, y la pantalla dice que el cobro puede ir a otra de sus sedes.

### D6. Anular un cobro

Se abre desde los movimientos del cliente. Antes de confirmar dice cuánto vuelve a deber. El efectivo sale de la caja donde entró o, si ya cerró, de la que corresponda hoy. Yape y tarjeta se devuelven a mano.

Si anular una venta falla porque tiene cobros, el aviso los muestra para abrirlos desde ahí.

### D7. Comprar como parte del equipo

"¿Quién compra?" tiene dos partes, Clientes y Equipo. La venta lleva uno u otro. Al elegir a alguien del equipo se aplica el descuento de personal, si la sede tiene uno, y se puede quitar. Aparece el medio "A su sueldo", que puede pagar todo o una parte.

Si la persona se elige a sí misma, la pantalla dice que la venta quedará a su nombre. El backend todavía no la marca para quien supervisa.

La pantalla no muestra cuánto debe esa persona. El prototipo lo mostraba, pero la spec del 31 de diciembre lo prohíbe, para que nadie averigüe cuánto gana otro. El aviso de que la deuda pasa del próximo pago sale después de registrar, sin montos.

### D8. Rebajar una línea

Con `VENTAS:DESCONTAR`, cada línea tiene "Rebajar". Se escribe cuánto se descuenta en soles, o se toca 5 %, 10 % o 20 %, y se ve cómo queda la línea. No hay precio a mano.

Una rebaja reemplaza la promoción y el descuento de personal de esa línea. Si los hay, la pantalla lo dice antes de aplicar. Cambiar la cantidad quita la rebaja y lo avisa, porque ya no corresponde al importe.

### D9. Cupón

"Agregar cupón" aparece si la empresa tiene el módulo de precios. El código viaja en cada cálculo. Si no se aplica, la venta muestra el motivo y cuánto falta, y no se puede cobrar hasta quitarlo o cumplir la condición. Así nadie cobra sin el descuento que prometió.

La venta guardada en la pestaña suma el cupón, las rebajas y a quién compra. Una venta guardada antes de este cambio se sigue abriendo.

## Risks / Trade-offs

- [El descuento de personal sirve para cualquier empleado, compre o no (#79)] → la venta guarda el nombre de quien compró y se ve en Ventas. Lo corrige el backend.
- [Devolver una venta pagada con Yape saca efectivo de la caja] → se avisa antes. Es la regla actual del backend y deja la caja cuadrada.
- [Una prenda con falla vuelve a figurar disponible] → la pantalla lo avisa. Darla de baja llega con el segundo cambio de Productos.
- [Dos personas cobran a la vez al mismo cliente] → el backend rechaza lo que pasa de la deuda, y la pantalla la vuelve a leer.
- [Dos operaciones a la vez pueden bloquearse (#52)] → la que se cancela responde con error, queda en duda y se comprueba con su clave.

## Migration Plan

Sin migración de datos en la pantalla. Las rutas nuevas tienen que estar en `main` antes de terminar.

## Open Questions

Ninguna que impida empezar.
