# tienda/ventas (delta)

## ADDED Requirements

### Requirement: Precio preferencial para el personal
Una venta detallada SHALL poder indicar un empleado ACTIVO y pedir que se le aplique el descuento de personal. En ese caso, cada línea recibe como descuento el porcentaje DESCUENTO_PERSONAL de la sede sobre su importe; por defecto es 0. Aplicarlo es opcional en cada venta, y el usuario MAY reemplazar ese descuento en una línea por un descuento manual.

#### Scenario: Prenda con descuento de personal
- **WHEN** DESCUENTO_PERSONAL es 20 y Melany compra una prenda de 50.00 con el descuento de personal aplicado
- **THEN** la línea tiene un descuento de 10.00 y la venta suma 40.00

#### Scenario: Sin aplicar el descuento
- **WHEN** Melany compra la misma prenda sin pedir el descuento de personal
- **THEN** la venta suma 50.00

### Requirement: Consumo del personal con descuento por planilla
Un pago con el medio "Descuento por planilla" SHALL exigir que la venta indique un empleado ACTIVO y que el módulo PERSONAL tenga acceso efectivo. El monto pagado con ese medio crea un cargo CONSUMO del empleado con referencia a la venta, y no mueve la caja.

Al anular la venta, el cargo MUST anularse si no tiene descuentos; si ya se descontó en algún periodo, la anulación se rechaza con la regla CONSUMO_DESCONTADO.

#### Scenario: Prenda a descontar de la semana
- **WHEN** Melany se lleva una prenda de 40.00 y paga con "Descuento por planilla"
- **THEN** Melany tiene un cargo CONSUMO de 40.00 pendiente, con referencia a la venta

#### Scenario: Sin empleado
- **WHEN** se intenta pagar con "Descuento por planilla" una venta sin empleado
- **THEN** el sistema rechaza la venta con un error de validación

#### Scenario: Anulación de un consumo ya descontado
- **WHEN** se intenta anular la venta de un consumo que ya se descontó en un periodo confirmado
- **THEN** el sistema rechaza la anulación con la regla CONSUMO_DESCONTADO

### Requirement: Consumo del personal en el reporte diario
En modo REPORTE_DIARIO o AMBOS, un usuario con VENTAS:CREAR SHALL registrar un consumo del personal con sede, fecha, empleado ACTIVO, monto y descripción. El consumo crea un cargo CONSUMO y MUST sumarse al reporte diario de esa fecha en el medio "Descuento por planilla", creando el reporte si no existe. Anular el consumo sigue la regla CONSUMO_DESCONTADO.

#### Scenario: Consumo anotado en el día
- **WHEN** en modo REPORTE_DIARIO se registra que Anyi se llevó una blusa por 25.00
- **THEN** Anyi tiene un cargo CONSUMO de 25.00 y el reporte del día muestra 25.00 en "Descuento por planilla"
