# tienda/movimientos-inventario Specification

## Purpose
Registra toda entrada y salida de mercadería entre proveedores, almacenes, ubicaciones y clientes, deja un kárdex trazable por producto y permite cargar compras grandes de forma rápida.

## Requirements

### Requirement: Ingresos de mercadería
El sistema SHALL registrar ingresos con fecha, almacén destino, ubicación opcional, motivo (compra, devolución de cliente, inventario inicial, otro), documento de referencia y líneas de producto con cantidad y costo unitario. Un ingreso confirmado MUST aumentar el stock.

#### Scenario: Ingreso por compra
- **WHEN** se confirma un ingreso de 100 unidades de un producto al ALM-01 con costo 18.00
- **THEN** el stock del producto en ALM-01 aumenta en 100 y queda una entrada en su kárdex

### Requirement: Salidas de mercadería
El sistema SHALL registrar salidas con motivo (merma, consumo interno, devolución a proveedor, otro). Una salida MUST rechazarse si deja stock negativo, salvo que la empresa tenga habilitado el parámetro de stock negativo.

#### Scenario: Salida sin stock suficiente
- **WHEN** se registra una salida de 10 unidades de un producto con 4 unidades y el stock negativo está deshabilitado
- **THEN** el sistema rechaza la salida indicando el stock disponible

### Requirement: Transferencias entre almacenes y ubicaciones
El sistema SHALL registrar transferencias entre almacenes de una misma sede o entre ubicaciones de un mismo almacén, descontando del origen y sumando al destino en una sola operación atómica. Una transferencia entre almacenes de sedes distintas MUST rechazarse: con 403 `SEDE_NO_PERMITIDA` si el usuario no tiene acceso a las dos, y con 409 `TRASLADO_REQUERIDO` si lo tiene. La mercadería entre sedes se mueve con un traslado, que tiene despacho, tránsito y recepción.

#### Scenario: Reposición de tienda
- **WHEN** se transfieren 20 unidades de ALM-01 Estante 4 a TIENDA
- **THEN** ALM-01 Estante 4 disminuye en 20, TIENDA aumenta en 20 y ambos kárdex reflejan el movimiento

#### Scenario: Almacenes de sedes distintas
- **WHEN** alguien con acceso a las dos sedes intenta transferir 10 unidades del almacén de la sede "CENTRO" al almacén TIENDA de la sede "MIRAFLORES"
- **THEN** recibe 409 `TRASLADO_REQUERIDO` y el stock no cambia

#### Scenario: Transferencia a una sede sin acceso
- **WHEN** un usuario con acceso solo a "NORTE" transfiere de un almacén de "NORTE" a uno de "CENTRO"
- **THEN** recibe 403 `SEDE_NO_PERMITIDA` y el stock no cambia

### Requirement: Ajustes de inventario
El sistema SHALL registrar ajustes a partir de un conteo físico, guardando cantidad contada, cantidad del sistema, diferencia, motivo y usuario.

#### Scenario: Ajuste por conteo
- **WHEN** el conteo físico da 47 unidades y el sistema tiene 50
- **THEN** se registra un ajuste de -3 con motivo y el stock queda en 47

### Requirement: Kárdex
El sistema SHALL ofrecer el kárdex de cada producto por almacén y rango de fechas con cada movimiento, su tipo, cantidad, saldo resultante, usuario y documento de origen, y con su costo para quien tiene INVENTARIO:COSTOS. Los movimientos confirmados MUST NOT editarse ni eliminarse; solo pueden revertirse con un movimiento inverso.

#### Scenario: Reversión de ingreso
- **WHEN** se revierte un ingreso confirmado de 100 unidades
- **THEN** se crea un movimiento inverso de -100 que referencia al original y el original permanece intacto

### Requirement: Costo promedio
El sistema SHALL recalcular el costo promedio ponderado del producto con cada ingreso que tenga costo. Si el producto no tenía costo, el del ingreso MUST valer para todo su stock.

#### Scenario: Promedio tras dos compras
- **WHEN** un producto con 10 unidades a 10.00 recibe 10 unidades a 20.00
- **THEN** su costo promedio queda en 15.00

