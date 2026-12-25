# Simuladores

Prototipo navegable: abrir [index.html](index.html) en el navegador, o entrar desde [Inicio y menú](../01-inicio-y-menu/index.html) con Reportes > Simuladores. El botón "Prototipo" no es parte del producto: cambia el rol, la forma de registrar las ventas y la hora, y muestra la vista de celular. Los datos son de ejemplo y vuelven al inicio al recargar la página.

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

En una simulación que ya empezó, la balanza compara lo que esperabas con lo que ganaste.

## Contraste con lo ya decidido

| Decidido antes | En el diseño |
|---|---|
| El aumento de ventas lo indica la persona o se aprende del historial | "Lo calculo yo" o "Que lo aprenda de promociones pasadas". Si lo aprende, dice de cuáles, y el control queda fijo |
| Sin historial suficiente se usa el aumento indicado | Lo avisa y deja mover el control |
| Se usan 28 días de ventas que terminan ayer, y se puede cambiar de 7 a 365 | En "Cómo se calcula". La pantalla dice siempre qué fechas usó |
| El descuento se aplica a cada compra pasada | Un lleva 3 y paga 2 casi no cambia nada si pocos llevan de a 3, y la pantalla lo dice |
| Si no queda ganancia por unidad, no hay empate | "Ninguna venta extra lo compensa" |
| Un límite de unidades puede agotarse antes | Dice en qué fecha |
| El resultado guardado no se recalcula | Se avisa al guardar |
| Una simulación crea una sola promoción | Después el botón desaparece |
| Una simulación de precio o de campaña no crea promociones | No ofrece el botón |
| Antes de empezar no se puede comparar | Dice desde qué día se podrá |
| Un reporte del total del día no tiene productos | Explica que hacen falta ventas con sus productos |

La ganancia por producto está en [Reportes](../10-reportes/DISENO.md), aunque la entrega este módulo.

## Quién ve qué

| Permiso | Qué puede hacer |
|---|---|
| `SIMULADORES:VER` | Ver las guardadas, compararlas y descargarlas |
| `SIMULADORES:SIMULAR` | Además, simular, guardar, eliminar y cambiar cómo se calcula |
| `PRECIOS:PROMOCIONES` | Además, crear la promoción desde una simulación |

El módulo viene en los planes de prueba y Profesional. Sin él, no aparece en el menú.

## Reglas

- La ganancia es la venta menos el costo de los productos. No incluye gastos fijos.
- El aumento de una promoción va de −100 a 1000 %. El control llega a 200 %; más allá se escribe.
- El cambio de precio se prueba con las ventas de los mismos días usados como base.
- Lo esperado de una promoción en curso cuenta solo los días que ya pasaron.
- Eliminar una simulación no toca su promoción.
- Sin animación, si la persona pidió menos movimiento.

## Falta en el backend

- **Empate de varios precios a la vez:** el servidor da cuánto pueden cambiar las ventas producto por producto, no para el total. Por eso la marca del empate aparece solo al probar un producto.
- **Empate de una campaña:** tampoco lo entrega. La pantalla no muestra la marca.

## Sin diseñar

- Elegir las fechas exactas de las ventas usadas, que el servidor acepta.
- Las promociones por horario y los modelos con tallas o colores.
- La gestión de promociones, cupones y campañas, que falta en [Productos y almacén](../05-productos-y-almacen/DISENO.md). La campaña del ejemplo ya está registrada.
- La descarga en Excel. El prototipo descarga solo CSV.
- Los productos sin costo registrado, que salen sin ganancia. En el ejemplo todos lo tienen.
