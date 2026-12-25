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
| Categorías y opciones | Crear subcategorías, y agregar, ordenar, renombrar o dejar de ofrecer tallas, colores y otras características |
| Cargar desde un archivo | Ingresar mercadería o crear productos con un CSV o pegando las filas de Excel |
| Ingresar por tabla | Escribir en una sola tabla cuánto llega de cada variante |
| Etiquetas | Elegir productos, cantidad y papel, ver cómo quedan e imprimir |
| Pérdidas | Ver qué se dañó, venció, faltó o se perdió en un traslado, entre dos fechas |
| Almacenes | Crear, cambiar y desactivar almacenes de cada sede |
| Cámara | Leer un código desde cualquier buscador, en una ventana encima |

Cargar, Etiquetas, Pérdidas, Categorías y Almacenes se abren con "Más" en Productos. La tabla se abre desde el producto con variantes.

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
- El almacenero crea productos sin costo ni precio, también por archivo. No se venden hasta que quien administra los complete. Aparecen primero en Precios, con quién los creó.
- Un producto puede tener hasta tres características: talla, color y una más, como manga o material. La tercera se elige de las que ya usa la empresa o se crea ahí mismo, y queda para los demás productos.
- Se crea un producto por cada combinación de lo que se marcó, con su propio stock y código. Antes de crear se dice cuántos serán.
- Las características no cambian mientras el producto tenga variantes. Solo se agregan más opciones, y las combinaciones que ya existen no se repiten.
- El precio se cambia a todas las variantes, a las que comparten una opción, como las de manga larga, o a una sola. Cambiarlo a todas no toca las que tienen precio propio.
- Una opción en uso no se elimina: se deja de ofrecer, y las variantes que ya existen siguen a la venta. Al renombrarla cambia el nombre de esas variantes, no su código.
- El orden de las opciones es el de las tablas y los formularios.
- Al crear variantes se pueden quitar las combinaciones que no se venden.
- Una categoría puede tener subcategorías. Al filtrar por la principal se ven también las de adentro. La subcategoría sin meta usa la de su categoría.
- La meta de ganancia se busca primero en el producto, después en su categoría y al final en la general. El sugerido se calcula sobre el costo promedio o el de la última compra. Es la misma regla que está en [Ajustes](../12-ajustes/DISENO.md).
- Un producto puede tener varios códigos de barras. Ninguno se repite en la empresa y se busca por cualquiera.
- Las cajas y los paquetes sirven para ingresar. El stock se cuenta siempre en la unidad del producto.
- La carga por archivo es todo o nada: si una línea está mal, se dice cuál y por qué, y no se carga ninguna. El máximo es 10 000 líneas.
- Cada sede tiene una sola tienda activa. No se puede quitar la tienda de una sede, ni desactivar o cambiar de sede un almacén con mercadería.
- Las pérdidas suman las bajas por daño o vencimiento, las de "otro" motivo, lo que faltó al contar y lo que no llegó en un traslado, al costo de ese día. No cuentan el uso del negocio, las devoluciones al proveedor ni lo revertido. Lo que sobra al contar no se resta.
- Una pérdida en un traslado aparece en las dos sedes. En "Todas las sedes" se suma una sola vez.
- La etiqueta lleva el primer código de barras del producto. Si no tiene, lleva su código interno, que el lector también reconoce.
- Con la cámara, en una lista se siguen leyendo códigos hasta tocar "Listo". Sin permiso de cámara, el código se escribe.
- En la tabla de ingreso, Enter y las flechas pasan de una casilla a otra, y cada lectura suma uno.
- Cada producto lleva hasta 5 fotos JPG, PNG o WebP de 2 MB como máximo. La primera es la principal.
- Los estantes también se mueven con las flechas del teclado.
- Sin animación, si la persona pidió menos movimiento.

| Rol | Alcance |
|---|---|
| Almacenero | Su sede. Crea productos sin costo ni precio. No ve precios de compra ni ganancias en las fichas, ni acomoda el plano. Maneja categorías, opciones, códigos y cajas. En Pérdidas ve cantidades, no dinero |
| Encargada de sede | Su sede. Ingresa, mueve, cuenta, pide y envía a otra sede. No cambia la ficha, no da de baja ni revierte, y tampoco ve costos ni ganancias. Ingresa por archivo o por tabla e imprime etiquetas. En Pérdidas ve cantidades, no dinero |
| Administrador | Todas las sedes, precios, metas, plano y almacenes |