#### Scenario: Primer costo de un producto con stock
- **WHEN** un producto sin costo con 10 unidades recibe 5 unidades a 20.00
- **THEN** su costo promedio queda en 20.00

### Requirement: Ingreso masivo rápido
El sistema SHALL permitir registrar un ingreso con muchas líneas en una sola operación, desde una lista o un archivo CSV, identificando productos por código interno o código de barras. Las líneas MUST validarse individualmente y el ingreso solo se confirma si todas son válidas.

#### Scenario: Archivo con errores
- **WHEN** se carga un CSV de 200 líneas donde la línea 37 tiene un código inexistente
- **THEN** el sistema no confirma el ingreso y devuelve la lista de errores con número de línea y motivo

#### Scenario: Reenvío del mismo lote
- **WHEN** se envía dos veces el mismo ingreso masivo con la misma clave de idempotencia
- **THEN** el stock se incrementa una sola vez y la segunda respuesta devuelve el ingreso ya registrado

### Requirement: Ingreso por recepción de compra
Al aprobarse una recepción de compra, el sistema SHALL registrar un ingreso con motivo COMPRA al almacén de la recepción, con fecha de aprobación, referencia al número de la recepción y una línea por producto con la cantidad contada y su costo unitario. El ingreso MUST ser idempotente por recepción y MUST actualizar el kárdex y el costo promedio como cualquier ingreso. Una línea sin costo MUST usar el costo vigente del producto.

#### Scenario: Recepción aprobada
- **WHEN** se aprueba la recepción R-0012 con 114 POL-BL a 9.00 y 26 POL-DEP a 12.00 para el almacén de la tienda
- **THEN** el almacén recibe un ingreso COMPRA con referencia R-0012, el stock de ambos productos aumenta y su kárdex muestra la entrada

#### Scenario: Sin costo en la línea
- **WHEN** la recepción tiene 20 camisas varón escritas a mano, vinculadas a un producto con costo vigente 25.00
- **THEN** el ingreso registra las 20 camisas a 25.00

#### Scenario: Ingreso repetido
- **WHEN** el ingreso de la R-0012 se intenta registrar por segunda vez
- **THEN** el sistema devuelve el ingreso ya registrado sin volver a sumar stock

### Requirement: Stock de un modelo por atributos
Un usuario con INVENTARIO:VER SHALL consultar el stock de un modelo como una matriz: el primer atributo en filas, el segundo en columnas y, si hay un tercero, una matriz por cada uno de sus valores. Cada celda es el stock de la variante, sumando todos los almacenes o en uno elegido. La consulta incluye los totales por fila, por columna y del modelo, e indica las combinaciones que no existen o que están inactivas.

#### Scenario: Matriz talla por color
- **WHEN** se consulta el stock del "Polo básico" en el almacén TIENDA con 3 S Negro, 0 M Negro y 5 M Blanco
- **THEN** la matriz muestra esas cantidades, el total Negro 3, el total Blanco 5 y el total del modelo 8

### Requirement: Números acotados en el ingreso masivo por archivo
La cantidad y el costo de cada línea del archivo de ingreso masivo SHALL respetar el límite común de los números: hasta 30 dígitos significativos, escala entre −30 y 30 y hasta 100 caracteres. Una línea con un número fuera del límite MUST reportarse como error de esa línea, con su número y el campo, y el ingreso no se confirma.

#### Scenario: Cantidad con exponente enorme
- **WHEN** se carga un CSV cuya línea 2 tiene la cantidad `1E+999999999`
- **THEN** el sistema responde en menos de un segundo con el error de la línea 2 en `cantidad` y no confirma el ingreso

#### Scenario: Costo con exponente negativo enorme
- **WHEN** se carga un CSV cuya línea 3 tiene el costo `1E-999999999`
- **THEN** el sistema devuelve el error de la línea 3 y no confirma el ingreso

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

