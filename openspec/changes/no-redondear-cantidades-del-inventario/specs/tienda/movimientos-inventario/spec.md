# tienda/movimientos-inventario (delta)

## ADDED Requirements

### Requirement: Cantidades exactas en los movimientos
Una cantidad que, convertida a unidades del producto, tenga más de 3 decimales MUST dar error en su línea y no mover el stock. SHALL aplicarse a ingresos, ingreso masivo, salidas, transferencias y conteos, y a las ventas y devoluciones. Los ceros finales no cuentan.

#### Scenario: Ingreso masivo con cuatro decimales
- **WHEN** la línea 2 de un ingreso masivo tiene la cantidad `1.2345`
- **THEN** el sistema responde 422 `LINEAS_INVALIDAS` con el error de la línea 2 en `cantidad`, y el stock no cambia

#### Scenario: Cantidad que quedaría en cero
- **WHEN** la línea 1 de un ingreso masivo tiene la cantidad `0.0004`
- **THEN** el sistema responde 422 con el error de la línea 1 en `cantidad`, y no se registra ningún movimiento

#### Scenario: Ceros finales
- **WHEN** se registra un ingreso con la cantidad `1.5000`
- **THEN** entran 1.5 unidades

#### Scenario: Presentación que da una cantidad exacta
- **WHEN** se ingresan 0.5 cajas de un producto cuya caja tiene factor 12
- **THEN** entran 6 unidades

#### Scenario: Presentación que da decimales de más
- **WHEN** se registra una salida de 0.5 de una presentación con factor 0.333
- **THEN** el sistema responde 422 con el error de la línea en `cantidad`, que indica 0.1665 unidades, y el stock no cambia

#### Scenario: Conteo con cuatro decimales
- **WHEN** se registra un ajuste con la cantidad contada `7.1234`
- **THEN** el sistema responde 422 con el error de la línea en `cantidadContada`, y el stock no cambia

#### Scenario: Venta con cuatro decimales
- **WHEN** se registra una venta de `1.2345` kg de un producto
- **THEN** el sistema responde 422 `LINEAS_INVALIDAS`, y no quedan la venta, su pago ni un movimiento de stock

### Requirement: Costos exactos en los ingresos
Un costo indicado con más de 4 decimales, sin contar ceros finales, MUST dar error en su línea y el ingreso no se confirma. Si la línea usa una presentación, el costo por unidad del producto SHALL calcularse dividiéndolo entre el factor y redondearse a 4 decimales. El costo que calcula el sistema al devolver o anular una venta no se rechaza por sus decimales.

#### Scenario: Costo con cinco decimales
- **WHEN** la línea 3 de un ingreso masivo tiene el costo `2.50001`
- **THEN** el sistema responde 422 con el error de la línea 3 en `costoUnitario`, y no confirma el ingreso

#### Scenario: Costo de una caja
- **WHEN** se ingresa 1 caja con factor 12 a 10.00
- **THEN** entran 12 unidades con costo 0.8333

#### Scenario: Anulación con costo no exacto
- **WHEN** se anula una venta de 3 unidades cuyo costo por unidad es 0.8333
- **THEN** la venta queda anulada y vuelven 3 unidades al stock
