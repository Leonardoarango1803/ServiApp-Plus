# Simuladores

Prototipo navegable: abrir [index.html](index.html) en el navegador, o entrar desde [Inicio y menú](../01-inicio-y-menu/index.html) con Reportes > Simuladores. El botón "Prototipo" no es parte del producto: cambia el rol, la forma de registrar las ventas, si falta el costo de un producto y la hora, y muestra la vista de celular. Los datos son de ejemplo y vuelven al inicio al recargar la página.

## Idea

Una balanza de mercado. En un plato está lo que ganas hoy y en el otro lo que ganarías con el cambio, los dos con sus monedas. Se inclina al momento mientras se mueve el control de ventas, así que se ve cuánto más hay que vender para que valga la pena. Una marca en el control señala el empate.

El título dice el resultado en una frase: "Ganarías S/ 448.18 menos".

## Pantallas

| Pantalla | Qué se hace |
|---|---|
| Promoción | Probar un descuento, un lleva y paga, un precio por cantidad o un precio de oferta |
| Precio | Probar un precio nuevo o un porcentaje, y ver cuánto valdría lo que hay guardado |
| Campaña | Probar juntas todas las promociones de una campaña |
| Guardadas | Volver a una simulación, crear su promoción y comparar lo esperado con lo que pasó |

Un producto con tallas y colores se elige una sola vez, entero o solo algunas de sus tallas. Si se prueba solo, el detalle va talla por talla. Junto a otros productos ocupa una fila que se abre.

Una promoción puede valer solo unas horas. Unas barras muestran cuánto se vende en cada hora y se arrastra sobre ellas para elegir el horario, o se escribe. También ofrece probar las tres horas seguidas con menos ventas.

«Cambiar fechas» elige qué ventas se usan: los últimos días de siempre, un mes completo o dos fechas. Avisa si son menos de 7 días o si incluyen hoy, que todavía no termina.

Al probar un precio en un producto con tallas se puede escribir uno distinto para cada una. El título y la marca del empate son del producto entero, y la tabla muestra talla por talla.

En una campaña, una promoción con horario descuenta solo lo que se vende en esas horas. El resto del día sigue igual que hoy.

Un producto sin costo registrado muestra unidades y descuento, pero en ganancia y empate dice "No se sabe". Desde ahí se abre el producto. Si es el único que se prueba, la balanza queda vacía.

Una simulación y su comparación se descargan en Excel o en CSV. El Excel del prototipo es un archivo de verdad.

En una simulación que ya empezó, la balanza compara lo que esperabas con lo que ganaste.

## Contraste con lo ya decidido

| Decidido antes | En el diseño |
|---|---|
| El aumento de ventas lo indica la persona o se aprende del historial | "Lo calculo yo" o "Que lo aprenda de promociones pasadas". Si lo aprende, dice de cuáles, y el control queda fijo |
| Sin historial suficiente se usa el aumento indicado | Lo avisa y deja mover el control |
| Se usan 28 días de ventas que terminan ayer, y se puede cambiar de 7 a 365 | En "Cómo se calcula" para todas, o en «Cambiar fechas» solo para la que se prueba. La pantalla dice siempre qué fechas usó |
| El descuento se aplica a cada compra pasada | Un lleva 3 y paga 2 casi no cambia nada si pocos llevan de a 3, y la pantalla lo dice |
| Si no queda ganancia por unidad, no hay empate | "Ninguna venta extra lo compensa" |
| Un límite de unidades puede agotarse antes | Dice en qué fecha |
| Fuera de su horario una promoción no rige, y la hora final no entra | La balanza compara solo las ventas de esas horas |
| El resultado guardado no se recalcula | Se avisa al guardar |
| Una simulación crea una sola promoción | Después el botón desaparece |
| Una simulación de precio o de campaña no crea promociones | No ofrece el botón |
| Antes de empezar no se puede comparar | Dice desde qué día se podrá |
| Una promoción de un producto con tallas alcanza también a las que se agreguen después | Al elegirlo entero vale para todas. Si se quita alguna, vale solo para las marcadas |
| Las fechas usadas no pueden terminar en el futuro ni pasar de un año | Lo explica al elegirlas |
| Un producto sin costo sale marcado y sin ganancia | "Sin costo registrado" y "No se sabe". No suma en la ganancia del total |
| Se descarga en Excel o CSV, con una fila por producto y una de totales | Se elige al descargar, también quien solo puede ver |
| Un reporte del total del día no tiene productos | Explica que hacen falta ventas con sus productos |

