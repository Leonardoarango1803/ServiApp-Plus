## ADDED Requirements

### Requirement: Permiso para el descuento a mano
Una venta detallada con un descuento manual mayor que cero en una línea, o con un precio unitario menor al vigente en la sede, MUST exigir el permiso VENTAS:DESCONTAR, además de VENTAS:CREAR. El cálculo previo MUST exigir lo mismo. Las promociones, los cupones y el descuento de personal no lo piden.

#### Scenario: Cajero sin el permiso descuenta
- **WHEN** un usuario con VENTAS:CREAR y sin VENTAS:DESCONTAR registra una venta de 50.00 con un descuento manual de 5.00
- **THEN** el sistema responde 403 y no se registra la venta, el pago ni la salida de stock

#### Scenario: Precio menor al vigente
- **WHEN** ese usuario registra a 45.00 un producto cuyo precio vigente en la sede es 50.00, sin descuento
- **THEN** el sistema responde 403 y no se registra la venta

#### Scenario: Cálculo previo con descuento
- **WHEN** ese usuario pide el cálculo previo de una venta con un descuento manual de 5.00
- **THEN** el sistema responde 403

#### Scenario: Venta con promoción y descuento de personal
- **WHEN** ese usuario registra una venta con un producto en promoción y el descuento de personal de una compañera
- **THEN** la venta se registra con esos descuentos

#### Scenario: Usuario con el permiso
- **WHEN** un usuario con VENTAS:CREAR y VENTAS:DESCONTAR registra una venta de 50.00 con un descuento manual de 5.00
- **THEN** la venta se registra con total 45.00

### Requirement: Aviso de deuda del personal
Cuando una compra se carga al sueldo de un empleado, el sistema SHALL avisar si sus cargos pendientes, sumados a esa compra, superan su próximo pago estimado. El aviso aparece en el cálculo previo, en la venta y en el consumo del personal. MUST NOT impedir la operación ni mostrar el sueldo, el pago estimado o la deuda.

#### Scenario: Deuda mayor al próximo pago
- **WHEN** una empleada con sueldo semanal de 240.00 y 200.00 por descontar lleva una prenda de 60.00 cargada a su sueldo
- **THEN** la venta se registra, su cargo de 60.00 queda pendiente y la respuesta avisa que supera el próximo pago, sin mostrar esos montos

#### Scenario: Aviso antes de confirmar
- **WHEN** se pide el cálculo previo de esa misma venta con el medio "Descuento por planilla"
- **THEN** la respuesta trae el aviso y no se guarda nada

#### Scenario: Deuda dentro del próximo pago
- **WHEN** la misma empleada lleva una prenda de 40.00
- **THEN** la venta se registra sin aviso

### Requirement: Próximo pago estimado
Para ese aviso, el próximo pago SHALL ser el sueldo del periodo, si la persona cobra sueldo fijo, o los ingresos de su último periodo regular confirmado, si cobra por día. Sin el módulo PLANILLA, o si no se puede estimar, MUST NOT haber aviso.

#### Scenario: Pago por día
- **WHEN** un empleado que cobra por día, con ingresos de 220.00 en su último periodo confirmado y sin deudas, lleva una prenda de 230.00 cargada a su sueldo
- **THEN** la venta se registra con el aviso

#### Scenario: Pago por día sin periodos confirmados
- **WHEN** un empleado que cobra por día, sin periodos confirmados, lleva una prenda de 40.00 cargada a su sueldo
- **THEN** la venta se registra sin aviso

## MODIFIED Requirements

### Requirement: Precio preferencial para el personal
Una venta detallada SHALL poder indicar un empleado ACTIVO y pedir que se le aplique el descuento de personal. En ese caso, cada línea recibe como descuento el porcentaje DESCUENTO_PERSONAL de la sede sobre su importe; por defecto es 0. Aplicarlo es opcional en cada venta, y un usuario con VENTAS:DESCONTAR MAY reemplazar ese descuento en una línea por un descuento manual. Si la línea también tiene una promoción vigente, MUST recibir el mayor de los dos descuentos, sin sumarlos.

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
