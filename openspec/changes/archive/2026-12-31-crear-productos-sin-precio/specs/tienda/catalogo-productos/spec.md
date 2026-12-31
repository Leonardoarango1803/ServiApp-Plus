## ADDED Requirements

### Requirement: Productos sin precio
Un producto creado sin precio SHALL quedar sin precio, distinto de un precio 0, y la ficha MUST indicarlo. Deja de estarlo al fijarle cualquier precio, incluido 0, desde la ficha o desde Precios. Un producto con precio MUST NOT volver a quedar sin él. Un producto sin precio se puede comprar, ingresar, contar y trasladar.

#### Scenario: Producto creado en el almacén
- **WHEN** un usuario con INVENTARIO:EDITAR crea el producto "GORRA-01" sin costo ni precio e ingresa 10 unidades
- **THEN** el producto queda activo, sin precio y con 10 en stock

#### Scenario: Se completa
- **WHEN** quien administra le pone costo 12.00 y precio 25.00
- **THEN** el producto deja de estar sin precio y se puede vender

#### Scenario: Producto que se regala
- **WHEN** quien administra crea el producto "Bolsa de regalo" con precio 0
- **THEN** el producto tiene precio 0 y no figura entre los que esperan precio

### Requirement: Permiso para poner costo y precio
Poner o cambiar el costo o el precio en la ficha de un producto, en la de un modelo o en el precio propio de una variante MUST exigir el permiso INVENTARIO:PRECIOS, además de INVENTARIO:EDITAR. Sin él, una solicitud que incluya cualquiera de los dos MUST rechazarse con acceso denegado, sin guardar nada.

#### Scenario: Almacenero envía un precio
- **WHEN** un usuario con INVENTARIO:EDITAR y sin INVENTARIO:PRECIOS crea un producto con precio 25.00
- **THEN** el sistema responde 403 y el producto no se crea

#### Scenario: Almacenero edita la ficha
- **WHEN** ese usuario cambia la descripción y el stock mínimo de un producto con precio 25.00, sin enviar costo ni precio
- **THEN** los cambios se guardan y el precio sigue en 25.00

### Requirement: Lista de productos que esperan precio
Un usuario con INVENTARIO:VER SHALL poder filtrar los productos sin precio, con quién los creó y cuándo.

#### Scenario: Pendientes del día
- **WHEN** Luis creó 2 productos sin precio y quien administra pide los que esperan precio
- **THEN** la lista muestra esos 2 productos, creados por Luis, con su fecha

### Requirement: Modelos y variantes sin precio
Las variantes de un modelo sin precio SHALL generarse sin precio. Al poner precio al modelo, MUST tomarlo todas las que no tienen precio propio. Al ponerle costo, MUST tomarlo las que no tienen costo. Quitar el precio propio de una variante cuyo modelo no tiene precio MUST rechazarse con 422 `MODELO_SIN_PRECIO`.

#### Scenario: Completar el modelo
- **WHEN** un modelo sin costo ni precio tiene 6 variantes, una de ellas con costo 24.00 por una compra, y se le pone costo 22.00 y precio 40.00
- **THEN** las 6 variantes quedan a 40.00, 5 con costo 22.00 y la otra con 24.00

#### Scenario: Variante con precio propio
- **WHEN** se pone precio propio 45.00 a la variante XXL de un modelo sin precio
- **THEN** la XXL se puede vender y las demás siguen sin precio

### Requirement: Productos anteriores con precio cero
Al actualizar una empresa, un producto con precio 0 que nunca se vendió MUST quedar sin precio. Uno que ya se vendió MUST conservar el precio 0. Un modelo con precio 0 queda sin precio si ninguna de sus variantes se vendió.

#### Scenario: Producto olvidado
- **WHEN** se actualiza una empresa con un producto en 0 que nunca se vendió
- **THEN** el producto figura entre los que esperan precio

#### Scenario: Producto que se vende con precio escrito
- **WHEN** se actualiza una empresa con un producto en 0 que tiene ventas
- **THEN** el producto conserva el precio 0 y se sigue vendiendo

## MODIFIED Requirements

### Requirement: Gestión de productos
El sistema SHALL permitir crear, consultar, editar y desactivar productos con código interno único por empresa, nombre, descripción, categoría, unidad de medida, costo, precio base de venta, stock mínimo y estado activo. El costo y el precio son opcionales. Al editar, un costo o un precio que no se envía MUST conservar su valor.

#### Scenario: Alta de producto
- **WHEN** se crea el producto con código "MART-01", nombre "Martillo 16 oz", unidad UNIDAD, costo 18.00 y precio 25.00
- **THEN** el producto queda disponible en el catálogo de la empresa

#### Scenario: Código duplicado
- **WHEN** se crea un producto con un código interno que ya existe en la empresa
- **THEN** el sistema rechaza la operación con un error de conflicto

#### Scenario: Desactivación con historial
- **WHEN** se desactiva un producto que tiene movimientos registrados
- **THEN** el producto deja de aparecer para nuevas ventas e ingresos pero su historial se conserva

#### Scenario: Edición sin enviar el precio
- **WHEN** se cambia el nombre de "MART-01", con costo 18.00 y precio 25.00, sin enviar costo ni precio
- **THEN** cambia el nombre, y el costo y el precio siguen en 18.00 y 25.00

### Requirement: Modelos de producto
Un usuario con INVENTARIO:EDITAR SHALL crear un modelo con código único, nombre, descripción, categoría, unidad, precio y costo de referencia opcionales, y de 1 a 3 atributos de variante. Los atributos de un modelo MUST NOT cambiar mientras tenga variantes. Un modelo desactivado MUST desactivar sus variantes.

#### Scenario: Modelo con talla y color
- **WHEN** se crea el modelo "POLO-BAS" "Polo básico" de la categoría "Polos" a 40.00, con costo 22.00 y los atributos TALLA y COLOR
- **THEN** el modelo queda creado sin variantes