### Requirement: Separador y decimales del archivo de ingreso
El archivo de ingreso masivo SHALL usar un solo separador de columnas: punto y coma si aparece en la primera línea con texto, y coma en otro caso. Con punto y coma, los decimales SHALL aceptarse con punto o con coma. Con coma, solo con punto. En un archivo con punto y coma, un número que combina punto y coma, o que lleva una coma seguida de exactamente tres dígitos tras una parte entera distinta de cero, MUST dar error en su línea. Un número con un punto seguido de exactamente tres dígitos tras una parte entera distinta de cero MUST dar error también, si otro número del mismo archivo usa coma decimal. Una cantidad con más de tres decimales o un costo con más de cuatro MUST dar error, porque se guardaría otro valor.

#### Scenario: Decimal con coma
- **WHEN** se carga un archivo cuya única línea es `ACE-01;7,5`
- **THEN** entran 7.5 unidades de ACE-01, sin costo indicado

#### Scenario: Costo con coma
- **WHEN** se carga un archivo con la cabecera `codigo;cantidad;costo` y la línea `ACE-01;3;2,50`
- **THEN** entran 3 unidades a 2.50

#### Scenario: Archivo con coma
- **WHEN** se carga un archivo con la cabecera `codigo,cantidad,costo` y la línea `ACE-01,7.5,2.50`
- **THEN** entran 7.5 unidades a 2.50

#### Scenario: Número que podría ser de miles
- **WHEN** la línea 2 de un archivo con punto y coma tiene la cantidad `1,234`
- **THEN** el sistema responde 422 con el error de la línea 2 en `cantidad`, y no confirma el ingreso

#### Scenario: Punto en un archivo con coma decimal
- **WHEN** se carga un archivo cuya única línea es `ACE-01;1.234;2,50`
- **THEN** el sistema responde 422 con el error de la línea 1 en `cantidad`, y no confirma el ingreso

#### Scenario: Punto en un archivo sin coma decimal
- **WHEN** se carga un archivo cuya única línea es `ACE-01;1.250;2.50`
- **THEN** entran 1.25 unidades a 2.50

#### Scenario: Más decimales de los que se guardan
- **WHEN** la línea 1 de un archivo es `ACE-01;1,2345`
- **THEN** el sistema responde 422 con el error de la línea 1 en `cantidad`, y no confirma el ingreso

#### Scenario: Línea con otro separador
- **WHEN** la primera línea de un archivo es `ACE-01;3;2.50` y la segunda es `ACE-02,4,2.50`
- **THEN** el sistema responde 422 con el error de la línea 2 y no confirma el ingreso

### Requirement: Columnas del archivo de ingreso
Cada línea del archivo de ingreso masivo SHALL tener dos o tres columnas, y no más que la cabecera si la hay. La cabecera SHALL ser `codigo`, `cantidad` y, si está, `costo`, en ese orden, y con otra MUST responder 422. Una línea con datos en más columnas MUST dar error. Las columnas vacías al final SHALL aceptarse.

#### Scenario: Cabecera en otro orden
- **WHEN** se carga un archivo con la cabecera `codigo;costo;cantidad`
- **THEN** el sistema responde 422 con el error de la línea 1 y no confirma el ingreso

#### Scenario: Demasiadas líneas con error
- **WHEN** se carga un archivo con 10 001 líneas de una sola columna
- **THEN** el sistema responde 400 por el máximo de 10 000 líneas, sin listar cada error

#### Scenario: Más columnas que la cabecera
- **WHEN** se carga un archivo con la cabecera `codigo,cantidad` y la línea `ACE-01,7,5`
- **THEN** el sistema responde 422 con el error de la línea 2 y no confirma el ingreso

#### Scenario: Columnas vacías al final
- **WHEN** se carga un archivo con la línea `ACE-01;3;;`
- **THEN** entran 3 unidades de ACE-01, sin costo indicado

### Requirement: Movimientos en almacenes de otra sede
Un ingreso, una salida, una transferencia o un ajuste en un almacén de una sede sin acceso para el usuario MUST responder 403 `SEDE_NO_PERMITIDA` y no mover stock. Vale también para el ingreso masivo y por archivo. Si la sede está cerrada, MUST responder 409 `SEDE_INACTIVA`.

#### Scenario: Salida ajena
- **WHEN** un usuario con acceso solo a "NORTE" registra una merma en un almacén de "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y el stock no cambia

