# Ventas y caja

Prototipo navegable: abrir [index.html](index.html) en el navegador, o entrar desde [Inicio y menú](../01-inicio-y-menu/index.html) con Ventas, Caja o los accesos rápidos. El botón "Prototipo" no es parte del producto: cambia el rol, la forma de registrar y la hora, y muestra la vista de celular. Los datos vuelven al inicio al recargar la página.

## Idea

Vender es armar una bolsa: el estante a un lado y la venta siempre a la vista al otro. Cada caja es un local de la calle, con la cortina arriba si está abierta y abajo si está cerrada. No hay referencia tuya para estos módulos, así que siguen el estilo de los diseños anteriores.

## Pantallas

| Pantalla | Qué se hace |
|---|---|
| Vender | Buscar por nombre o código, leer el código de barras, armar la venta y cobrar en el mismo panel |
| Elegir talla | Al tocar un producto con tallas y colores, elegir la variante en una tabla. Un toque la agrega a la venta |
| Ventas | Ver lo vendido hoy por medio de pago, abrir una venta, devolver productos o anularla |
| Por cobrar | Ver quién debe, cuánto y desde cuándo, y registrar el cobro |
| Caja | Abrir, ver cuánto debe haber en el cajón y registrar ingresos, egresos y dinero guardado |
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
- Al cerrar se cuenta primero y se compara después, para no copiar el monto esperado.
- Si falta más que la tolerancia, hay que explicar qué pasó. Lo que sobra se puede marcar como ventas sin registro.
- Lo que queda en el cajón es el fondo sugerido de la siguiente apertura. Si se abre con otro monto, la diferencia queda registrada.
- Sin animación, si la persona pidió menos movimiento.

| Rol | Alcance |
|---|---|
| Cajero | Su sede y su caja. No anula ni devuelve |
| Encargada de sede | Todas las cajas de su sede, anulaciones, devoluciones y cierres anteriores |
| Administrador | Todas las sedes, anulaciones, devoluciones y cierres anteriores |

## Dos formas de registrar

El backend permite que cada sede registre venta por venta o solo el total del día. Con el total del día, Vender y Ventas se reemplazan por un formulario con los montos por medio de pago. Al cerrar la caja, lo vendido en efectivo se calcula: contado más egresos, menos el fondo y los otros ingresos.

## Por definir

Falta en el backend:

- **Lista de ventas:** se puede pedir una venta o el resumen, pero no la lista del día. La pantalla Ventas la necesita.
- **Efectivo recibido y vuelto:** no se guardan. La pantalla los calcula y se pierden al terminar.
- **Buscar productos:** exige el permiso de ver inventario, así que el rol de cajero también debe tenerlo.

Necesita tu decisión:

- **Monto esperado:** el cajero lo ve en Caja durante el día. Ocultárselo haría el conteo más confiable.
- **Devolver un pago con Yape o tarjeta:** el sistema no devuelve ese dinero. La pantalla avisa que se hace a mano.
- **Descuento manual:** hoy lo puede dar cualquiera que venda, porque el backend no tiene un permiso aparte.
- **Tolerancia:** cada empresa define la suya. El prototipo usa S/ 5.00 como ejemplo.

Sin diseñar: cambiar la talla de una venta ya cobrada, descuento por planilla, consumo del personal, venta en espera, anular un cobro, elegir entre varias cajas abiertas, venta sin caja obligatoria, leer códigos con la cámara, configurar cajas y mover el fondo guardado. "Imprimir" solo muestra un aviso.
