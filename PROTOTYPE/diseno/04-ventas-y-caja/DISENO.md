# Ventas y caja

Prototipo navegable: abrir [index.html](index.html) en el navegador, o entrar desde [Inicio y menú](../01-inicio-y-menu/index.html) con Ventas, Caja o los accesos rápidos. El botón "Prototipo" no es parte del producto: cambia el rol, la forma de registrar y la hora, y muestra la vista de celular. Los datos vuelven al inicio al recargar la página.

## Idea

Vender es armar una bolsa: el estante a un lado y la venta siempre a la vista al otro. Cada caja es un local de la calle, con la cortina arriba si está abierta y abajo si está cerrada. No hay referencia tuya para estos módulos, así que siguen el estilo de los diseños anteriores.

## Pantallas

| Pantalla | Qué se hace |
|---|---|
| Vender | Buscar por nombre o código, leer el código de barras, armar la venta y cobrar en el mismo panel |
| Elegir talla | Al tocar un producto con tallas y colores, elegir la variante en una tabla. Un toque la agrega a la venta |
| En espera | Guardar la venta de un cliente que vuelve luego, atender a otro y retomarla |
| ¿Quién compra? | Elegir a un cliente o a alguien del equipo, con su descuento de personal y la opción de cargarlo a su sueldo |
| Leer códigos | Agregar productos con la cámara del celular o de la computadora |
| Cajas de la sede | Agregar, renombrar o desactivar cajas |
| Fondo guardado | Ver cuánto hay y en qué apartado, sacar dinero, pasarlo entre apartados y ver adónde fue |
| Ventas | Ver lo vendido hoy por medio de pago, abrir una venta, devolver productos o anularla |
| Cambiar un producto | Recibir algo vendido, entregar otra talla o uno o varios productos distintos, y cobrar o devolver la diferencia, en un solo paso |
| Por cobrar | Ver quién debe, cuánto y desde cuándo, y registrar el cobro. Abajo quedan los cobros hechos, con su recibo, y se puede anular uno |
| Caja | Abrir, registrar ingresos, egresos y dinero guardado. Quien dirige la sede ve además cuánto debe haber en el cajón |
| Cerrar caja | Contar por billetes o escribir el total, comparar, y decidir cuánto se guarda y cuánto queda |

En celular, la venta queda resumida en una barra y se abre a pantalla completa. El menú de abajo cambia a las pantallas de venta.

## Reglas

