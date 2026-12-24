# Spec Delta

## Purpose

Modela dónde se guarda la mercadería: la tienda, el almacén principal y los secundarios, con una jerarquía de ubicaciones configurable por la empresa, para saber cuánto hay de cada producto y exactamente dónde encontrarlo.

## ADDED Requirements

### Requirement: Gestión de almacenes
El sistema SHALL permitir crear, editar y desactivar almacenes con código, nombre, tipo (TIENDA, PRINCIPAL, SECUNDARIO), sede y dirección. Cada sede MUST tener a lo más un almacén de tipo TIENDA activo.

#### Scenario: Almacén secundario
- **WHEN** se crea el almacén "ALM-02" de tipo SECUNDARIO
- **THEN** queda disponible para movimientos y consultas de stock

#### Scenario: Segunda tienda en la misma sede
- **WHEN** se crea otro almacén TIENDA activo en una sede que ya tiene uno
- **THEN** el sistema rechaza la operación

### Requirement: Niveles de ubicación configurables
Cada empresa SHALL definir los niveles de su jerarquía de ubicaciones (por ejemplo Zona → Estante/Góndola → Nivel → Posición) y sus nombres. Las ubicaciones MUST respetar el orden de niveles definido.

#### Scenario: Jerarquía personalizada
- **WHEN** una empresa define los niveles Pasillo → Góndola → Repisa
- **THEN** solo puede crear repisas dentro de góndolas y góndolas dentro de pasillos

### Requirement: Ubicaciones
El sistema SHALL permitir crear ubicaciones dentro de un almacén con código, nombre, nivel, ubicación padre y, de forma opcional, posición y dimensiones espaciales (x, y, z, ancho, alto, profundidad) para su representación visual futura. El código completo de la ubicación MUST ser único dentro del almacén.

#### Scenario: Ubicación con coordenadas
- **WHEN** se crea la góndola "G3" con posición (4, 0, 2) y dimensiones 1.2 × 1.8 × 0.5
- **THEN** la ubicación guarda esos valores y los devuelve al consultarla

#### Scenario: Ubicación sin coordenadas
- **WHEN** se crea una ubicación sin datos espaciales
- **THEN** la ubicación se crea correctamente y puede usarse para stock

### Requirement: Stock por almacén y ubicación
El sistema SHALL mantener el stock de cada producto por almacén y, cuando se indique, por ubicación. El stock MUST cambiar únicamente mediante movimientos de inventario.

#### Scenario: Consulta de stock por producto
- **WHEN** se consulta el stock de un producto con 10 unidades en TIENDA y 50 en ALM-02 estante E4
- **THEN** el sistema devuelve el total 60 y el detalle por almacén y ubicación

### Requirement: Localización de producto fuera de tienda
Cuando un producto no tiene stock en el almacén TIENDA, la consulta de disponibilidad SHALL indicar los almacenes y ubicaciones donde sí hay stock, ordenados por cantidad.

#### Scenario: Producto agotado en tienda
- **WHEN** se busca un producto con stock 0 en TIENDA y 30 unidades en ALM-01, Zona B, Estante 4, Nivel 2
- **THEN** la respuesta indica que no hay en tienda y que hay 30 unidades en ALM-01, Zona B, Estante 4, Nivel 2

### Requirement: Alerta de stock mínimo
El sistema SHALL listar los productos cuyo stock total o en TIENDA está por debajo de su stock mínimo.

#### Scenario: Producto bajo mínimo
- **WHEN** un producto con stock mínimo 20 tiene 15 unidades en total
- **THEN** aparece en la lista de productos bajo mínimo con la cantidad faltante 5
