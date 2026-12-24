# Spec Delta

## ADDED Requirements

### Requirement: Promociones y cupón en la venta detallada
Con el módulo PRECIOS activo, la venta detallada SHALL aplicar a cada línea la promoción vigente y MAY llevar un cupón. La línea MUST guardar la promoción aplicada. La venta MUST guardar el cupón y su descuento aparte de los descuentos de línea, con total = subtotal − descuentos de línea − descuento del cupón. Sin el módulo PRECIOS activo, una venta con cupón MUST rechazarse con 422 `CUPONES_NO_DISPONIBLES`.

#### Scenario: Venta confirmada con cupón
- **WHEN** se confirma una venta de 2 polos de 40.00 durante "Fiestas Patrias" (15 %) con el cupón "BIENVENIDO10" (10 %, mínimo 50.00) y 61.20 en efectivo
- **THEN** la venta guarda subtotal 80.00, descuento de línea 12.00, cupón "BIENVENIDO10" con descuento 6.80 y total 61.20, y el cupón suma un uso

#### Scenario: Cupón sin el módulo
- **WHEN** el módulo PRECIOS está inactivo y se confirma una venta con cupón
- **THEN** el sistema rechaza la venta con 422 `CUPONES_NO_DISPONIBLES`

### Requirement: Cálculo previo de la venta
Un usuario con VENTAS:CREAR SHALL calcular una venta detallada antes de confirmarla. El cálculo previo devuelve las líneas con su promoción y descuento, el resultado del cupón y los totales, sin guardar la venta, sin pedir pagos y sin mover stock. Si el cupón no es válido, MUST devolver el motivo sin rechazar la solicitud.

#### Scenario: Cálculo previo con promoción y cupón
- **WHEN** se calcula una venta de 2 polos de 40.00 durante "Fiestas Patrias" (15 %) con el cupón "BIENVENIDO10"
- **THEN** la respuesta muestra la línea con descuento 12.00 y la promoción, el cupón con descuento 6.80 y total 61.20, y no se guarda nada

#### Scenario: Cálculo previo con cupón no válido
- **WHEN** se calcula una venta de 40.00 con "BIENVENIDO10"
- **THEN** la respuesta muestra el cupón no aplicado con motivo `MONTO_MINIMO` y total 40.00

### Requirement: Anulación de una venta con cupón
Al anular una venta detallada que tuvo cupón, el sistema SHALL liberar su uso, y la venta anulada MUST dejar de contar para el límite del cupón y para el reporte de promociones.

#### Scenario: Anulación libera el cupón
- **WHEN** un cupón con límite de 100 usos está en 100 ventas y se anula una de ellas
- **THEN** el cupón vuelve a tener un uso disponible

### Requirement: Descuentos del día en el reporte diario
El reporte diario SHALL poder registrar y corregir el total de descuentos otorgados en el día. Ese monto es declarado, MUST ser mayor o igual a 0, es informativo y no forma parte del cuadre. Por defecto es 0.

#### Scenario: Descuentos del día
- **WHEN** se registra un reporte con total 1500, el desglose cuadrado y descuentos 45.00
- **THEN** el reporte se guarda con total 1500 y descuentos 45.00

#### Scenario: Descuentos negativos
- **WHEN** se registra un reporte con descuentos −5.00
- **THEN** el sistema rechaza el reporte con un error de validación en descuentos

### Requirement: Descuentos en el resumen de ventas
El resumen de ventas SHALL mostrar los descuentos de cada día. En un día cuyo total sale del reporte diario, son los declarados en él. En otro caso, son los descuentos de línea y de cupón de las ventas detalladas no anuladas.

#### Scenario: Descuentos en el resumen
- **WHEN** una sede en modo DETALLADO tiene en el día ventas no anuladas con 120.00 de descuentos de línea y 15.00 de cupones
- **THEN** el resumen del día muestra descuentos 135.00

#### Scenario: Día con reporte diario
- **WHEN** una sede en modo AMBOS tiene un reporte diario con descuentos 45.00 y ventas detalladas con 30.00 de descuentos
- **THEN** el resumen del día muestra descuentos 45.00

## MODIFIED Requirements

### Requirement: Precio preferencial para el personal
Una venta detallada SHALL poder indicar un empleado ACTIVO y pedir que se le aplique el descuento de personal. En ese caso, cada línea recibe como descuento el porcentaje DESCUENTO_PERSONAL de la sede sobre su importe; por defecto es 0. Aplicarlo es opcional en cada venta, y el usuario MAY reemplazar ese descuento en una línea por un descuento manual. Si la línea también tiene una promoción vigente, MUST recibir el mayor de los dos descuentos, sin sumarlos.

#### Scenario: Prenda con descuento de personal
- **WHEN** DESCUENTO_PERSONAL es 20 y Melany compra una prenda de 50.00 con el descuento de personal aplicado
- **THEN** la línea tiene un descuento de 10.00 y la venta suma 40.00

#### Scenario: Sin aplicar el descuento
- **WHEN** Melany compra la misma prenda sin pedir el descuento de personal
- **THEN** la venta suma 50.00

#### Scenario: Descuento de personal contra promoción
- **WHEN** DESCUENTO_PERSONAL es 20 y Melany compra con el descuento de personal una prenda de 50.00 que tiene una promoción de 15 %
- **THEN** la línea tiene el descuento de personal de 10.00, sin promoción

#### Scenario: Promoción mayor que el descuento de personal
- **WHEN** DESCUENTO_PERSONAL es 20 y Melany compra con el descuento de personal 3 jabones de 4.50 con un 3x2 vigente
- **THEN** la línea recibe el 3x2 con descuento 4.50