- El cobro acepta efectivo, Yape, tarjeta y a cuenta, y se puede dividir. El vuelto se calcula solo.
- A cuenta exige elegir un cliente y no pasa de su límite de crédito. La factura exige RUC.
- No se vende más de lo que hay en la tienda. Lo que está en el almacén principal se muestra, pero primero hay que traerlo.
- Un producto con tallas y colores es una sola tarjeta. Cada casilla de la tabla dice cuántos quedan, descontando los que ya están en la venta. Si hay una tercera característica, como la manga, se elige arriba.
- Al tocar una variante sin stock, la pantalla dice dónde hay y ofrece otras de la misma talla.
- Al buscar, una letra suelta es una talla: "polo m azul" muestra solo esas variantes y se agregan sin abrir la tabla. El código de la etiqueta agrega la variante exacta.
- En una línea de la venta se puede cambiar la talla, el color o la tercera característica sin perder la cantidad.
- Sin una caja abierta no se cobra en efectivo. Los otros medios sí.
- Una devolución descuenta primero la deuda del cliente y el resto sale en efectivo.
- Al elegir a alguien del equipo se aplica el descuento de personal, que se puede quitar en esa venta. Si un producto tiene promoción, vale la mayor de las dos y no se suman.
- "A su sueldo" solo aparece con alguien del equipo. No mueve la caja: se descuenta de su siguiente pago en [Personal y planilla](../09-personal-y-planilla/DISENO.md). Antes de confirmar se ve cuánto tendría por descontar.
- Una venta cargada al sueldo no se devuelve en partes ni se cambia. Se anula completa, y ya no se le descuenta.
- Si alguien se cobra a sí mismo, la venta queda marcada.
- Con el total del día, lo que el equipo se llevó se anota aparte y se suma al total.
- Una venta en espera la ven todas las cajas de la sede, y cualquiera puede retomarla. Se le puede poner un nombre para reconocerla.
- La espera no aparta stock ni fija el precio. Al retomarla se avisa si algo ya se vendió, y se quita o se reduce.
- Si se retoma una venta con otra a medias, la que estaba a medias queda en espera.
- Al cerrar la última caja de la sede se descartan las que siguen en espera. La pantalla lo avisa antes.
- Una venta de otro día se busca con el número de venta o de comprobante que está en el papel del cliente.
- El cambio de talla compara los precios de hoy. Si las dos prendas valen lo mismo no se cobra nada, aunque el cliente haya comprado con descuento. Nunca se devuelve más de lo que pagó.
- En el cambio por otro producto, lo devuelto vale lo que el cliente pagó, con sus descuentos. Lo nuevo se cobra al precio de hoy, con su promoción, o con el descuento de personal si la venta lo tuvo.
- Lo que se vende por peso no se cambia. Se puede devolver.
- Cada empresa pone en [Ajustes](../12-ajustes/DISENO.md) cuántos días hay para cambiar y qué categorías no se cambian. Empieza en 7 días. El plazo se cuenta desde la primera venta, aunque ya haya habido otro cambio.
- El descuento a mano pide un permiso aparte. El de personal lo sigue dando el cajero.
- Si lo cargado al sueldo pasa del próximo pago, la pantalla lo avisa y deja seguir. No dice cuánto gana la persona.
- Lo que vuelve con una falla queda aparte y no regresa a la venta. En ese caso se puede entregar una igual.
- El cambio queda como una venta nueva unida a la anterior, y no cuenta como otra venta del día. Solo suma o resta la diferencia.
- Una venta con cambios no se anula. Se puede devolver lo que queda o volver a cambiarlo.
- Anular un cobro pide el motivo y deja la deuda de cada venta como estaba antes de ese cobro. El cobro no se borra: queda marcado como anulado. Después se ofrece registrar el correcto.
- El efectivo de un cobro anulado sale de la misma caja donde entró. Si esa caja ya cerró, sale de la que está abierta hoy, y la pantalla lo avisa.
- El efectivo va a la caja de quien cobra. Si no abrió una y la sede comparte caja, va a la única abierta. Si hay dos o más, la pantalla pide elegir y recuerda la elección.
- Si cada cajero usa la suya, nadie cobra en la caja de otro.
- Si la sede permite cobrar sin caja abierta, el efectivo queda anotado aparte, en "Efectivo fuera de caja", y la venta sale marcada. Con Yape o tarjeta nunca hace falta una caja.
- La cámara sigue abierta después de cada lectura y cada código agrega uno. Si no se puede leer, se escribe.
- Solo el administrador agrega, renombra o desactiva cajas. Una caja abierta no se desactiva. El código no se repite en la sede ni se cambia después.
- Del fondo guardado, el cajero saca para pagar mercadería o un gasto. Quien dirige la sede saca además para depositar, para la caja o para el dueño. Se anota quién lo lleva, la fecha y el motivo. Un depósito pide la cuenta y el número de operación.
- Cuando el dueño retira un apartado que cumplió su meta, el apartado se cierra.
- Una venta a cuenta con cobros no se anula hasta anular esos cobros. El aviso los muestra para abrirlos desde ahí.
- Al cerrar se cuenta primero y se compara después, para no copiar el monto esperado.
- El cajero no ve cuánto debe haber en el cajón, ni en Caja ni en un aviso, hasta que cuenta. Si corrige después de comparar, queda guardado también su primer conteo.
- Tampoco ve el total vendido hoy, pero sí cada venta y cada movimiento. Sumándolos podría calcularlo.
- Si falta más que la tolerancia, hay que explicar qué pasó. Lo que sobra se puede marcar como ventas sin registro.
- Lo que queda en el cajón es el fondo sugerido de la siguiente apertura. Si se abre con otro monto, la diferencia queda registrada.
- Sin animación, si la persona pidió menos movimiento.

