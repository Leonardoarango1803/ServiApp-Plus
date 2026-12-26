# tienda/traslados-sedes Specification

## Purpose

Lleva la mercadería de una sede a otra con seguimiento: la sede de origen despacha, el stock queda en tránsito y la sede de destino confirma lo que recibió, con las diferencias registradas; una sede también puede pedir mercadería a otra.

## Requirements

### Requirement: Despacho de un traslado
Un usuario con INVENTARIO:TRASLADAR y acceso a la sede de origen SHALL despachar un traslado indicando un almacén activo de esa sede, otra sede activa de destino, una observación opcional y líneas con producto y cantidad. El traslado SHALL numerarse por sede de origen (`TR-<código de sede>-000001`) y quedar EN_TRANSITO. El stock MUST salir del almacén de origen en ese momento.

#### Scenario: Envío a otra sede
- **WHEN** la sede "CENTRO" despacha 20 unidades de "MART-01" desde su almacén principal a la sede "MIRAFLORES"
- **THEN** se crea el traslado TR-CENTRO-000001 EN_TRANSITO y el almacén de origen baja 20 unidades

#### Scenario: Misma sede
- **WHEN** se despacha un traslado cuyo destino es la misma sede de origen
- **THEN** recibe 400 y se indica usar una transferencia entre almacenes

### Requirement: Stock suficiente para despachar
El despacho de un traslado MUST rechazarse con 409 `STOCK_INSUFICIENTE`, indicando los productos que faltan, si deja stock negativo en el almacén de origen, salvo que la empresa tenga habilitado el parámetro de stock negativo. Un producto inactivo MUST NOT despacharse.

#### Scenario: Falta stock
- **WHEN** se despachan 30 unidades de un producto con 12 en el almacén de origen y stock negativo deshabilitado
- **THEN** recibe 409 `STOCK_INSUFICIENTE` con ese producto y no se despacha nada

### Requirement: Stock en tránsito
La mercadería de un traslado EN_TRANSITO MUST NOT contarse como disponible en ningún almacén ni en la tienda web. La consulta de disponibilidad de un producto SHALL mostrar aparte las cantidades en tránsito con su sede de destino, solo de los traslados cuya sede de origen o de destino es una de las sedes del usuario, igual que la consulta de traslados. El stock total de la empresa SHALL incluir todo lo que está en tránsito.

#### Scenario: Consulta en tránsito
- **WHEN** se consulta la disponibilidad de "MART-01" con 20 unidades en tránsito hacia "MIRAFLORES"
- **THEN** la respuesta muestra 20 en tránsito hacia "MIRAFLORES", que no suman al stock de ningún almacén

#### Scenario: Tránsito entre otras sedes
- **WHEN** un usuario con acceso solo a "NORTE" consulta la disponibilidad de "MART-01" con 20 unidades en tránsito de "CENTRO" hacia "MIRAFLORES"
- **THEN** la respuesta no muestra ese traslado y el stock total de la empresa incluye las 20 unidades

### Requirement: Recepción de un traslado
Un usuario con INVENTARIO:RECIBIR y acceso a la sede de destino SHALL recibir un traslado EN_TRANSITO indicando el almacén activo de su sede donde ingresa (por defecto su almacén TIENDA) y la cantidad recibida de cada línea. El stock recibido MUST ingresar a ese almacén y el traslado quedar RECIBIDO. Una cantidad recibida MUST NOT superar la despachada.

#### Scenario: Llegó completo
- **WHEN** "MIRAFLORES" recibe las 20 unidades de TR-CENTRO-000001 en su almacén TIENDA
- **THEN** su almacén TIENDA sube 20 unidades y el traslado queda RECIBIDO

#### Scenario: Más de lo enviado
- **WHEN** se intenta recibir 25 unidades de una línea despachada con 20
- **THEN** recibe 400 y el traslado sigue EN_TRANSITO

### Requirement: Diferencias en la recepción
Si una cantidad recibida es menor que la despachada, la recepción MUST exigir un motivo por línea (FALTANTE, DANADO u OTRO) y el traslado SHALL quedar RECIBIDO_CON_DIFERENCIAS. La diferencia SHALL salir del inventario como pérdida de traslado al costo promedio de la fecha del despacho, y quedar consultable por fecha, sede de origen y sede de destino.

#### Scenario: Llegaron rotos
- **WHEN** "MIRAFLORES" recibe 18 de 20 unidades con motivo DANADO
- **THEN** su almacén sube 18, el traslado queda RECIBIDO_CON_DIFERENCIAS y la pérdida de 2 unidades queda registrada con su costo

#### Scenario: Diferencia sin motivo
- **WHEN** se recibe 18 de 20 unidades sin motivo
- **THEN** recibe 400 y el traslado sigue EN_TRANSITO

### Requirement: Anulación de un traslado
Un usuario con INVENTARIO:TRASLADAR y acceso a la sede de origen SHALL anular un traslado EN_TRANSITO con un motivo. Su stock MUST volver al almacén de origen y el traslado quedar ANULADO. Un traslado recibido MUST NOT anularse; su corrección se hace con otro traslado.

#### Scenario: Envío cancelado
- **WHEN** "CENTRO" anula TR-CENTRO-000001 antes de que lo reciban
- **THEN** las 20 unidades vuelven al almacén de origen y el traslado queda ANULADO

#### Scenario: Ya recibido
- **WHEN** se intenta anular un traslado RECIBIDO
- **THEN** recibe 409 y el traslado no cambia

