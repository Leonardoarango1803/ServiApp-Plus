# tienda/almacenes-ubicaciones Specification

## Purpose
Modela dónde se guarda la mercadería: la tienda, el almacén principal y los secundarios, con una jerarquía de ubicaciones configurable por la empresa, para saber cuánto hay de cada producto y exactamente dónde encontrarlo.

## Requirements

### Requirement: Gestión de almacenes
El sistema SHALL permitir crear, editar y desactivar almacenes con código, nombre, tipo (TIENDA, PRINCIPAL, SECUNDARIO), sede y dirección. Cada sede MUST tener a lo más un almacén de tipo TIENDA activo. Un almacén MUST NOT crearse, reactivarse ni moverse a una sede inactiva (409 `SEDE_INACTIVA`), y la sede de un almacén con stock MUST NOT cambiarse.

#### Scenario: Almacén secundario
- **WHEN** se crea el almacén "ALM-02" de tipo SECUNDARIO
- **THEN** queda disponible para movimientos y consultas de stock

#### Scenario: Segunda tienda en la misma sede
- **WHEN** se crea otro almacén TIENDA activo en una sede que ya tiene uno
- **THEN** el sistema rechaza la operación

#### Scenario: Almacén en una sede cerrada
- **WHEN** se crea un almacén en una sede inactiva
- **THEN** recibe 409 `SEDE_INACTIVA`

#### Scenario: Mudar un almacén con stock
- **WHEN** se edita la sede de un almacén que tiene stock
- **THEN** el sistema rechaza el cambio e indica trasladar primero la mercadería

### Requirement: Niveles de ubicación configurables
Cada empresa SHALL definir los niveles de su jerarquía de ubicaciones (por ejemplo Zona → Estante/Góndola → Nivel → Posición) y sus nombres. Las ubicaciones MUST respetar el orden de niveles definido.

#### Scenario: Jerarquía personalizada
- **WHEN** una empresa define los niveles Pasillo → Góndola → Repisa
- **THEN** solo puede crear repisas dentro de góndolas y góndolas dentro de pasillos

### Requirement: Ubicaciones
El sistema SHALL permitir crear ubicaciones dentro de un almacén con código, nombre, nivel, ubicación padre y, de forma opcional, posición (x, y, z), dimensiones (ancho, alto, profundidad) y giro, para su representación en el plano del almacén. El código completo de la ubicación MUST ser único dentro del almacén.

#### Scenario: Ubicación con coordenadas
- **WHEN** se crea la góndola "G3" con posición (4, 0, 2) y dimensiones 1.2 × 1.8 × 0.5
- **THEN** la ubicación guarda esos valores y los devuelve al consultarla

#### Scenario: Ubicación sin coordenadas
- **WHEN** se crea una ubicación sin datos espaciales
- **THEN** la ubicación se crea correctamente y puede usarse para stock

### Requirement: Stock por almacén y ubicación
El sistema SHALL mantener el stock de cada producto por almacén y, cuando se indique, por ubicación. El stock MUST cambiar únicamente mediante movimientos de inventario.

#### Scenario: Consulta de stock por producto
- **WHEN** se consulta el stock de un producto con 10 unidades en TIENDA y 50 en ALM-02 estante E4
- **THEN** el sistema devuelve el total 60 y el detalle por almacén y ubicación

### Requirement: Localización de producto fuera de tienda
Cuando un producto no tiene stock en el almacén TIENDA, la consulta de disponibilidad SHALL indicar los almacenes y ubicaciones donde sí hay stock, ordenados por cantidad.

#### Scenario: Producto agotado en tienda
- **WHEN** se busca un producto con stock 0 en TIENDA y 30 unidades en ALM-01, Zona B, Estante 4, Nivel 2
- **THEN** la respuesta indica que no hay en tienda y que hay 30 unidades en ALM-01, Zona B, Estante 4, Nivel 2

### Requirement: Alerta de stock mínimo
El sistema SHALL listar los productos cuyo stock total o en TIENDA está por debajo de su stock mínimo. La lista SHALL aceptar `sedeId` para evaluar solo los almacenes de esa sede y, sin él, limitarse a los almacenes de las sedes a las que el usuario tiene acceso. Lo que está en tránsito MUST NOT contarse en el stock de ninguna sede.

#### Scenario: Producto bajo mínimo
- **WHEN** un producto con stock mínimo 20 tiene 15 unidades en total
- **THEN** aparece en la lista de productos bajo mínimo con la cantidad faltante 5

#### Scenario: Bajo mínimo en una sede
- **WHEN** un producto con stock mínimo 20 tiene 30 unidades en "CENTRO" y 5 en "MIRAFLORES", y se consulta la lista de "MIRAFLORES"
- **THEN** aparece con la cantidad faltante 15

