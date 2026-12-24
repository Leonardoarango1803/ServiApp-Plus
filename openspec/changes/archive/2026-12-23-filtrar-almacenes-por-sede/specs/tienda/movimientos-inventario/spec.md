## ADDED Requirements

### Requirement: Kárdex por sede
Sin almacén, el kárdex de un producto SHALL traer solo las líneas de los almacenes de las sedes a las que el usuario tiene acceso. Con un almacén de una sede sin acceso, o inexistente, MUST responder 404.

#### Scenario: Kárdex de mi sede
- **WHEN** un usuario con acceso solo a "NORTE" consulta el kárdex de un producto con movimientos en almacenes de "NORTE" y de "CENTRO", sin indicar almacén
- **THEN** obtiene solo las líneas de los almacenes de "NORTE"

#### Scenario: Kárdex de un almacén de otra sede
- **WHEN** ese usuario consulta el kárdex del producto en un almacén de "CENTRO"
- **THEN** recibe 404

### Requirement: Matriz de stock por sede
Sin almacén elegido, la matriz de stock de un modelo SHALL sumar solo los almacenes de las sedes a las que el usuario tiene acceso. Un almacén elegido de una sede sin acceso MUST rechazarse con 400 en `almacenId`, igual que un almacén inexistente.

#### Scenario: Matriz de mis sedes
- **WHEN** un usuario con acceso solo a "NORTE" consulta la matriz del "Polo básico" sin almacén, con 3 S Negro en "NORTE" y 10 S Negro en "CENTRO"
- **THEN** la celda S Negro muestra 3

#### Scenario: Matriz en un almacén de otra sede
- **WHEN** ese usuario consulta la matriz en un almacén de "CENTRO"
- **THEN** recibe 400 en `almacenId`

### Requirement: Detalle de un movimiento por sede
El detalle de un movimiento de inventario SHALL mostrar solo sus líneas de almacenes de las sedes a las que el usuario tiene acceso. Si ninguna de sus líneas es de esas sedes, MUST responder 404, igual que para un movimiento inexistente. Un usuario con acceso a todas las sedes SHALL ver todas las líneas.

#### Scenario: Movimiento de otra sede
- **WHEN** un usuario con acceso solo a "NORTE" consulta un ingreso registrado en un almacén de "CENTRO"
- **THEN** recibe 404

#### Scenario: Movimiento de mi sede
- **WHEN** ese usuario consulta un ingreso registrado en un almacén de "NORTE"
- **THEN** obtiene el movimiento con todas sus líneas
