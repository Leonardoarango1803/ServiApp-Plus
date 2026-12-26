# tienda/catalogo-productos Specification

## Purpose
Mantiene el catálogo de productos que la empresa compra, almacena y vende, con la información de identificación, clasificación, unidad, costo y precio base que usan inventario, almacenes y ventas.

## Requirements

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

### Requirement: Códigos de barras
Un producto SHALL poder tener uno o más códigos de barras, únicos dentro de la empresa, y el sistema SHALL permitir buscar un producto por cualquiera de ellos.

#### Scenario: Búsqueda por código de barras
- **WHEN** se busca el código de barras 7751234567890 asociado a un producto
- **THEN** el sistema devuelve ese producto

### Requirement: Categorías jerárquicas
El sistema SHALL permitir organizar productos en categorías con subcategorías.

#### Scenario: Filtro por categoría padre
- **WHEN** se listan productos de la categoría "Herramientas" que tiene la subcategoría "Manuales"
- **THEN** el resultado incluye los productos de "Herramientas" y de "Manuales"

### Requirement: Unidades y presentaciones
Un producto SHALL tener una unidad base y opcionalmente presentaciones con factor de conversión (por ejemplo caja de 12 unidades), y las cantidades de inventario MUST registrarse en la unidad base.

#### Scenario: Ingreso por presentación
- **WHEN** se registra el ingreso de 2 cajas de un producto cuya caja equivale a 12 unidades
- **THEN** el stock aumenta en 24 unidades base

### Requirement: Margen sobre costo
El sistema SHALL calcular el margen de cada producto a partir de su costo y precio base. SHALL mostrarlo, y advertir cuando el precio base es menor que el costo, a quien puede ver el costo en la ficha.

#### Scenario: Precio por debajo del costo
- **WHEN** quien administra guarda un producto con costo 18.00 y precio base 15.00
- **THEN** el producto se guarda y la respuesta incluye una advertencia de margen negativo

#### Scenario: Advertencia para quien no ve costos
- **WHEN** un usuario con INVENTARIO:VER, sin INVENTARIO:COSTOS ni INVENTARIO:PRECIOS, consulta ese producto
- **THEN** recibe el precio 15.00, sin advertencia

### Requirement: Búsqueda y paginación
El sistema SHALL permitir buscar productos por texto en código o nombre, filtrar por categoría y estado, y devolver resultados paginados.

#### Scenario: Búsqueda parcial
- **WHEN** se busca "martil"
- **THEN** el resultado incluye "Martillo 16 oz" y la respuesta indica el total de coincidencias

### Requirement: Fotos de productos
Un usuario con `INVENTARIO:EDITAR` SHALL subir fotos a un producto. Cada producto puede tener hasta 5 fotos, en JPEG, PNG o WebP, de hasta 2 MB y con lados de 200 a 4000 píxeles.

El tipo MUST verificarse por el contenido del archivo y no por su nombre o extensión. Un archivo que no cumple MUST rechazarse con 400 en el campo `archivo`. Una sexta foto MUST rechazarse con 422 `LIMITE_FOTOS`.

El usuario puede ordenar las fotos y eliminarlas. La primera es la principal.

#### Scenario: Subir una foto
- **WHEN** se sube una foto JPEG de 800×800 y 300 KB al producto "MART-01", que no tenía fotos
- **THEN** la foto queda como principal del producto

#### Scenario: Archivo disfrazado
- **WHEN** se sube un archivo "foto.jpg" cuyo contenido es un PDF
- **THEN** el sistema responde 400 en el campo `archivo`

#### Scenario: Sexta foto
- **WHEN** un producto ya tiene 5 fotos y se sube otra
- **THEN** el sistema responde 422 `LIMITE_FOTOS`

### Requirement: Acceso a las fotos de productos
Un usuario con `INVENTARIO:VER` SHALL ver las fotos de cualquier producto de su empresa. La tienda web pública solo muestra las fotos de los productos publicados. Las fotos de una empresa MUST NOT ser accesibles desde otra.

#### Scenario: Foto de un producto no publicado
- **WHEN** un visitante pide en la tienda pública la foto de un producto que no está publicado
- **THEN** el sistema responde 404

### Requirement: Atributos de variantes
Un usuario con INVENTARIO:EDITAR SHALL gestionar los atributos de variantes de la empresa, como TALLA o COLOR. Cada atributo tiene un código, un nombre y valores ordenados, cada uno con código, nombre y estado activo. El código de un atributo y el de un valor dentro de su atributo MUST ser únicos. Un valor en uso MUST NOT eliminarse, solo desactivarse. La empresa nueva SHALL empezar con TALLA (XS, S, M, L, XL, XXL) y COLOR (colores comunes).

#### Scenario: Agregar una talla numérica
- **WHEN** se agrega al atributo TALLA el valor "38" después de "XXL"
- **THEN** el valor queda disponible para los modelos, en ese orden

