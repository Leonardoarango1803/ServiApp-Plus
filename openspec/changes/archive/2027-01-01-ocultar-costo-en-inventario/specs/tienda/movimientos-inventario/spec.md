## MODIFIED Requirements

### Requirement: Kárdex
El sistema SHALL ofrecer el kárdex de cada producto por almacén y rango de fechas con cada movimiento, su tipo, cantidad, saldo resultante, usuario y documento de origen, y con su costo para quien tiene INVENTARIO:COSTOS. Los movimientos confirmados MUST NOT editarse ni eliminarse; solo pueden revertirse con un movimiento inverso.

#### Scenario: Reversión de ingreso
- **WHEN** se revierte un ingreso confirmado de 100 unidades
- **THEN** se crea un movimiento inverso de -100 que referencia al original y el original permanece intacto

## ADDED Requirements

### Requirement: Costo reservado en los movimientos
El costo unitario y el costo promedio de cada línea SHALL entregarse solo a quien tiene INVENTARIO:COSTOS, en el kárdex, en el detalle de un movimiento y en la respuesta de toda operación que lo registra o lo revierte. INVENTARIO:PRECIOS MUST NOT bastar. A los demás MUST NOT llegarles esos datos, ni en cero ni vacíos.

#### Scenario: Kárdex del almacenero
- **WHEN** el almacenero, con INVENTARIO:VER y sin INVENTARIO:COSTOS, consulta el kárdex de un producto con un ingreso de 10 unidades a 20.00
- **THEN** ve el ingreso de 10 y el saldo 10, sin el costo unitario ni el promedio

#### Scenario: Kárdex de quien pone precios
- **WHEN** un usuario con INVENTARIO:VER e INVENTARIO:PRECIOS, sin INVENTARIO:COSTOS, consulta ese kárdex
- **THEN** tampoco recibe el costo unitario ni el promedio

### Requirement: Ingreso con costo sin permiso para verlo
Un usuario con INVENTARIO:INGRESAR SHALL anotar el costo de un ingreso aunque no tenga INVENTARIO:COSTOS. El costo MUST guardarse y promediarse como el de cualquier ingreso. La respuesta MUST NOT traerlo, tampoco al repetir la solicitud con la misma clave.

#### Scenario: Almacenero anota lo que costó
- **WHEN** el almacenero ingresa 10 unidades a 20.00 de un producto que tenía 10 unidades a 10.00
- **THEN** la respuesta trae la cantidad y el saldo 20, sin costos, y quien administra ve el costo promedio 15.00

#### Scenario: Costo negativo
- **WHEN** el almacenero ingresa una línea con costo -1.00
- **THEN** el sistema responde con un error de validación en el costo de esa línea y no registra nada