Las promociones, los cupones y las campañas se manejan en [Promociones](../15-promociones/DISENO.md). La ganancia por producto está en [Reportes](../10-reportes/DISENO.md), aunque la entrega este módulo.

## Quién ve qué

| Permiso | Qué puede hacer |
|---|---|
| `SIMULADORES:VER` | Ver las guardadas, compararlas y descargarlas |
| `SIMULADORES:SIMULAR` | Además, simular, guardar, eliminar y cambiar cómo se calcula |
| `PRECIOS:PROMOCIONES` | Además, crear la promoción desde una simulación |

El módulo viene en los planes de prueba y Profesional. Sin él, no aparece en el menú.

## Reglas

- La ganancia es la venta menos el costo de los productos. No incluye gastos fijos.
- El aumento de ventas se aplica por igual a todas las tallas. Una talla sin ventas en esos días lo dice y no suma.
- El empate de un producto con tallas supone que todas cambian sus ventas en la misma proporción. En una promoción, igual.
- Con un precio por talla hay que cambiar al menos uno, y ninguno puede quedar vacío.
- En una campaña, el aumento de ventas se aplica solo donde hay oferta. Si a esas horas se vendieron menos de 10 unidades, avisa que es solo una idea.
- Con horario, se puede indicar cuántos clientes de otras horas esperarían la oferta. Compran lo mismo, pero con descuento: eso sube el empate y gasta el límite de unidades. Empieza en 0 %.
- Si en ese horario se vendieron menos de 10 unidades en los días usados, avisa que el resultado es solo una idea.
- Si el aumento se aprendió de una promoción que valió todo el día, lo dice.
- El aumento de una promoción va de −100 a 1000 %. El control llega a 200 %; más allá se escribe.
- El cambio de precio se prueba con las ventas de los mismos días usados como base.
- Lo esperado de una promoción en curso cuenta solo los días que ya pasaron.
- Al comparar, si parte de lo vendido de un producto, un canal o una promoción salió sin costo, su ganancia real no se sabe, y la del total tampoco. Lo esperado se sigue viendo.
- Si la promoción agota su límite de unidades, la ganancia de cada canal suma solo los productos con costo, igual que el total.
- Eliminar una simulación no toca su promoción.
- Sin animación, si la persona pidió menos movimiento.

## Falta en el backend

- **Empate de varios precios a la vez:** el servidor da cuánto pueden cambiar las ventas producto por producto, no para el total. Por eso la marca del empate aparece solo al probar un producto.
- **Probar un precio nuevo para un producto con tallas:** el servidor lo acepta en promociones, pero para un precio pide talla por talla. Un precio distinto para cada una necesita hoy una simulación por talla. Falta aceptar una lista de productos con su precio.
- **El horario en la simulación:** el servidor lo acepta, pero calcula con las ventas de todo el día. El resultado sale mucho más grande de lo real. Debe usar solo las ventas de esas horas, también en una campaña, al aprender del historial y al comparar.
- **Ventas por hora de los productos elegidos:** hacen falta para dibujar las barras.
- **Clientes de otras horas que esperarían la oferta:** no existe ese dato en la simulación.
- **Resultado agrupado:** el servidor devuelve cada talla como un producto aparte, sin decir de cuál es. Hace falta para juntarlas en una fila.
- **Empate de una campaña:** tampoco lo entrega. La pantalla no muestra la marca.

## Decisiones del dueño

- **Fechas elegidas:** valen solo para lo que se está probando, también al pasar de Promoción a Precio o Campaña. No cambian los días de siempre.
- **Un producto sin costo:** la ganancia del total suma solo los productos con costo y la pantalla dice cuál falta. La alternativa es no mostrar ningún total.
- **Precio por talla:** se escribe uno por cada combinación, como «M Azul» y «M Rojo», porque el catálogo permite precios distintos por color. La alternativa es uno por talla, igual para todos sus colores.

## Sin diseñar

No queda nada pendiente. Fuera de alcance, por la propuesta de ventas por hora: promedios por día de la semana. Por la de promociones por canal: precios por canal fuera de una promoción.
