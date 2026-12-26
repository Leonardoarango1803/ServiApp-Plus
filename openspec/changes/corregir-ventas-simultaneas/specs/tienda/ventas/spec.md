## ADDED Requirements

### Requirement: Aportes a la vez al reporte diario
El reporte de una sede y una fecha SHALL conservar todos los consumos del personal, sus anulaciones y los cierres de caja, aunque se registren a la vez. Corregir el reporte MUST conservar los consumos registrados mientras se corregía. Cada cambio MUST quedar en el historial con el estado que encontró.

#### Scenario: Dos consumos a la vez
- **WHEN** en una sede con el reporte del día ya creado se registran a la vez un consumo de 25.00 y otro de 40.00
- **THEN** el reporte suma 65.00 más en "Descuento por planilla" y en el total

#### Scenario: Dos consumos a la vez en un día sin reporte
- **WHEN** el día no tiene reporte y se registran a la vez un consumo de 25.00 y otro de 40.00
- **THEN** los dos se registran y hay un solo reporte, con 65.00 en "Descuento por planilla"

#### Scenario: Cierre de caja durante un consumo
- **WHEN** una caja se cierra y aporta 300.00 en efectivo mientras se registra un consumo de 25.00 del mismo día
- **THEN** el reporte suma 300.00 en efectivo y 25.00 en "Descuento por planilla"

#### Scenario: Corrección durante un consumo
- **WHEN** se corrige el reporte del día mientras se registra un consumo de 25.00
- **THEN** el reporte queda con los montos corregidos y los 25.00 del consumo

### Requirement: Ventas, devoluciones y anulaciones a la vez
Vender, devolver y anular SHALL poder hacerse a la vez con el mismo cliente, la misma caja y los mismos productos sin que la base de datos cancele ninguna por esperarse entre sí. Si una necesita lo que usa la otra, MUST esperar a que termine.

#### Scenario: Venta y devolución del mismo cliente
- **WHEN** se vende a cuenta a un cliente mientras se registra la devolución de otra venta suya del mismo producto
- **THEN** las dos operaciones terminan bien, y el saldo y el stock reflejan ambas

#### Scenario: Venta y anulación en la misma caja
- **WHEN** se vende en efectivo un producto mientras se anula en la misma caja otra venta del mismo producto
- **THEN** las dos operaciones terminan bien, y la caja y el stock reflejan ambas
