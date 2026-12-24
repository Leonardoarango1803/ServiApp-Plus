## ADDED Requirements

### Requirement: Almacenes visibles por sede
El listado de almacenes SHALL devolver solo los almacenes de las sedes a las que el usuario tiene acceso y SHALL aceptar `sedeId` para filtrar por una sede. Indicar una sede sin acceso MUST responder 403 `SEDE_NO_PERMITIDA`. El detalle de un almacén de una sede sin acceso MUST responder 404, igual que un almacén inexistente. Un usuario con acceso a todas las sedes SHALL ver todos los almacenes.

#### Scenario: Almacenes de mi sede
- **WHEN** un usuario con `ALMACENES:VER` y acceso solo a "NORTE" lista los almacenes de una empresa con almacenes en "CENTRO" y "NORTE"
- **THEN** obtiene solo los almacenes de "NORTE"

#### Scenario: Filtro por una sede ajena
- **WHEN** ese usuario lista los almacenes con `sedeId` de "CENTRO"
- **THEN** recibe 403 `SEDE_NO_PERMITIDA`

#### Scenario: Detalle de un almacén de otra sede
- **WHEN** ese usuario consulta el detalle de un almacén de "CENTRO"
- **THEN** recibe 404, igual que si el almacén no existiera

#### Scenario: Dueño de la empresa
- **WHEN** un usuario con acceso a todas las sedes lista los almacenes
- **THEN** obtiene los almacenes de "CENTRO" y de "NORTE"

### Requirement: Stock de un producto por sede
La consulta de stock de un producto SHALL sumar y detallar solo los almacenes de las sedes a las que el usuario tiene acceso, y SHALL aceptar `sedeId` para limitarla a una sede. Indicar una sede sin acceso MUST responder 403 `SEDE_NO_PERMITIDA`.

#### Scenario: Stock de mi sede
- **WHEN** un usuario con acceso solo a "NORTE" consulta el stock de un producto con 10 unidades en la TIENDA de "NORTE" y 50 en un almacén de "CENTRO"
- **THEN** el sistema devuelve el total 10 y solo el detalle de "NORTE"

#### Scenario: Stock en una sede ajena
- **WHEN** ese usuario consulta el stock del producto con `sedeId` de "CENTRO"
- **THEN** recibe 403 `SEDE_NO_PERMITIDA`

### Requirement: Localización en otras sedes
La localización de un producto fuera de tienda SHALL detallar almacén y ubicación solo en las sedes a las que el usuario tiene acceso. Para las demás sedes SHALL indicar solo el total por sede (código y cantidad), para que el usuario pueda pedir un traslado. El mensaje de la disponibilidad y el error 422 `STOCK_INSUFICIENTE` de una venta MUST seguir la misma regla. Con acceso a todas las sedes, el detalle SHALL cubrir todas.

#### Scenario: Stock en otra sede
- **WHEN** un usuario con acceso solo a "NORTE" busca un producto con stock 0 en la TIENDA de "NORTE", 5 unidades en ALM-N1 de "NORTE" y 30 en ALM-01 Estante 4 de "CENTRO"
- **THEN** la respuesta detalla las 5 unidades en ALM-N1, indica 30 unidades en la sede "CENTRO" y no muestra ALM-01 ni su ubicación

#### Scenario: Venta sin stock con stock en otra sede
- **WHEN** ese usuario registra una venta del producto en "NORTE" por más de lo que hay en la TIENDA de "NORTE"
- **THEN** recibe 422 `STOCK_INSUFICIENTE`, que detalla el stock de "NORTE" e indica solo el total de "CENTRO"

## MODIFIED Requirements

### Requirement: Ubicaciones y sedes
Crear, editar, activar o desactivar una ubicación MUST exigir acceso de escritura a la sede de su almacén, como editar el almacén. Sin acceso, el sistema responde 403 `SEDE_NO_PERMITIDA` y no cambia nada. Listar las ubicaciones de un almacén o consultar una de ellas MUST exigir acceso a la sede del almacén; sin acceso, el sistema responde 404, igual que para un almacén inexistente.

#### Scenario: Ubicación en un almacén de otra sede
- **WHEN** un usuario con `ALMACENES:EDITAR` y acceso solo a "NORTE" crea una ubicación en un almacén de "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y no crea la ubicación

#### Scenario: Ubicaciones de un almacén de otra sede
- **WHEN** un usuario con `ALMACENES:VER` y acceso solo a "NORTE" lista las ubicaciones de un almacén de "CENTRO" o consulta una de ellas
- **THEN** recibe 404
