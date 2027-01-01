# Design

## Context

- Ya existen las rutas de productos, modelos con variantes, atributos, categorías, fotos, ingresos, transferencias, ajustes, reversión, kárdex, stock por producto y matriz de stock.
- Ingresos, transferencias y ajustes aceptan `Idempotency-Key`. Crear un producto no, pero su código es único.
- El código interno no se puede cambiar. Guardar la ficha reemplaza todos sus datos, salvo el costo, el precio y los códigos de barras que no se envíen.
- El costo solo llega a quien tiene `INVENTARIO:COSTOS` o `INVENTARIO:PRECIOS`. En los movimientos solo cuenta el primero.
- `GET /almacenes` exige `ALMACENES:VER`. El stock de un producto sí trae los almacenes donde hay.
- La venta descuenta de la tienda, no de sus estantes (#84).

## Goals / Non-Goals

**Goals:** que una tienda cargue sus productos y su mercadería desde un celular o una computadora y pueda vender el mismo día, sin duplicar ingresos.

**Non-Goals:** igualar las catorce pantallas del prototipo; trabajar sin internet; cambiar reglas del backend.

## Decisions

### D1. Direcciones

`/inventario` abre Productos, `/inventario/productos/<id>` la ficha de un producto, `/inventario/modelos/<id>` la de uno con variantes, `/inventario/ingresar` el ingreso, `/inventario/pasar` el paso a la tienda y `/inventario/contar` el conteo. Las pestañas son Productos, Ingresar, Pasar y Contar, según los permisos. En el celular van en la barra de abajo.

La pantalla se descarga al abrirla, como las demás.

### D2. Lista con stock

La lista necesita, por cada tarjeta: nombre, código, foto principal, precio o "Sin precio", stock en la tienda y en toda la sede, y las variantes agrupadas en una sola. Los filtros son categoría, por reponer, esperan precio y ya no se venden.

El pedido a la sesión de backend es una ruta con `INVENTARIO:VER`, paginada, por sede, sin costos. Su forma exacta la propone esa sesión.

Descartado: pedir el stock y la foto de cada tarjeta por separado, y exigir al almacenero el permiso de vender.

### D3. Un ingreso no se registra dos veces

Es la misma regla de las ventas. Cada ingreso, paso o conteo lleva una clave propia, creada al confirmar y guardada en la pestaña por persona, empresa y sede. Tras un corte queda congelado, con "Comprobar", que repite el mismo pedido con la misma clave.

La parte común de Ventas se separa para usarla en los dos lados, sin cambiar cómo se comporta Vender.

Lo que espera respuesta se conserva aunque otra persona entre en la misma pestaña, y solo lo ve quien lo envió. Vale también para Ventas, donde antes se borraba.

Un conteo es distinto: repetirlo más tarde borraría las ventas hechas entre tanto. Al comprobarlo se relee el stock, y solo se repite si está como al comparar o como se contó. Si no, se pide contar otra vez, que es seguro aunque el primero se haya registrado.

Lo que se está ingresando también se guarda, para no perder una lista larga al recargar. El Enter del lector dentro de un campo no envía la lista.

### D4. Crear

Un producto pide nombre, código, unidad y categoría. El lector puede llenar el código de barras. Si el código ya existe, la pantalla ofrece abrir ese producto. Tras un corte al crear, buscar el código dice si quedó creado.

Con variantes se eligen hasta tres características y sus opciones, y se dice cuántas combinaciones serán antes de crear. El backend crea todas las que se cruzan en una solicitud. Por eso se piden solo las elegidas, agrupadas en los bloques más grandes posibles. Así nunca existe una combinación que no se vende. Si algo falla en el medio, faltan combinaciones y no sobran: la ficha dice cuántas y permite terminar. Lo que falta se anota en la pestaña; en otro equipo se completa con "Agregar combinaciones".

Descartado: crear todas y desactivar las quitadas, porque un corte las dejaría a la venta.

Al terminar, la pantalla ofrece ingresar la mercadería del producto nuevo, como inventario inicial.

### D5. Costo y precio

Con `INVENTARIO:PRECIOS`, la ficha permite ponerlos y avisa si el precio queda por debajo del costo. Sin el permiso, los campos no aparecen y no se envían: enviarlos haría que el backend rechace todo el cambio.

En un producto con variantes, el precio se pone para todas o para una sola. Cambiarlo para todas no toca las que tienen precio propio. Si la sede tiene su propio precio, la ficha muestra ese y dice cuál es el general.

### D6. Dos personas editan la misma ficha

Guardar reemplaza los datos, así que el último ganaría sin aviso. Antes de guardar, la pantalla vuelve a leer la ficha. Si cambió desde que se abrió, muestra qué cambió y pide revisar. Queda un instante mínimo que solo cerraría el backend.

### D7. En qué almacén

El ingreso va por defecto a la tienda, que es de donde se vende. Con `ALMACENES:VER` se puede elegir otro almacén de la sede. Sin ese permiso, la pantalla ofrece la tienda y los almacenes donde el producto ya está.

Este cambio no guarda en estantes. La ficha muestra lo que ya está en uno, y se puede pasar a la tienda. Si hay stock en un estante de la propia tienda, la ficha avisa que no se puede vender desde ahí.

### D8. Contar

Se elige el almacén y se escribe lo que se ve, sin mostrar antes cuánto dice el sistema. Al comparar se ve la diferencia. Si la hay, se pide el motivo.

El backend calcula la diferencia al guardar, no al comparar. Si entre tanto hubo una venta, el conteo la borraría. La pantalla vuelve a leer el stock antes de guardar, y si cambió pide contar de nuevo ese producto. Mientras compara, la lista no acepta lecturas.

### D9. Movimientos

La ficha muestra los últimos movimientos en palabras simples: "Ingresó", "Se vendió", "Se contó". El backend entrega quién lo hizo por su identificador, así que la pantalla dice "tú" u "otra persona". Revertir pide confirmar, y solo aparece en lo que se registró a mano. Los movimientos no traen el almacén por su nombre ni la sede: con `ALMACENES:VER` se filtran los de la sede, y sin ese permiso se muestran como "Movimientos en tus sedes". Una recepción de compra llega igual que un ingreso a mano por compra, así que puede ofrecer revertirse: el backend la rechaza y la pantalla dice por qué.

El backend acepta una sola reversión, así que repetir tras un corte no duplica.

### D10. Fotos

Se eligen del equipo o se toman con el celular. Una foto de celular suele pasar de 2 MB, que es el tope: la pantalla la reduce. Toda foto se vuelve a generar antes de enviarla, aunque sea pequeña, para quitar la ubicación que guarda la cámara.

## Risks / Trade-offs

- [La lista espera a la ruta nueva] → lo demás se programa mientras tanto. Si se atrasa, no se sube una lista sin stock.
- [Cantidad sin tope en el backend (#80)] → la pantalla pide confirmar cantidades de más de 10 000.
- [Un producto sin precio no se puede vender] → aparece primero en "Esperan precio" y se dice al crearlo.
- [Mover código de Ventas a una parte común puede romper el cobro] → se corren todas sus pruebas, sin cambiarlas.

## Migration Plan

Sin migración de datos. Primero la ruta del backend, después las pantallas.

## Open Questions

- El ingreso con costo lo puede anotar el almacenero aunque no vea los costos. Así lo decide la spec actual, y la pantalla le mostrará el campo como opcional.
