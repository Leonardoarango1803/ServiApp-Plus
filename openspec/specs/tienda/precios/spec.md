# tienda/precios Specification

## Purpose

Lleva el precio base de cada producto en el tiempo, con su historial, cambios programados y cambios en lote, y recomienda el precio a partir del costo y un margen objetivo, para que la tienda suba precios a tiempo cuando sube el costo y no venda por debajo de su margen.

## Requirements

### Requirement: Historial del precio base
Todo cambio del precio base de un producto SHALL quedar en un historial con precio anterior, precio nuevo, origen (CATALOGO, CAMBIO, PROGRAMADO o LOTE), motivo, usuario y fecha, sin importar desde dónde se cambió. Un usuario con PRECIOS:VER SHALL consultar el historial de un producto.

#### Scenario: Cambio desde el catálogo
- **WHEN** se edita en el catálogo el producto "MART-01" de 25.00 a 27.00
- **THEN** el historial de "MART-01" muestra 25.00 → 27.00 con origen CATALOGO, el usuario y la fecha

#### Scenario: Cambio con motivo
- **WHEN** un usuario con PRECIOS:CAMBIAR cambia el precio de "MART-01" a 28.00 con motivo "Subió el proveedor"
- **THEN** el producto queda en 28.00 y el historial guarda el motivo

### Requirement: Cambios de precio programados
Un usuario con PRECIOS:CAMBIAR SHALL programar un nuevo precio base para una fecha futura. El cambio MUST aplicarse al iniciar ese día (hora de Lima) y quedar en el historial con origen PROGRAMADO. Un cambio programado pendiente MAY cancelarse. Un producto MUST NOT tener dos cambios pendientes para la misma fecha.

#### Scenario: Precio desde el lunes
- **WHEN** el viernes se programa "MART-01" a 30.00 desde el lunes
- **THEN** hasta el domingo se vende a 28.00 y desde el lunes el precio base es 30.00

#### Scenario: Fecha pasada
- **WHEN** se programa un cambio para una fecha anterior a hoy
- **THEN** el sistema rechaza el cambio con un error de validación

### Requirement: Cambio de precios en lote
Un usuario con PRECIOS:CAMBIAR SHALL simular y luego aplicar un cambio de precio para varios productos, elegidos por categoría (con sus subcategorías) o por lista. El nuevo precio sale de un porcentaje sobre el precio actual o del precio sugerido, con el redondeo de la empresa. La simulación MUST mostrar por producto el precio actual, el nuevo y el margen resultante sin guardar nada. La aplicación MAY ser inmediata o programada, y MUST registrar cada cambio con origen LOTE en una sola operación.

#### Scenario: Subida del 8 % en ferretería
- **WHEN** se simula un aumento del 8 % en la categoría "Ferretería" con redondeo a 0.10
- **THEN** la simulación muestra "MART-01" de 28.00 a 30.30 con su margen, y ningún precio cambia hasta aplicar

#### Scenario: Aplicar el precio sugerido
- **WHEN** se aplica el precio sugerido a tres productos con margen bajo
- **THEN** los tres quedan con su precio sugerido y el historial muestra tres cambios con origen LOTE

### Requirement: Margen objetivo
La empresa SHALL definir un margen objetivo, como porcentaje sobre el costo, en tres niveles: empresa (parámetro, por defecto 30 %), categoría y producto. Se usa el margen del nivel más específico definido. Una categoría sin margen MUST heredar el de su categoría padre más cercana que lo tenga, y si ninguna lo tiene, el de la empresa.

#### Scenario: Margen heredado del padre
- **WHEN** la categoría "Ferretería" tiene margen 40 % y su subcategoría "Martillos" no tiene margen
- **THEN** los productos de "Martillos" usan el margen 40 %

#### Scenario: Margen de la empresa
- **WHEN** ni el producto ni sus categorías tienen margen y la empresa usa el valor por defecto
- **THEN** el producto usa el margen 30 %