#### Scenario: Valor en uso
- **WHEN** se intenta eliminar el color "Negro", que usa una variante
- **THEN** el sistema responde 409 y ofrece desactivarlo

### Requirement: Modelos de producto
Un usuario con INVENTARIO:EDITAR SHALL crear un modelo con código único, nombre, descripción, categoría, unidad, precio y costo de referencia opcionales, y de 1 a 3 atributos de variante. Los atributos de un modelo MUST NOT cambiar mientras tenga variantes. Un modelo desactivado MUST desactivar sus variantes.

#### Scenario: Modelo con talla y color
- **WHEN** se crea el modelo "POLO-BAS" "Polo básico" de la categoría "Polos" a 40.00, con costo 22.00 y los atributos TALLA y COLOR
- **THEN** el modelo queda creado sin variantes

### Requirement: Generación de variantes
El usuario SHALL elegir los valores de cada atributo del modelo, y el sistema SHALL crear un producto por cada combinación que todavía no exista. El código sugerido es el del modelo seguido de los códigos de los valores, por ejemplo `POLO-BAS-M-NEG`. El nombre es el del modelo seguido de los nombres de los valores. El precio y el costo son los del modelo. Un código que ya exista MUST informarse por combinación sin crear esa variante, y el resto de las combinaciones se crea igual.

#### Scenario: Seis variantes
- **WHEN** se generan las variantes del modelo "POLO-BAS" con las tallas S, M y L y los colores Negro y Blanco
- **THEN** se crean 6 productos, entre ellos `POLO-BAS-M-NEG` "Polo básico M Negro" a 40.00

#### Scenario: Agregar una talla después
- **WHEN** el modelo ya tiene sus 6 variantes y se generan de nuevo con la talla XL agregada
- **THEN** se crean solo las 2 combinaciones nuevas de XL

### Requirement: Variantes como productos
Cada variante SHALL ser un producto con todas sus capacidades: código, códigos de barras, presentaciones, costo, stock, kárdex, ventas y compras. Su categoría, unidad y descripción MUST ser las del modelo, y cambian cuando cambia el modelo. Su precio MUST ser el del modelo mientras no tenga un precio propio. Si lo tiene, cambiar el precio del modelo no lo toca. Dos variantes de un modelo MUST NOT tener la misma combinación de valores.

#### Scenario: Precio propio de la talla grande
- **WHEN** la variante XXL tiene precio propio 45.00 y el precio del modelo sube de 40.00 a 42.00
- **THEN** las demás variantes pasan a 42.00 y la XXL sigue en 45.00

#### Scenario: Venta de una variante
- **WHEN** se vende un "Polo básico M Negro" en el mostrador
- **THEN** baja el stock de esa variante y no el de las demás

### Requirement: Búsqueda de variantes
La búsqueda de productos SHALL encontrar una variante por el nombre o código de su modelo junto con los nombres de sus valores, en cualquier orden y sin distinguir tildes ni mayúsculas. SHALL filtrar por modelo. Cada resultado MUST indicar su modelo y sus atributos.

#### Scenario: Búsqueda por modelo y atributos
- **WHEN** se busca "polo basico negro m"
- **THEN** el resultado incluye "Polo básico M Negro" con su modelo y sus atributos TALLA M y COLOR Negro

### Requirement: Afectación al IGV del producto
Cada producto SHALL tener su afectación al IGV: `GRAVADO`, `EXONERADO` o `INAFECTO`. Un producto nuevo es `GRAVADO` si no se indica otra, y los productos existentes MUST quedar `GRAVADO`. Las variantes de un modelo SHALL heredar la afectación del modelo, salvo que se cambie en la variante. El precio de venta del producto incluye el IGV cuando es gravado. Cambiar la afectación MUST NOT cambiar los comprobantes ya emitidos.

#### Scenario: Arroz exonerado
- **WHEN** se crea el producto "Arroz extra 1 kg" con afectación `EXONERADO` y precio 4.20
- **THEN** sus comprobantes lo muestran como operación exonerada de 4.20, sin IGV

#### Scenario: Productos existentes
- **WHEN** se migra una empresa que ya tenía productos
- **THEN** todos sus productos quedan `GRAVADO`

### Requirement: Código SUNAT de las unidades
Cada unidad de medida de la empresa SHALL tener su código de unidad de SUNAT (catálogo 03), por ejemplo `NIU` para unidades de bienes, `ZZ` para servicios, `KGM` para kilogramos o `LTR` para litros. Las unidades existentes MUST quedar con `NIU`, salvo las que se reconocen por su código o nombre, que toman el código que les corresponde. Un comprobante SHALL usar el código de la unidad de cada línea.

#### Scenario: Venta por kilos
- **WHEN** se vende 1.5 de un producto cuya unidad es "Kilogramo" con código `KGM`
- **THEN** la línea del comprobante lleva la cantidad 1.5 con la unidad `KGM`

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

