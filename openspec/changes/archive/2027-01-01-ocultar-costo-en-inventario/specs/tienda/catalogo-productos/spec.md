## MODIFIED Requirements

### Requirement: Margen sobre costo
El sistema SHALL calcular el margen de cada producto a partir de su costo y precio base. SHALL mostrarlo, y advertir cuando el precio base es menor que el costo, a quien puede ver el costo en la ficha.

#### Scenario: Precio por debajo del costo
- **WHEN** quien administra guarda un producto con costo 18.00 y precio base 15.00
- **THEN** el producto se guarda y la respuesta incluye una advertencia de margen negativo

#### Scenario: Advertencia para quien no ve costos
- **WHEN** un usuario con INVENTARIO:VER, sin INVENTARIO:COSTOS ni INVENTARIO:PRECIOS, consulta ese producto
- **THEN** recibe el precio 15.00, sin advertencia

## ADDED Requirements

### Requirement: Costo reservado en la ficha
El costo y el margen de un producto, y el costo de un modelo, SHALL entregarse solo a quien tiene INVENTARIO:COSTOS o INVENTARIO:PRECIOS. A los demás MUST NOT llegarles esos datos, ni en cero ni vacíos, en ninguna respuesta que traiga un producto o un modelo: búsqueda, ficha, alta, edición, cambio de estado y variantes. El precio y los demás datos no cambian.

#### Scenario: Cajero busca un producto
- **WHEN** el cajero, con INVENTARIO:VER y sin los otros dos permisos, busca "MART-01", con costo 18.00 y precio 25.00
- **THEN** recibe el código, el nombre y el precio 25.00, sin costo ni margen

#### Scenario: Variantes de un modelo
- **WHEN** el cajero consulta el modelo "POLO-BAS", con costo 22.00 y 6 variantes
- **THEN** ni el modelo ni sus variantes traen el costo ni el margen

#### Scenario: Almacenero edita la descripción
- **WHEN** el almacenero, con INVENTARIO:EDITAR y sin los otros dos permisos, cambia la descripción de "MART-01"
- **THEN** la respuesta no trae el costo ni el margen, y el producto conserva su costo 18.00

#### Scenario: Quien pone precios
- **WHEN** un usuario con INVENTARIO:VER e INVENTARIO:PRECIOS, sin INVENTARIO:COSTOS, consulta "MART-01"
- **THEN** recibe el costo 18.00 y el margen 7.00