### Requirement: Kárdex y costo de los traslados
El despacho, la recepción, la diferencia y la anulación de un traslado SHALL aparecer en el kárdex de cada almacén afectado con el número del traslado como documento de origen. El traslado MUST mover la mercadería al costo promedio vigente y MUST NOT cambiar el costo promedio del producto.

#### Scenario: Kárdex del origen
- **WHEN** se consulta el kárdex de "MART-01" en el almacén principal de "CENTRO"
- **THEN** el despacho aparece como salida por traslado con el documento TR-CENTRO-000001

### Requirement: Solicitudes de mercadería
Un usuario con INVENTARIO:TRASLADAR y acceso a una sede SHALL pedir mercadería a otra sede con líneas de producto y cantidad. La solicitud queda PENDIENTE hasta que la sede de origen la atiende con un traslado (que MAY despachar cantidades distintas) y queda ATENDIDA, o la rechaza con un motivo y queda RECHAZADA. Quien la pidió MAY cancelarla mientras esté PENDIENTE.

#### Scenario: Pedido de reposición
- **WHEN** "MIRAFLORES" pide 50 unidades de "MART-01" a "CENTRO" y "CENTRO" despacha un traslado de 40 desde esa solicitud
- **THEN** la solicitud queda ATENDIDA, enlazada al traslado de 40 unidades

#### Scenario: Pedido rechazado
- **WHEN** "CENTRO" rechaza la solicitud con motivo "Sin stock"
- **THEN** la solicitud queda RECHAZADA con ese motivo y no se mueve stock

### Requirement: Consulta de traslados y solicitudes
Un usuario con INVENTARIO:VER SHALL listar los traslados y las solicitudes donde la sede de origen o de destino es una de sus sedes, filtrables por estado, sede y fechas, y ver el detalle con sus líneas, cantidades despachadas y recibidas, diferencias, usuarios y fechas.

#### Scenario: Pendientes de recibir
- **WHEN** un usuario de "MIRAFLORES" lista los traslados EN_TRANSITO
- **THEN** ve los traslados que van hacia "MIRAFLORES" y los que salieron de ella, y no los de otras sedes

### Requirement: Módulo de inventario
Los traslados y las solicitudes SHALL pertenecer al módulo INVENTARIO. Con el módulo inactivo, todas sus operaciones MUST rechazarse con acceso denegado.

#### Scenario: Sin inventario
- **WHEN** una empresa sin el módulo INVENTARIO intenta despachar un traslado
- **THEN** recibe acceso denegado

### Requirement: Costo reservado en los traslados
El costo unitario de cada línea de un traslado, el de su diferencia y el valor de las pérdidas SHALL entregarse solo a quien tiene INVENTARIO:COSTOS, en la lista, en el detalle, en la consulta de pérdidas y en la respuesta al despachar, recibir o anular. A los demás MUST NOT llegarles esos datos, ni en cero ni vacíos. Las cantidades, las diferencias y sus motivos SHALL llegar siempre.

#### Scenario: Recepción con faltante
- **WHEN** la encargada, sin INVENTARIO:COSTOS, recibe 8 de 10 unidades de un producto con costo 20.00 y anota que 2 llegaron dañadas
- **THEN** la respuesta muestra 10 enviadas, 8 recibidas, 2 de diferencia y el motivo, sin costos

#### Scenario: Pérdidas sin dinero
- **WHEN** la encargada consulta las pérdidas de sus traslados
- **THEN** ve las 2 unidades, sin su costo ni el total

#### Scenario: Pérdidas con el permiso
- **WHEN** un usuario con INVENTARIO:VER e INVENTARIO:COSTOS consulta esas pérdidas
- **THEN** ve las 2 unidades a 20.00, con un total de 40.00

### Requirement: Detalle de un traslado de otra sede
Consultar por su identificador un traslado que no sale de las sedes del usuario ni va hacia ellas MUST responder 404, igual que uno inexistente. Recibirlo o anularlo sin acceso SHALL seguir respondiendo 403 `SEDE_NO_PERMITIDA`.

#### Scenario: Traslado entre otras sedes
- **WHEN** un usuario con acceso solo a "NORTE" consulta un traslado de "CENTRO" a "MIRAFLORES"
- **THEN** recibe 404, con el mismo mensaje que un traslado inexistente

#### Scenario: Traslado hacia mi sede
- **WHEN** ese usuario consulta un traslado de "CENTRO" a "NORTE"
- **THEN** ve el detalle

### Requirement: Cantidades exactas en los traslados
Al despachar un traslado, pedir mercadería o recibirla, una cantidad con más de 3 decimales, sin contar ceros finales, MUST responder 400 `VALIDACION` con el error de su línea. El stock y el estado del traslado o de la solicitud no cambian.

#### Scenario: Despacho con cuatro decimales
- **WHEN** se despacha un traslado cuya línea 1 tiene la cantidad `2.0005`
- **THEN** recibe 400 con el error de la línea 1 en `cantidad`, y no se crea el traslado

#### Scenario: Solicitud que quedaría en cero
- **WHEN** se pide mercadería con la cantidad `0.0004`
- **THEN** recibe 400 con el error de la línea en `cantidad`, y no se crea la solicitud

#### Scenario: Recepción con cuatro decimales
- **WHEN** se recibe un traslado de 6 unidades indicando `5.9999` y un motivo de diferencia
- **THEN** recibe 400 con el error de la línea en `cantidadRecibida`, y el traslado sigue en tránsito