### Requirement: Precio sugerido
El precio sugerido SHALL ser costo base × (1 + margen / 100), redondeado hacia arriba al múltiplo configurado: 0.10, 0.50, 1.00 o sin redondeo (por defecto 0.10). El costo base MUST ser el costo promedio o el último costo de compra, según elija la empresa (por defecto el promedio). Un producto sin costo MUST NOT tener precio sugerido.

#### Scenario: Margen de la categoría
- **WHEN** la categoría "Ferretería" tiene margen objetivo 40 % y "MART-01" tiene costo promedio 18.00
- **THEN** el precio sugerido de "MART-01" es 25.20

#### Scenario: Margen del producto
- **WHEN** además el producto "MART-01" tiene margen objetivo 50 %
- **THEN** el precio sugerido es 27.00

#### Scenario: Último costo
- **WHEN** la empresa usa el último costo de compra y "MART-01" se compró último a 20.00 con un costo promedio de 18.00
- **THEN** el precio sugerido con margen 40 % es 28.00

#### Scenario: Redondeo a 0.50
- **WHEN** la empresa redondea a 0.50 y el cálculo da 25.20
- **THEN** el precio sugerido es 25.50

#### Scenario: Producto sin costo
- **WHEN** un producto tiene costo 0
- **THEN** no tiene precio sugerido y se indica que falta el costo

### Requirement: Productos con margen bajo
Un usuario con PRECIOS:VER SHALL consultar los productos activos cuyo margen real (precio base sobre costo base) es menor que su margen objetivo, con costo, precio, margen real, margen objetivo, precio sugerido y diferencia, filtrables por categoría y ordenados por la mayor brecha. MUST NOT incluir los productos sin precio.

#### Scenario: Costo que subió
- **WHEN** un ingreso de mercadería sube el costo promedio de "MART-01" a 22.00 con precio 28.00 y margen objetivo 40 %
- **THEN** "MART-01" aparece con margen real 27.27 %, objetivo 40 % y precio sugerido 30.80

#### Scenario: Producto sin precio
- **WHEN** un producto tiene costo 20.00 y no tiene precio
- **THEN** no aparece entre los productos con margen bajo

### Requirement: Acceso a precios
Consultar precios, historial, sugeridos y márgenes SHALL requerir PRECIOS:VER; cambiar precios, programar, aplicar lotes y fijar márgenes, PRECIOS:CAMBIAR. Con el módulo PRECIOS inactivo, todo MUST rechazarse con acceso denegado, y los cambios de precio del catálogo MUST seguir guardando su historial.

#### Scenario: Vendedor sin permiso
- **WHEN** un usuario sin PRECIOS:CAMBIAR intenta aplicar un cambio en lote
- **THEN** el sistema rechaza la solicitud con acceso denegado

### Requirement: Precio propio de una sede
Un usuario con PRECIOS:CAMBIAR y acceso a una sede SHALL fijar, cambiar y quitar el precio de un producto o variante para esa sede. El precio de sede MUST ser mayor que cero. Sin precio de sede, en esa sede rige el precio base de la empresa. Un usuario con PRECIOS:VER SHALL consultar los precios de sede de un producto.

#### Scenario: Precio en el local del aeropuerto
- **WHEN** se fija el precio de "MART-01" en 32.00 para la sede "AEROPUERTO", con precio base 28.00
- **THEN** "MART-01" vale 32.00 en "AEROPUERTO" y 28.00 en las demás sedes

#### Scenario: Se quita el precio de sede
- **WHEN** se quita el precio de "MART-01" en "AEROPUERTO"
- **THEN** "MART-01" vuelve a valer el precio base en "AEROPUERTO"

### Requirement: Historial del precio de sede
Todo cambio del precio de un producto en una sede, incluido fijarlo y quitarlo, SHALL quedar en el historial del producto con la sede, el precio anterior y el nuevo (vacío al quitarlo), origen, motivo, usuario y fecha. El historial SHALL poder filtrarse por sede.

#### Scenario: Historial con sede
- **WHEN** se consulta el historial de "MART-01" filtrando por "AEROPUERTO"
- **THEN** aparecen solo los cambios del precio de esa sede, con origen y usuario