| Rol | Alcance |
|---|---|
| Cajero | Su sede y su caja. No anula ventas ni cobros, ni devuelve, ni da descuentos a mano sin permiso. Cambia un producto si no hay que devolver dinero |
| Encargada de sede | Todas las cajas de su sede, anulaciones, devoluciones y cierres anteriores |
| Administrador | Todas las sedes, anulaciones, devoluciones y cierres anteriores |

## Dos formas de registrar

El backend permite que cada sede registre venta por venta o solo el total del día. Con el total del día, Vender y Ventas se reemplazan por un formulario con los montos por medio de pago. Al cerrar la caja, lo vendido en efectivo se calcula: contado más egresos, menos el fondo y los otros ingresos.

## Por definir

Falta en el backend:

- **Lista de ventas:** se puede pedir una venta o el resumen, pero no la lista del día. La pantalla Ventas la necesita.
- **Efectivo recibido y vuelto:** no se guardan. La pantalla los calcula y se pierden al terminar.
- **Buscar productos:** exige el permiso de ver inventario, así que el rol de cajero también debe tenerlo.
- **Venta a uno mismo:** el servidor no la marca.
- **Buscar al equipo:** la lista de empleados y lo que tienen por descontar piden el permiso de ver personal, que también muestra cuánto gana cada uno. El cajero necesita solo los nombres y ese total.
- **Venta en espera:** no existe. Si se guardara solo en el equipo, otra caja no podría retomarla.
- **Cambio de un producto:** no existe. Hoy serían una devolución y una venta aparte, sin unir, y la caja movería el importe completo en vez de la diferencia.
- **Permiso para cambiar:** devolver exige el permiso de anular ventas, que el cajero no tiene. El cambio sin salida de dinero necesita uno propio.
- **Caja de un cobro anulado:** el efectivo sale de la caja de quien anula, aunque haya entrado en otra. Con varias cajas abiertas, una quedaría con faltante y la otra con sobrante.
- **Permiso para anular cobros:** hoy lo puede hacer cualquiera que cobre. Debe pedir el permiso de anular.
- **Permiso para el descuento a mano:** no existe. Hoy lo da cualquiera que venda.
- **Permisos del fondo:** el retiro del dueño, el depósito y el paso a la caja deben pedir el permiso de supervisar cajas. Hoy basta con operar una.
- **Monto esperado:** el servidor se lo envía al cajero. No debería hacerlo hasta que cuente, y debe guardar el primer conteo.
- **Plazo y categorías del cambio:** faltan las dos reglas. El plazo se cuenta desde la venta original.
- **Aviso de deuda con el sueldo:** falta una consulta que diga si pasa del próximo pago, sin entregar el sueldo.
- **Efectivo fuera de caja:** la venta se guarda sin caja, pero ninguna consulta suma ese efectivo.
- **Del fondo a la caja:** hoy son dos registros sueltos, una salida del fondo y un ingreso en la caja.
- **Prenda con falla:** la devolución siempre regresa el stock a un almacén. Falta poder apartarla.

Necesita tu decisión:

- **Comprobante del cambio:** el prototipo emite una nota de crédito y una boleta nueva, aunque no haya diferencia. Falta confirmarlo con el contador.
- **Devolver un pago con Yape o tarjeta:** el sistema no devuelve ese dinero. La pantalla avisa que se hace a mano.

Ya decidido, el 25 de diciembre de 2026:

- **Fondo:** el cajero saca para mercadería y gastos. El retiro del dueño, solo quien dirige la sede.
- **Anular un cobro:** solo quien dirige la sede.
- **Monto esperado:** oculto para el cajero hasta que cuenta.
- **Descuento a mano:** con permiso aparte.
- **Compras cargadas al sueldo:** se avisa si pasan del próximo pago, sin bloquear.
- **Cambios:** cada empresa pone el plazo y las categorías. Empieza en 7 días.

De antes: el descuento de personal y la tolerancia los pone cada empresa. El prototipo usa 10 % y S/ 5.00 como ejemplo.

"Imprimir" solo muestra un aviso. La cámara es una simulación.
