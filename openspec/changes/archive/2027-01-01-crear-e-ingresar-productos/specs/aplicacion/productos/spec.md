# aplicacion/productos Specification

## Purpose
Permite que una tienda arme su catálogo desde un celular o una computadora: crear productos, ordenarlos, mostrarlos con fotos y ponerles precio.

## ADDED Requirements

### Requirement: Encontrar un producto
La aplicación SHALL buscar productos por nombre, código o código de barras, y filtrarlos por categoría, por reponer, sin precio y los que ya no se venden. Cada uno MUST mostrar cuánto hay en la tienda y en la sede que se ve en la pantalla. Un producto con variantes MUST aparecer una sola vez.

#### Scenario: Con el lector
- **WHEN** se lee el código de barras de un producto
- **THEN** se abre su ficha

#### Scenario: Polo con seis variantes
- **WHEN** se busca "polo" y hay un modelo con seis variantes
- **THEN** aparece una tarjeta, con el stock sumado de las seis

#### Scenario: Esperan precio
- **WHEN** quien administra abre "Esperan precio"
- **THEN** ve los productos sin precio, con quién los creó y cuándo

### Requirement: Crear un producto
Una persona con `INVENTARIO:EDITAR` SHALL poder crear un producto. Los campos de costo y precio MUST aparecer solo a quien tiene `INVENTARIO:PRECIOS`. Si el código ya existe, la aplicación MUST decirlo, conservar lo escrito y ofrecer abrir ese producto.

#### Scenario: Almacenero
- **WHEN** el almacenero crea "Gorra negra"
- **THEN** no ve costo ni precio, y la ficha dice que el producto espera precio y todavía no se vende

#### Scenario: Se corta al crear
- **WHEN** se pierde la respuesta al crear el producto "GOR-01"
- **THEN** la aplicación busca ese código: si ya existe abre su ficha, y si no permite enviarlo otra vez

### Requirement: Crear un producto con variantes
La aplicación SHALL permitir hasta tres características, decir cuántas combinaciones se crearán antes de hacerlo y quitar las que no se venden. Las quitadas MUST NOT poder venderse. Si la creación queda a medias, la ficha MUST decirlo y permitir terminarla.

#### Scenario: Cinco de seis
- **WHEN** se eligen las tallas S, M y L y los colores negro y blanco, y se quita la L blanca
- **THEN** la aplicación dice que serán 5, y quedan 5 variantes a la venta

#### Scenario: Color nuevo
- **WHEN** falta el color lila
- **THEN** se agrega ahí mismo, sin perder lo escrito

### Requirement: Poner precio
Con `INVENTARIO:PRECIOS`, la aplicación SHALL permitir poner costo y precio desde la ficha, a todas las variantes o a una. MUST avisar si el precio queda por debajo del costo, sin impedirlo. El costo y la ganancia MUST mostrarse solo si el backend los entrega.

#### Scenario: Se completa un producto
- **WHEN** quien administra pone precio 25.00 a un producto que lo esperaba
- **THEN** deja de estar en "Esperan precio" y se puede vender

#### Scenario: Variante con precio propio
- **WHEN** la talla XL tiene precio propio de 45.00 y se cambia el precio de todas a 42.00
- **THEN** la XL sigue en 45.00, y la aplicación lo dice antes de guardar

### Requirement: Editar sin pisar a otra persona
Antes de guardar, la aplicación MUST comprobar si la ficha cambió desde que se abrió. Si cambió, MUST mostrar qué cambió y no guardar hasta que la persona lo revise.

#### Scenario: Dos personas
- **WHEN** Ana cambia la categoría mientras Luis edita la descripción, y Luis guarda después
- **THEN** Luis ve el cambio de Ana antes de guardar, y no se pierde

### Requirement: Fotos
La aplicación SHALL permitir hasta cinco fotos por producto, elegir la principal y quitarlas. Una foto que pase del tamaño permitido MUST reducirse antes de enviarla, y MUST NOT llevar la ubicación donde se tomó.

#### Scenario: Foto del celular
- **WHEN** se toma una foto de 6 MB con el celular
- **THEN** se reduce, se sube y se ve en la ficha

### Requirement: Dejar de vender
La aplicación SHALL permitir dejar de vender un producto y volver a venderlo, sin borrar su historia. Si todavía hay stock, MUST decir cuánto antes de confirmar. Al volver a vender un producto con variantes, MUST permitir elegir cuáles vuelven.

#### Scenario: Con mercadería
- **WHEN** se deja de vender un producto con 8 unidades
- **THEN** la aplicación avisa que quedan 8 y pide confirmar