### Requirement: Programación y lotes por sede
Un cambio de precio programado y un cambio de precio en lote MAY indicar una sede; en ese caso SHALL aplicarse al precio de esa sede, partiendo del precio vigente en ella, en vez del precio base. Sin sede, se aplican al precio base como hasta ahora y no tocan los precios de sede.

#### Scenario: Subida solo en una sede
- **WHEN** se aplica un lote de +10 % a la categoría "Herramientas" para la sede "AEROPUERTO"
- **THEN** los productos de esa categoría quedan con precio de sede 10 % sobre su precio vigente en "AEROPUERTO" y su precio base no cambia

### Requirement: Precio vigente en una sede
Donde el sistema usa el precio de un producto para una sede SHALL usar el precio de esa sede si existe y, si no, el precio base: el precio propuesto en una venta detallada, el cálculo de promociones de esa sede, la tienda web según la sede de la opción de entrega elegida, los márgenes por sede y la rentabilidad por sede. Un pedido web y su venta MUST conservar el precio guardado en el pedido.

#### Scenario: Promoción sobre precio de sede
- **WHEN** una promoción de 10 % rige en "AEROPUERTO" para "MART-01" con precio de sede 32.00
- **THEN** la venta en "AEROPUERTO" aplica 28.80

#### Scenario: Tienda web con recojo en una sede
- **WHEN** un cliente de la tienda web elige recoger en "AEROPUERTO"
- **THEN** ve y paga el precio de "AEROPUERTO" para "MART-01"

### Requirement: Margen bajo por sede
La consulta de productos con margen bajo SHALL aceptar `sedeId` y, con él, calcular el margen real con el precio vigente en esa sede.

#### Scenario: Margen en una sede
- **WHEN** se consultan los productos con margen bajo de "AEROPUERTO"
- **THEN** cada producto se evalúa con su precio en "AEROPUERTO"

### Requirement: Porcentaje máximo de un cambio de precios en lote
En un cambio de precios en lote con modo PORCENTAJE, el porcentaje SHALL ser distinto de 0, mayor que −100 y de hasta 1000. Un porcentaje mayor MUST rechazarse con 400 `VALIDACION` en el campo `porcentaje`, sin simular ni aplicar nada.

#### Scenario: Porcentaje exagerado
- **WHEN** un usuario simula un cambio de precios en lote con porcentaje 5000
- **THEN** el sistema responde 400 `VALIDACION` en el campo `porcentaje`

#### Scenario: Porcentaje en el borde
- **WHEN** un usuario simula un cambio de precios en lote con porcentaje 1000
- **THEN** la simulación muestra cada precio multiplicado por 11, con el redondeo de la empresa

### Requirement: Cancelar el precio programado de una sede
Cancelar un cambio de precio programado para una sede SHALL exigir acceso a esa sede. Sin él MUST responder 403 `SEDE_NO_PERMITIDA` y el cambio MUST seguir pendiente. Cancelar un cambio del precio base sigue exigiendo solo el permiso.

#### Scenario: Cambio programado de otra tienda
- **WHEN** un usuario de NORTE cancela un cambio de precio programado para CENTRO
- **THEN** recibe 403 y el precio de CENTRO cambia en la fecha prevista

### Requirement: Cambio en lote con productos sin precio
Un cambio en lote por porcentaje MUST omitir los productos sin precio, con el motivo `SIN_PRECIO`. Un cambio en lote al precio sugerido SHALL ponerles precio si tienen costo.

#### Scenario: Porcentaje sobre un producto sin precio
- **WHEN** se simula un aumento del 8 % en una categoría con un producto sin precio
- **THEN** ese producto aparece omitido con el motivo `SIN_PRECIO`

#### Scenario: Precio sugerido para un producto sin precio
- **WHEN** se aplica el precio sugerido a un producto sin precio, con costo 20.00 y margen objetivo 40 %
- **THEN** el producto queda a 28.00 y deja de estar sin precio
