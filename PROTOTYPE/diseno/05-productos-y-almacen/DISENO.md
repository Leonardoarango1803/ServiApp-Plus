# Productos y almacén

Prototipo navegable: abrir [index.html](index.html) en el navegador, o entrar desde [Inicio y menú](../01-inicio-y-menu/index.html) con Inventario, Almacenes, Precios o los accesos rápidos. El botón "Prototipo" no es parte del producto: cambia el rol y la hora, y muestra la vista de celular. Los datos vuelven al inicio al recargar la página.

## Idea

El almacén se ve como es: un plano en perspectiva con sus estantes, y cada repisa se llena según el stock que tiene. Buscar un producto ilumina el estante donde está. No hay referencia tuya para estos módulos, así que siguen el estilo de los diseños anteriores.

## Pantallas

| Pantalla | Qué se hace |
|---|---|
| Productos | Buscar por nombre o código, filtrar, crear productos e ingresar mercadería |
| Por reponer | Ver qué falta en la tienda y de dónde traerlo: del almacén, de otra sede o de compras |
| Ficha | Fotos, datos, dónde está, precio y movimientos de un producto |
| Producto con variantes | Ver el stock por talla y color, con una tabla por cada valor de la tercera característica si la hay, y agregar combinaciones |
| Precios | Ver qué gana menos que la meta, subirlo al sugerido, cambiar varios a la vez o programar un cambio |
| Almacén | Ver el plano, saber qué hay en cada estante, contar y acomodar |
| Traslados | Enviar a otra sede, recibir, pedir y atender pedidos |

En celular, el menú de abajo cambia a estas pantallas.

## Reglas

- No sale más mercadería de la que hay.
- Los movimientos no se editan ni se borran. Un ingreso, una salida o un ajuste se corrige con una reversión.
- Al contar, primero se escribe lo que se ve y después aparece la diferencia. Si no coincide, hay que decir por qué.
- Mover es dentro de la misma sede. Entre sedes se usa un traslado.
- Lo que va en camino no está disponible en ninguna sede hasta que se recibe.
- Si llega menos de lo enviado, se indica qué pasó con cada producto. Esa diferencia cuenta como pérdida, al costo.
- Un envío solo se anula mientras está en camino, y la mercadería vuelve al almacén de origen.
- El precio sugerido es el costo más la meta de ganancia, redondeado hacia arriba. La meta de la categoría reemplaza a la general.
- Un cambio de varios precios se muestra completo antes de aplicarlo.
- No puede haber dos cambios programados del mismo producto para el mismo día y la misma sede.
- Se avisa si el precio queda por debajo del costo, pero se permite guardar.
- Un producto puede tener hasta tres características: talla, color y una más, como manga o material. La tercera se elige de las que ya usa la empresa o se crea ahí mismo, y queda para los demás productos.
- Se crea un producto por cada combinación de lo que se marcó, con su propio stock y código. Antes de crear se dice cuántos serán.
- Las características no cambian mientras el producto tenga variantes. Solo se agregan más opciones, y las combinaciones que ya existen no se repiten.
- El precio se cambia a todas las variantes, a las que comparten una opción, como las de manga larga, o a una sola. Cambiarlo a todas no toca las que tienen precio propio.
- Cada producto lleva hasta 5 fotos JPG, PNG o WebP de 2 MB como máximo. La primera es la principal.
- Los estantes también se mueven con las flechas del teclado.
- Sin animación, si la persona pidió menos movimiento.

| Rol | Alcance |
|---|---|
| Almacenero | Su sede. No ve precios de compra ni ganancias en las fichas, ni acomoda el plano |
| Encargada de sede | Su sede. Ingresa, mueve, cuenta, pide y envía a otra sede. No cambia la ficha, no da de baja ni revierte, y tampoco ve costos ni ganancias |
| Administrador | Todas las sedes, precios, metas y plano |

## Por definir

Falta en el backend:

- **Costo visible:** quien puede ver el inventario recibe también el costo y la ganancia. La pantalla los oculta al almacenero, pero el sistema debería no enviarlos. También afecta al cajero, que necesita ese permiso para buscar productos.

- **Precio por opción:** el cambio de varios precios acepta una lista de variantes, pero solo con un porcentaje o al sugerido. Para poner un precio fijo a "las de manga larga" hay que enviarlas una por una.

Necesita tu decisión:

- **Mover dentro de la sede:** el rol de ejemplo Encargado de sede no incluía ese permiso. Se agregó, porque sin él no podría llevar mercadería del depósito a la tienda.
- **Compras para la encargada:** no entra a Compras. Si un producto no está en ninguna sede, la pantalla le dice que Compras lo ve como sugerido.
- **Quién crea productos:** el prototipo deja que el almacenero los cree con costo y precio de venta. La alternativa es que los cree sin precio y el administrador lo complete.
- **Cuánto reponer:** el prototipo propone llegar al doble del mínimo.
- **Pedir a otra sede:** se propone solo si a la otra sede le queda más que el mínimo. Si no, se propone comprar.
- **Metas de ganancia:** los porcentajes son de ejemplo.

Las promociones, los cupones y las campañas están en [Promociones](../15-promociones/DISENO.md).

Sin diseñar: agregar un color nuevo, ordenar o desactivar las opciones de una característica, crear un producto con solo algunas combinaciones, ingresar mercadería de todas las variantes en una sola tabla, compras, carga masiva por archivo, crear almacenes, subcategorías, varios códigos de barras por producto, crear presentaciones, meta de ganancia por producto, elegir si el sugerido usa el costo promedio o el de la última compra, imprimir etiquetas, leer códigos con la cámara y el reporte de pérdidas por fechas.