### Requirement: Datos espaciales de una ubicación
La posición de una ubicación SHALL medirse en metros desde su ubicación padre, o desde la esquina del almacén si es de primer nivel, y su giro en grados sobre el eje vertical. La posición (x, y, z) y las dimensiones (ancho, alto, profundidad) MUST indicarse completas u omitirse completas, con los límites del plano del almacén.

#### Scenario: Posición incompleta
- **WHEN** se crea una ubicación con x y z pero sin y
- **THEN** el sistema responde 400 `VALIDACION` en `espacio.y`

### Requirement: Edición de una ubicación
Un usuario con `ALMACENES:EDITAR` SHALL cambiar el nombre, la posición, las dimensiones y el giro de una ubicación, con los mismos límites que el plano del almacén. El código, el nivel y la ubicación padre MUST NOT cambiar, porque el stock y el kardex dependen de ellos: para reubicar la mercadería se crea otra ubicación y se transfiere.

#### Scenario: Girar una góndola
- **WHEN** se cambia el giro de "G3" a 90
- **THEN** la ubicación guarda el giro y sus repisas conservan su posición relativa

#### Scenario: Cambiar el padre
- **WHEN** se envía otra ubicación padre al editar "R1"
- **THEN** el sistema responde 400 `VALIDACION` en `padreId` y la ubicación queda como estaba

### Requirement: Ubicaciones y sedes
Crear, editar, activar o desactivar una ubicación MUST exigir acceso de escritura a la sede de su almacén, como editar el almacén. Sin acceso, el sistema responde 403 `SEDE_NO_PERMITIDA` y no cambia nada. Listar las ubicaciones de un almacén o consultar una de ellas MUST exigir acceso a la sede del almacén; sin acceso, el sistema responde 404, igual que para un almacén inexistente.

#### Scenario: Ubicación en un almacén de otra sede
- **WHEN** un usuario con `ALMACENES:EDITAR` y acceso solo a "NORTE" crea una ubicación en un almacén de "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y no crea la ubicación

#### Scenario: Ubicaciones de un almacén de otra sede
- **WHEN** un usuario con `ALMACENES:VER` y acceso solo a "NORTE" lista las ubicaciones de un almacén de "CENTRO" o consulta una de ellas
- **THEN** recibe 404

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

### Requirement: Edición de almacenes de otra sede
Editar, activar o desactivar un almacén de una sede sin acceso para el usuario MUST responder 403 `SEDE_NO_PERMITIDA` y no cambiar nada. Cambiar un almacén de sede MUST exigir acceso a la sede actual y a la nueva, también si otra persona lo muda a la vez.

#### Scenario: Desactivar un almacén ajeno
- **WHEN** un usuario con acceso solo a "NORTE" desactiva un almacén de "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y el almacén sigue activo

#### Scenario: Traerse un almacén ajeno
- **WHEN** ese usuario edita un almacén vacío de "CENTRO" para pasarlo a "NORTE"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y el almacén sigue en "CENTRO"

### Requirement: Niveles de ubicación de toda la empresa
Cambiar los niveles de ubicación MUST exigir acceso a todas las sedes. Sin él, el sistema MUST responder 403 `SEDE_NO_PERMITIDA`. Consultarlos SHALL seguir permitido.

#### Scenario: Usuario de una sede
- **WHEN** un usuario con ALMACENES:EDITAR y acceso solo a "NORTE" cambia los niveles
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y los niveles no cambian

### Requirement: Mudanza con traslados en camino
Cambiar de sede un almacén del que salió un traslado que sigue EN_TRANSITO MUST responder 409 y no cambiarlo. El error SHALL indicar que primero se reciba o se anule el traslado.

#### Scenario: Almacén vaciado por un traslado
- **WHEN** un almacén de "CENTRO" despachó todo su stock a "MIRAFLORES" y se intenta pasar a "NORTE" antes de la recepción
- **THEN** el sistema responde 409 y el almacén sigue en "CENTRO"

#### Scenario: Traslado ya recibido
- **WHEN** "MIRAFLORES" recibe ese traslado y se repite la mudanza
- **THEN** el almacén pasa a "NORTE"

### Requirement: Almacenes durante el cierre de una sede
Cerrar una sede a la vez que se crea, muda o reactiva un almacén MUST NOT deshacer la mudanza ni dejar un almacén activo en la sede cerrada. La operación que llega después SHALL ver el resultado de la primera.

#### Scenario: Mudanza que sale de la sede
- **WHEN** el cierre de "SUR" espera a una mudanza que pasa un almacén de "SUR" a "NORTE"
- **THEN** "SUR" queda cerrada y el almacén queda activo en "NORTE"

#### Scenario: Mudanza que entra a la sede
- **WHEN** la mudanza de un almacén de "NORTE" a "SUR" espera al cierre de "SUR"
- **THEN** la mudanza responde 409 `SEDE_INACTIVA` y el almacén sigue activo en "NORTE"
