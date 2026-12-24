# Spec Delta

## ADDED Requirements

### Requirement: Atributos de variantes
Un usuario con INVENTARIO:EDITAR SHALL gestionar los atributos de variantes de la empresa, como TALLA o COLOR. Cada atributo tiene un código, un nombre y valores ordenados, cada uno con código, nombre y estado activo. El código de un atributo y el de un valor dentro de su atributo MUST ser únicos. Un valor en uso MUST NOT eliminarse, solo desactivarse. La empresa nueva SHALL empezar con TALLA (XS, S, M, L, XL, XXL) y COLOR (colores comunes).

#### Scenario: Agregar una talla numérica
- **WHEN** se agrega al atributo TALLA el valor "38" después de "XXL"
- **THEN** el valor queda disponible para los modelos, en ese orden

#### Scenario: Valor en uso
- **WHEN** se intenta eliminar el color "Negro", que usa una variante
- **THEN** el sistema responde 409 y ofrece desactivarlo

### Requirement: Modelos de producto
Un usuario con INVENTARIO:EDITAR SHALL crear un modelo con código único, nombre, descripción, categoría, unidad, precio y costo de referencia, y de 1 a 3 atributos de variante. Los atributos de un modelo MUST NOT cambiar mientras tenga variantes. Un modelo desactivado MUST desactivar sus variantes.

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
