# tienda/movimientos-inventario (delta)

## ADDED Requirements

### Requirement: Lista de productos con stock
El sistema SHALL ofrecer a quien tiene INVENTARIO:VER una lista paginada de tarjetas, una por producto suelto y una por modelo, para una sede que el usuario puede ver. Cada tarjeta MUST traer código, nombre, unidad, categoría, si está activa, precio en la sede o la marca de sin precio, foto principal, stock en la tienda, stock en toda la sede, stock mínimo y si está por reponer. Un modelo MUST sumar el stock de sus variantes, con las variantes en negativo contadas como 0, y decir cuántas variantes tiene. La respuesta MUST NOT traer costos ni márgenes. Los filtros de categoría con subcategorías, estado, por reponer y sin precio MUST aplicarse antes de paginar.

#### Scenario: Producto con stock en la tienda y en el almacén
- **WHEN** un almacenero sin VENTAS:CREAR pide la lista de la sede NORTE, donde un polo tiene 5 unidades en la tienda y 20 en el almacén
- **THEN** la tarjeta del polo trae stock en la tienda 5 y en la sede 25, su precio y su foto, sin costo

#### Scenario: Modelo con variantes
- **WHEN** un modelo tiene la talla S con 3 unidades, la M con 2 y la L con -1
- **THEN** sale una sola tarjeta del modelo con stock 5 y 3 variantes

#### Scenario: Por reponer
- **WHEN** se filtra por reponer en una sede donde solo una gorra tiene stock 2 y mínimo 5
- **THEN** la lista trae solo la gorra, con total 1

#### Scenario: Esperan precio
- **WHEN** se filtra por sin precio
- **THEN** cada tarjeta trae el precio vacío, quién la creó y cuándo

#### Scenario: Código leído con el lector
- **WHEN** se busca con el código de barras exacto de un producto
- **THEN** la respuesta trae ese producto y `exacto` verdadero

#### Scenario: Variante leída con el lector
- **WHEN** se busca con el código de barras de la talla M de un modelo
- **THEN** la respuesta trae una tarjeta PRODUCTO de esa variante, con su nombre completo y el id de su modelo

#### Scenario: Producto que ya no se vende
- **WHEN** se busca con el código exacto de un producto inactivo, pidiendo los activos
- **THEN** la lista llega vacía

#### Scenario: Sede que no puede ver
- **WHEN** un usuario de la sede CENTRO pide la lista de la sede NORTE
- **THEN** el sistema responde 403
