# Spec Delta

## ADDED Requirements

### Requirement: Stock de un modelo por atributos
Un usuario con INVENTARIO:VER SHALL consultar el stock de un modelo como una matriz: el primer atributo en filas, el segundo en columnas y, si hay un tercero, una matriz por cada uno de sus valores. Cada celda es el stock de la variante, sumando todos los almacenes o en uno elegido. La consulta incluye los totales por fila, por columna y del modelo, e indica las combinaciones que no existen o que están inactivas.

#### Scenario: Matriz talla por color
- **WHEN** se consulta el stock del "Polo básico" en el almacén TIENDA con 3 S Negro, 0 M Negro y 5 M Blanco
- **THEN** la matriz muestra esas cantidades, el total Negro 3, el total Blanco 5 y el total del modelo 8
