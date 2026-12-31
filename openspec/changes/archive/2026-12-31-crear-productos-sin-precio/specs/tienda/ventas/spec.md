## ADDED Requirements

### Requirement: Productos sin precio en una venta
Una venta detallada o su cálculo previo con un producto que no tiene precio base ni precio propio en la sede MUST rechazarse con 422 `PRODUCTO_SIN_PRECIO`, indicando el producto, aunque la línea traiga un precio escrito. MUST NOT registrarse la venta, el pago ni la salida de stock.

#### Scenario: Venta de un producto sin precio
- **WHEN** se registra la venta de una "GORRA-01" sin precio
- **THEN** el sistema responde 422 `PRODUCTO_SIN_PRECIO` y el stock no cambia

#### Scenario: Precio escrito a mano
- **WHEN** se registra esa venta con un precio unitario de 25.00
- **THEN** el sistema responde 422 `PRODUCTO_SIN_PRECIO`

#### Scenario: Precio solo en una sede
- **WHEN** "GORRA-01" no tiene precio base y tiene precio propio 28.00 en la sede "AEROPUERTO"
- **THEN** se vende a 28.00 en "AEROPUERTO" y se rechaza en las demás sedes