### Requirement: Costo reservado en la ficha
El costo y el margen de un producto, y el costo de un modelo, SHALL entregarse solo a quien tiene INVENTARIO:COSTOS o INVENTARIO:PRECIOS. A los demás MUST NOT llegarles esos datos, ni en cero ni vacíos, en ninguna respuesta que traiga un producto o un modelo: búsqueda, ficha, alta, edición, cambio de estado y variantes. El precio y los demás datos no cambian.

#### Scenario: Cajero busca un producto
- **WHEN** el cajero, con INVENTARIO:VER y sin los otros dos permisos, busca "MART-01", con costo 18.00 y precio 25.00
- **THEN** recibe el código, el nombre y el precio 25.00, sin costo ni margen

#### Scenario: Variantes de un modelo
- **WHEN** el cajero consulta el modelo "POLO-BAS", con costo 22.00 y 6 variantes
- **THEN** ni el modelo ni sus variantes traen el costo ni el margen

#### Scenario: Almacenero edita la descripción
- **WHEN** el almacenero, con INVENTARIO:EDITAR y sin los otros dos permisos, cambia la descripción de "MART-01"
- **THEN** la respuesta no trae el costo ni el margen, y el producto conserva su costo 18.00

#### Scenario: Quien pone precios
- **WHEN** un usuario con INVENTARIO:VER e INVENTARIO:PRECIOS, sin INVENTARIO:COSTOS, consulta "MART-01"
- **THEN** recibe el costo 18.00 y el margen 7.00

### Requirement: Categorías y fotos para quien vende
Un usuario con VENTAS:CREAR SHALL consultar las categorías y las fotos de los productos aunque no tenga INVENTARIO:VER. Crear, editar u ordenar cualquiera de las dos MUST seguir pidiendo INVENTARIO:EDITAR.

#### Scenario: Cajero filtra por categoría
- **WHEN** un usuario con VENTAS:CREAR, sin INVENTARIO:VER, pide las categorías y la foto de un producto
- **THEN** recibe las dos

#### Scenario: Cajero consulta el kárdex
- **WHEN** ese mismo usuario pide la ficha o el kárdex de un producto
- **THEN** el sistema responde 403 PERMISO_DENEGADO

### Requirement: Tope de fotos con subidas a la vez
El tope de 5 fotos por producto SHALL cumplirse también cuando se suben varias fotos al mismo tiempo: cada subida espera a la anterior del mismo producto antes de contar.

#### Scenario: Dos subidas a la vez con 4 fotos
- **WHEN** un producto tiene 4 fotos y se suben dos fotos al mismo tiempo
- **THEN** una queda guardada, la otra responde 422 `LIMITE_FOTOS`, y el producto tiene 5 fotos

### Requirement: Tope de valores por atributo
Un atributo de variante SHALL tener como máximo 100 valores, activos o inactivos. Agregar un valor a un atributo que ya tiene 100 o más MUST responder 422 `DEMASIADOS_VALORES` sin crear nada. Un atributo que ya pasa el tope SHALL conservar sus valores.

#### Scenario: Valor número 101
- **WHEN** se agrega un valor al atributo COLOR, que ya tiene 100 valores
- **THEN** el sistema responde 422 `DEMASIADOS_VALORES` y el atributo sigue con 100 valores

#### Scenario: Valor dentro del tope
- **WHEN** se agrega la talla "38" al atributo TALLA, que tiene 6 valores
- **THEN** el valor se crea como hoy

### Requirement: Tope de la generación antes de armar combinaciones
Antes de armar las combinaciones, el sistema SHALL calcular cuántas pide la solicitud, como el producto de los valores distintos elegidos en cada atributo, sin desborde. Si ese número pasa de 200 más las variantes que ya tiene el modelo, MUST responder 422 `DEMASIADAS_VARIANTES` con la cantidad de combinaciones pedidas, sin crear ninguna variante. Dentro de ese tope, la generación SHALL comportarse como hoy.

#### Scenario: Demasiadas combinaciones
- **WHEN** se generan las variantes de un modelo sin variantes con 30 tallas, 30 colores y 30 valores de un tercer atributo
- **THEN** el sistema responde 422 `DEMASIADAS_VARIANTES` con 27000 combinaciones y no crea ninguna variante

#### Scenario: Combinaciones que ya existen
- **WHEN** el modelo ya tiene 150 variantes y la solicitud pide 300 combinaciones, de las que 150 ya existen
- **THEN** se crean las 150 nuevas, como hoy

### Requirement: Tope de códigos por atributo en la generación
La generación de variantes MUST rechazar con 400 en `valores` una lista de más de 100 códigos para un atributo, antes de buscar los valores.

#### Scenario: Lista de códigos demasiado larga
- **WHEN** la solicitud trae 101 códigos para el atributo TALLA
- **THEN** el sistema responde 400 en `valores` y no crea ninguna variante