#### Scenario: Ajuste ajeno
- **WHEN** ese usuario ajusta un conteo en ese almacén
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA`, sin mostrar el stock del sistema

### Requirement: Reversión de movimientos de otra sede
Revertir un movimiento MUST exigir acceso a las sedes de todas sus líneas. Sin él, el sistema MUST responder 403 `SEDE_NO_PERMITIDA` y no revertir ninguna. Un movimiento sin líneas SHALL poder verlo y revertirlo solo quien tiene acceso a todas las sedes. Las reversiones que hace el sistema al anular una venta SHALL seguir igual.

#### Scenario: Reversión ajena
- **WHEN** un usuario con acceso solo a "NORTE" revierte un ingreso de "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y el movimiento sigue vigente

### Requirement: Repetición de movimientos de otra sede
Repetir una `Idempotency-Key` de inventario SHALL mostrar solo las líneas de las sedes del usuario. Si ninguna lo es, MUST responder 403 `SEDE_NO_PERMITIDA`, sin mostrar el movimiento ni registrar otro.

#### Scenario: Clave de otra sede
- **WHEN** un usuario con acceso solo a "NORTE" repite la clave de un ingreso de "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y no ve productos ni costos

### Requirement: Costo reservado en los movimientos
El costo unitario y el costo promedio de cada línea SHALL entregarse solo a quien tiene INVENTARIO:COSTOS, en el kárdex, en el detalle de un movimiento y en la respuesta de toda operación que lo registra o lo revierte. INVENTARIO:PRECIOS MUST NOT bastar. A los demás MUST NOT llegarles esos datos, ni en cero ni vacíos.

#### Scenario: Kárdex del almacenero
- **WHEN** el almacenero, con INVENTARIO:VER y sin INVENTARIO:COSTOS, consulta el kárdex de un producto con un ingreso de 10 unidades a 20.00
- **THEN** ve el ingreso de 10 y el saldo 10, sin el costo unitario ni el promedio

#### Scenario: Kárdex de quien pone precios
- **WHEN** un usuario con INVENTARIO:VER e INVENTARIO:PRECIOS, sin INVENTARIO:COSTOS, consulta ese kárdex
- **THEN** tampoco recibe el costo unitario ni el promedio

### Requirement: Ingreso con costo sin permiso para verlo
Un usuario con INVENTARIO:INGRESAR SHALL anotar el costo de un ingreso aunque no tenga INVENTARIO:COSTOS. El costo MUST guardarse y promediarse como el de cualquier ingreso. La respuesta MUST NOT traerlo, tampoco al repetir la solicitud con la misma clave.

#### Scenario: Almacenero anota lo que costó
- **WHEN** el almacenero ingresa 10 unidades a 20.00 de un producto que tenía 10 unidades a 10.00
- **THEN** la respuesta trae la cantidad y el saldo 20, sin costos, y quien administra ve el costo promedio 15.00

#### Scenario: Costo negativo
- **WHEN** el almacenero ingresa una línea con costo -1.00
- **THEN** el sistema responde con un error de validación en el costo de esa línea y no registra nada

### Requirement: Tope de líneas antes de procesar
El ingreso masivo y los ajustes de inventario SHALL admitir hasta 10 000 líneas. Con más, el sistema MUST responder 400 en `lineas` o en `conteos` antes de buscar códigos o tocar el stock.

#### Scenario: Ingreso masivo de 10 001 líneas
- **WHEN** un usuario envía un ingreso masivo con 10 001 líneas
- **THEN** el sistema responde 400 en `lineas` sin buscar ningún código

#### Scenario: Ajuste de 10 001 conteos
- **WHEN** un usuario envía un ajuste con 10 001 conteos
- **THEN** el sistema responde 400 en `conteos` y el stock no cambia

### Requirement: Reversión a mano solo de movimientos propios del inventario
Un usuario SHALL revertir a mano solo los movimientos registrados en el propio inventario: ingresos, salidas, transferencias y ajustes. Revertir a mano el movimiento de una venta, una devolución de venta, una recepción de compra o un traslado entre sedes (envío, recepción o anulación) MUST responder 422 `MOVIMIENTO_DE_DOCUMENTO` sin cambiar el stock, con un mensaje que diga cómo corregirlo. Un movimiento de una sede ajena MUST responder como hoy, sin decir de qué documento es.

#### Scenario: Movimiento de una venta
- **WHEN** un usuario revierte a mano la salida que registró la venta B001-00000045
- **THEN** el sistema responde 422 `MOVIMIENTO_DE_DOCUMENTO`, el stock no cambia, la venta sigue vigente y el mensaje dice que se anule la venta o se registre una devolución

#### Scenario: Devolución de venta
- **WHEN** un usuario revierte a mano el ingreso de una devolución de venta
- **THEN** el sistema responde 422 `MOVIMIENTO_DE_DOCUMENTO` y el mensaje dice que se corrija con un ajuste de inventario

#### Scenario: Ingreso de una recepción de compra aprobada
- **WHEN** un usuario revierte a mano el ingreso de una recepción de compra aprobada
- **THEN** el sistema responde 422 `MOVIMIENTO_DE_DOCUMENTO` y el mensaje dice que se corrija con un ajuste de inventario

#### Scenario: Envío de un traslado
- **WHEN** un usuario revierte a mano la salida que registró el envío de un traslado
- **THEN** el sistema responde 422 `MOVIMIENTO_DE_DOCUMENTO` y el mensaje dice que se anule el traslado si sigue en camino, o que se registre otro traslado o un ajuste si ya se recibió o se anuló

#### Scenario: Ingreso de la anulación de un traslado
- **WHEN** un usuario revierte a mano el ingreso que devolvió al origen la anulación de un traslado
- **THEN** el sistema responde 422 `MOVIMIENTO_DE_DOCUMENTO` y el stock no cambia

#### Scenario: Anulación de la venta
- **WHEN** se anula la venta B001-00000045
- **THEN** su salida se revierte como hoy

#### Scenario: Merma registrada a mano
- **WHEN** un usuario revierte a mano una salida por MERMA
- **THEN** el stock vuelve como hoy

### Requirement: Tope de celdas de la matriz de stock
Antes de armar la matriz de stock de un modelo, el sistema SHALL calcular su número de celdas: los valores usados del primer atributo, por los del segundo, por los del tercero, sin desborde. Si pasa de 5000, MUST responder 422 `MATRIZ_DEMASIADO_GRANDE` con la cantidad de celdas, sin armar la matriz.

#### Scenario: Matriz demasiado grande
- **WHEN** se consulta la matriz de un modelo cuyas variantes usan 20 tallas, 20 colores y 20 valores de un tercer atributo
- **THEN** el sistema responde 422 `MATRIZ_DEMASIADO_GRANDE` con 8000 celdas

#### Scenario: Matriz dentro del tope
- **WHEN** se consulta la matriz del "Polo básico", con 3 tallas y 2 colores
- **THEN** la matriz se arma como hoy

### Requirement: Una sola reversión por movimiento
Un movimiento MUST NOT revertirse más de una vez, aunque las solicitudes lleguen a la vez. La segunda SHALL responder 409 y no cambiar el stock.

#### Scenario: Dos reversiones a la vez
- **WHEN** dos personas revierten a la vez un ingreso de 10 unidades de un producto con 30
- **THEN** una recibe 201, la otra 409, y el stock queda en 20

### Requirement: Almacén que cambia durante un movimiento
Si la sede o el estado de un almacén cambia mientras se registra un movimiento en él, el sistema MUST responder 409 `ALMACEN_CAMBIO`, sin mover stock. Vale también para traslados, ventas y devoluciones.

#### Scenario: Mudanza simultánea
- **WHEN** un ingreso en un almacén vacío de "NORTE" espera a una mudanza que lo pasa a "CENTRO"
- **THEN** el ingreso responde 409 `ALMACEN_CAMBIO` y el almacén queda en "CENTRO" sin stock

#### Scenario: Ingreso que llega primero
- **WHEN** la mudanza de ese almacén espera a un ingreso de 5 unidades que ya empezó
- **THEN** el ingreso se registra, la mudanza responde 409 y el almacén sigue en "NORTE"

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
