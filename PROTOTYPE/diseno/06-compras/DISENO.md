# Compras

Prototipo navegable: abrir [index.html](index.html) en el navegador, o entrar desde [Inicio y menú](../01-inicio-y-menu/index.html) con Compras, "Recibir pedido" o "Por recibir". El botón "Prototipo" no es parte del producto: cambia el rol y la hora, y muestra la vista de celular. Los datos vuelven al inicio al recargar la página.

## Idea

La lista de faltantes es una hoja de cuaderno, como la que hoy se escribe a mano. Se escribe "12 aceite" y queda anotado. Al enviarla se convierte en un pedido, y la hoja empieza de nuevo.

Cada pedido muestra su recorrido: enviado, comprado, recibido y pagado. Sale de tu referencia [pedido de compras](../../escritorio/compras/REFERENCIAS.md). Nadie marca esos pasos a mano: salen de las compras, la recepción y los pagos ligados al pedido.

Un producto con tallas y colores se escribe en un cuadro de cuaderno, con las tallas en filas y los colores en columnas. Es el mismo cuadro para anotar lo que falta, marcar lo comprado, registrar la compra y contar lo que llegó. Si el producto tiene una tercera característica, como la manga, hay un cuadro por cada opción.

## Pantallas

| Pantalla | Qué se hace |
|---|---|
| Pedidos | Anotar lo que falta, enviarlo a la dueña o a un proveedor, y ver los pedidos en curso |
| Pedido | Marcar qué se compró y qué no había, registrar la compra, enviar el avance por WhatsApp y cerrar |
| Recepción | Ver lo que viene en camino, marcar los bultos que llegan, contar y aprobar |
| Compras | Ver lo comprado en el mes y lo que se debe, y registrar una compra |
| Proveedores | Contacto, deuda, estado de cuenta y cuánto cobra cada uno por el mismo producto |

En celular, el menú de abajo cambia a estas pantallas.

## Reglas

- Cada sede tiene una sola lista abierta. Se puede anotar un producto del catálogo o texto libre.
- Cada casilla del cuadro es una línea ligada a esa talla y color, para que entre a su propio stock. En pantalla y en el mensaje de WhatsApp van juntas como un solo producto.
- Al anotar, cada casilla dice cuántos hay. En la recepción dice cuántos se esperaban, salvo a quien cuenta a ciegas.
- El costo va por talla. El primero que se escribe se copia a las demás, y se puede cambiar. Con una tercera característica, el primero de cada opción se copia dentro de esa opción: manga larga puede costar más que manga corta.
- Una casilla con rayas no es parte de ese pedido o recepción. Si llega una talla que no se esperaba, se agrega con "Llegó algo más".
- Si una talla vuelve a la lista y ya estaba anotada, se suma.
- Lo que no está en el catálogo se anota como texto y puede llevar tallas y colores, sin una tercera característica, pero no entra al stock hasta vincularlo.
- Lo que está bajo el mínimo y no se ha anotado aparece como sugerencia.
- Para cerrar un pedido hay que decidir qué pasa con cada producto que no se compró: pasa al siguiente o se desiste con motivo.
- Si algo ya estuvo en dos pedidos, la lista lo avisa.
- Un pedido solo se anula si nadie marcó nada todavía. Sus líneas vuelven a la lista.
- Una compra puede pagarse completa, en parte o quedar a crédito. El crédito exige proveedor y vence según su plazo.
- No se puede registrar dos veces el mismo comprobante del mismo proveedor.
- Al pagar una parte de la deuda, se cubre primero lo que vence antes.
- El conteo se puede escribir por partes, como 12+14.
- Quien solo recibe no ve en la recepción cuánto se esperaba hasta terminar el conteo.
- La mercadería entra al stock al aprobar el conteo. Lo que faltó puede volver a la lista.
- Lo que llega sin un producto vinculado queda anotado, pero no entra al stock.
- El flete y los pasajes se suman a la recepción. No cambian el costo del producto.
- Una compra cuya mercadería ya entró al stock no se anula. Se corrige con un ajuste.
- Sin animación, si la persona pidió menos movimiento.

| Rol | Alcance |
|---|---|
| Almacenero | Su sede. Anota, envía pedidos, recibe y cuenta. No ve compras, costos ni deudas |
| Administrador | Todas las sedes. Compra, aprueba, paga y maneja los proveedores |

## Por definir

Falta en el backend:

- **Conteo a ciegas:** la recepción oculta las cantidades esperadas, pero quien cuenta puede verlas en el pedido, porque el permiso de anotar también deja abrirlo.
- **Mensaje agrupado:** el mensaje del pedido repite el nombre del producto en cada talla y color. El prototipo lo escribe una vez, con sus tallas debajo.
- **Tallas repetidas en la lista:** una línea que vuelve de otro pedido queda aparte de la que ya estaba. El prototipo las suma y conserva de qué pedidos vienen.
- **Enviar al proveedor:** quien puede anotar también puede enviar el pedido a un proveedor. Falta separar ese permiso.

Ya decidido, según cómo trabaja tu tienda:

- **Quién envía pedidos:** el cajero o encargado arma la lista y se la envía al dueño. El dueño compra o le pide al proveedor.
- **Aprobar el conteo:** el dueño da el visto bueno. Cada sede puede apagarlo.
- **Pagar una compra:** desde la caja, el fondo, el dinero del dueño o a crédito. Con la caja compartida de la sede, la administradora usa la que esté abierta. El flete y los pasajes también salen de la caja, como gasto del día. Si la compra o el pago se anula, el dinero vuelve.

Sin diseñar: pagar una compra con varios medios a la vez, elegir qué deuda cubre un pago parcial, informe de productos desistidos y recurrentes, antigüedad de la deuda, crear una talla o un color nuevos sin salir de la compra (hoy se hace en Productos y almacén), anular un gasto de recepción, foto del cuaderno de conteo, filtros por fecha y configurar agencias, motivos y mensaje. "Abrir WhatsApp" solo muestra un aviso.