## Por definir

Falta en el backend:

- **Costo visible:** quien puede ver el inventario recibe también el costo y la ganancia. La pantalla los oculta al almacenero, pero el sistema debería no enviarlos. También afecta al cajero, que necesita ese permiso para buscar productos.

- **Producto sin precio:** falta poder crearlo sin costo ni precio, impedir que se venda y listar los que esperan precio.
- **Precio por opción:** el cambio de varios precios acepta una lista de variantes, pero solo con un porcentaje o al sugerido. Para poner un precio fijo a "las de manga larga" hay que enviarlas una por una.
- **Pérdidas por fechas:** el sistema solo entrega las de traslados. Falta sumar las bajas y los faltantes de conteo, con su costo. La consulta de traslados devuelve el costo a quien solo puede ver el inventario.
- **Productos por archivo:** solo existe la carga de ingresos. Crear productos desde un archivo no está en la especificación.
- **Decimales con coma en el archivo:** el sistema separa por coma y por punto y coma a la vez, así que `ACE-01;7,5` se lee como cantidad 7 y costo 5, sin avisar. Debería usar un solo separador por archivo.
- **Pegar desde Excel:** las celdas llegan separadas por tabulaciones, que el sistema no acepta. La pantalla las convierte antes de enviar.
- **Tono del color:** las opciones guardan código y nombre, no el tono.
- **Solo algunas combinaciones:** el sistema crea todas las que se cruzan. La pantalla tendría que enviar una petición por combinación, y si una falla quedan a medias.
- **Desactivar almacenes y tiendas:** el sistema permite desactivar un almacén con mercadería y dejar una sede sin tienda. La pantalla lo impide, pero el sistema también debería.
- **Cambiar una caja o paquete:** solo se agregan y se quitan. Tampoco tienen código de barras propio, así que leer el de la caja no suma 12.
- **Producto por código exacto:** la búsqueda por código interno trae todos los parecidos. Para el lector conviene una que devuelva solo el exacto.

Necesita tu decisión:

- **Mover dentro de la sede:** el rol de ejemplo Encargado de sede no incluía ese permiso. Se agregó, porque sin él no podría llevar mercadería del depósito a la tienda.
- **Compras para la encargada:** no entra a Compras. Si un producto no está en ninguna sede, la pantalla le dice que Compras lo ve como sugerido.
- **Pedir a otra sede:** se propone solo si a la otra sede le queda más que el mínimo. Si no, se propone comprar.
- **Metas de ganancia:** los porcentajes son de ejemplo.
- **Costo del sugerido:** el prototipo empieza con el promedio, como dice la especificación. Con la última compra, el sugerido sube apenas sube el proveedor.
- **Quién cambia tallas, colores y categorías:** el almacenero puede, porque también crea productos.
- **Qué es una pérdida:** el uso del negocio no se cuenta. Si quieres verlo, sería una línea aparte.
- **Papel de las etiquetas:** hay hoja A4 de 24, hoja A4 de 65 y rollo de 50 × 25 mm. Falta saber qué impresora usas.

Ya decidido, el 25 de diciembre de 2026:

- **Quién crea productos:** el almacenero los crea sin costo ni precio, y quien administra los completa.
- **Cuánto reponer:** hasta el doble del mínimo.
- **Subcategorías:** dos niveles, aunque el sistema acepta más.

Las promociones, los cupones y las campañas están en [Promociones](../15-promociones/DISENO.md).

La cámara está simulada: los botones "Solo en el prototipo" eligen qué ve. Imprimir y bajar archivos sí funcionan.

Fuera de alcance, según las propuestas ya aprobadas de variantes y del visor de almacén:

- Comprar por tabla de tallas y colores. Aquí la tabla es solo para ingresar mercadería. Las compras están en [Compras](../06-compras/DISENO.md).
- Convertir productos sueltos en variantes de un modelo.
- Capacidad y ocupación de los estantes, e importar planos.
