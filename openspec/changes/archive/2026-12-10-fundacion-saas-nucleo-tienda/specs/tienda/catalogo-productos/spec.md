# Spec Delta

## Purpose

Mantiene el catálogo de productos que la empresa compra, almacena y vende, con la información de identificación, clasificación, unidad, costo y precio base que usan inventario, almacenes y ventas.

## ADDED Requirements

### Requirement: Gestión de productos
El sistema SHALL permitir crear, consultar, editar y desactivar productos con código interno único por empresa, nombre, descripción, categoría, unidad de medida, costo, precio base de venta, stock mínimo y estado activo.

#### Scenario: Alta de producto
- **WHEN** se crea el producto con código "MART-01", nombre "Martillo 16 oz", unidad UNIDAD, costo 18.00 y precio 25.00
- **THEN** el producto queda disponible en el catálogo de la empresa

#### Scenario: Código duplicado
- **WHEN** se crea un producto con un código interno que ya existe en la empresa
- **THEN** el sistema rechaza la operación con un error de conflicto

#### Scenario: Desactivación con historial
- **WHEN** se desactiva un producto que tiene movimientos registrados
- **THEN** el producto deja de aparecer para nuevas ventas e ingresos pero su historial se conserva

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
El sistema SHALL calcular y mostrar el margen de cada producto a partir de su costo y precio base, y advertir cuando el precio base es menor que el costo.

#### Scenario: Precio por debajo del costo
- **WHEN** se guarda un producto con costo 18.00 y precio base 15.00
- **THEN** el producto se guarda y la respuesta incluye una advertencia de margen negativo

### Requirement: Búsqueda y paginación
El sistema SHALL permitir buscar productos por texto en código o nombre, filtrar por categoría y estado, y devolver resultados paginados.

#### Scenario: Búsqueda parcial
- **WHEN** se busca "martil"
- **THEN** el resultado incluye "Martillo 16 oz" y la respuesta indica el total de coincidencias
