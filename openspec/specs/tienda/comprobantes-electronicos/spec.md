# tienda/comprobantes-electronicos Specification

## Purpose
Emite y reporta a SUNAT, por el proveedor de la empresa, los comprobantes de sus ventas (boletas, facturas y notas de crédito), con importes que cuadran con lo vendido, y los deja consultables y descargables para la empresa y su contador.

## Requirements
### Requirement: Comprobante pedido en la venta
Con el módulo `FACTURACION` activo, una venta detallada (de mostrador o de un pedido web) SHALL indicar el comprobante que pide: `BOLETA` (por defecto) o `FACTURA`. En la forma de emisión `A_PEDIDO`, la venta puede no pedir comprobante.

#### Scenario: Factura a un cliente con RUC
- **WHEN** se confirma una venta con factura para el cliente con RUC 20512345678
- **THEN** la venta queda con la siguiente factura de la serie F de su sede, a nombre de ese cliente

### Requirement: Numeración del comprobante
Al confirmarse la venta, el sistema SHALL crear su comprobante en la misma operación, en estado `PENDIENTE`, con la serie activa de su sede para ese tipo y el siguiente correlativo, sin huecos ni repeticiones aunque se confirmen ventas a la vez. El envío al proveedor ocurre después y MUST NOT demorar la venta ni hacerla fallar.

#### Scenario: Boleta sin cliente
- **WHEN** en la sede Centro, con la serie B001 en 41, se confirma una venta de 25.00 sin cliente
- **THEN** la venta queda con la boleta B001-42 `PENDIENTE` para "Clientes varios"

#### Scenario: Ventas simultáneas
- **WHEN** dos cajas de la sede Centro confirman una boleta a la vez con la serie B001 en 42
- **THEN** una venta queda con B001-43 y la otra con B001-44

### Requirement: Reglas del comprobante pedido
El sistema MUST rechazar la venta, sin registrarla, cuando el comprobante pedido no cumple las reglas:
- Una factura exige un cliente con RUC válido de 11 dígitos (422 `CLIENTE_SIN_RUC`).
- Una boleta de más de S/ 700.00 exige un cliente identificado con DNI, RUC u otro documento (422 `COMPRADOR_REQUERIDO`).
- Una empresa cuyo régimen vigente en la fecha de la venta es NRUS MUST NOT emitir facturas (422 `FACTURA_NO_PERMITIDA`).

#### Scenario: Factura sin RUC
- **WHEN** se pide factura para un cliente identificado con DNI
- **THEN** el sistema rechaza la venta con 422 `CLIENTE_SIN_RUC`

#### Scenario: Boleta grande sin comprador
- **WHEN** se confirma sin cliente una venta de 850.00 con boleta
- **THEN** el sistema rechaza la venta con 422 `COMPRADOR_REQUERIDO`

#### Scenario: Bodega en el NRUS
- **WHEN** una empresa en el NRUS pide factura en una venta
- **THEN** el sistema rechaza la venta con 422 `FACTURA_NO_PERMITIDA`

### Requirement: Venta sin facturación lista
Si al confirmar una venta que debe llevar comprobante la empresa no tiene una cuenta activa del proveedor o la sede no tiene serie activa para el tipo pedido, la venta SHALL registrarse sin comprobante y quedar en la lista de ventas por emitir. Un usuario con `FACTURACION:EMITIR` SHALL emitir después su comprobante desde la venta, dentro del plazo de envío.

#### Scenario: Sede sin serie de boletas
- **WHEN** se confirma una venta en la sede Norte, que no tiene serie de boletas
- **THEN** la venta se registra y aparece en las ventas por emitir

### Requirement: Tienda que aún no factura electrónicamente
Mientras la empresa no haya conectado nunca una cuenta del proveedor, la facturación MUST NOT intervenir en sus ventas: no aplica las reglas del comprobante pedido, no deja ventas por emitir y no genera avisos. Desde la primera cuenta conectada, aunque después se elimine, rigen todos los requisitos de comprobantes.

#### Scenario: Bodega con el módulo sin configurar
- **WHEN** una empresa con el módulo `FACTURACION` activo y sin ninguna cuenta conectada confirma sin cliente una venta de 850.00
- **THEN** la venta se registra sin comprobante y no aparece en las ventas por emitir

### Requirement: Importe de cada línea
Los precios de venta incluyen IGV. Cada línea del comprobante SHALL tomar la afectación de su producto. En una línea gravada, el valor de venta es el importe dividido entre 1 más la tasa `TASA_IGV` vigente en la fecha de emisión, y el IGV es la diferencia. En una exonerada o inafecta, el valor es el importe y su IGV es cero.

#### Scenario: Venta con gravado y exonerado
- **WHEN** con la tasa 0.18 se vende una gaseosa gravada a 5.90 y un kilo de arroz exonerado a 4.20
- **THEN** el comprobante muestra operaciones gravadas 5.00, IGV 0.90, operaciones exoneradas 4.20 y total 10.10

### Requirement: Descuentos y cargos en el comprobante
Los descuentos de línea SHALL reducir su línea. El descuento del cupón y los descuentos que no son de una línea SHALL repartirse entre las líneas en proporción a su importe. El cargo de envío SHALL ser una línea de servicio gravada.

#### Scenario: Cupón repartido
- **WHEN** una venta de dos productos gravados de 60.00 y 40.00 usa un cupón de 10.00
- **THEN** las líneas quedan en 54.00 y 36.00, y el total del comprobante es 90.00

### Requirement: Totales del comprobante
El comprobante SHALL totalizar por separado las operaciones gravadas, exoneradas e inafectas, el IGV y el total, con dos decimales. Su total MUST ser igual al total de la venta: la diferencia de redondeo se ajusta en la línea de mayor importe.

#### Scenario: Redondeo
- **WHEN** se venden tres productos gravados de 3.33 cada uno
- **THEN** el comprobante suma 9.99, igual que la venta, y la suma de sus valores de venta más su IGV da 9.99

### Requirement: Factura al crédito
Una factura de una venta con pago a cuenta SHALL emitirse con forma de pago crédito, con el monto pendiente y una cuota que vence en la fecha del documento por cobrar. Si todo se pagó en el acto, la forma de pago es contado.

#### Scenario: Factura con parte a cuenta
- **WHEN** se confirma una venta con factura de 500.00, con 200.00 en efectivo y 300.00 a cuenta que vence el 2027-02-15
- **THEN** la factura sale al crédito por 300.00 con una cuota de 300.00 al 2027-02-15

### Requirement: Emisión manual
Un usuario con `FACTURACION:EMITIR` SHALL emitir una boleta o una factura sin venta detallada, con sede, cliente, fecha de emisión y líneas (descripción, producto opcional, unidad, cantidad, precio con IGV y afectación, gravado si no se indica). La fecha MUST NOT ser futura ni estar fuera del plazo de envío. Aplica las mismas reglas de comprobante y de importes que una venta.

#### Scenario: Fecha futura
- **WHEN** se emite un comprobante manual con la fecha de mañana
- **THEN** el sistema responde 400 `VALIDACION`

### Requirement: Comprobante manual sin efectos en la operación
Un comprobante manual MUST NOT mover stock, caja, cuentas por cobrar ni los reportes de ventas.

#### Scenario: Tienda en modo de reporte diario
- **WHEN** una tienda en modo REPORTE_DIARIO emite una factura manual de 2 polos a 35.00 para un cliente con RUC
- **THEN** se crea la factura `PENDIENTE` por 70.00, y el stock, la caja y el reporte diario no cambian

### Requirement: Estados del comprobante
Cada comprobante SHALL estar en uno de estos estados: `PENDIENTE` (sin respuesta del proveedor), `ENVIADO` (recibido por el proveedor, con la respuesta en curso), `ACEPTADO` o `ACEPTADO_CON_OBSERVACIONES` (válido), `RECHAZADO` (no válido, con el código y el mensaje del proveedor) o `ANULADO` (dado de baja). Cada cambio de estado SHALL quedar en su historial.

#### Scenario: Aceptación con observaciones
- **WHEN** el proveedor acepta una factura con una observación
- **THEN** la factura queda `ACEPTADO_CON_OBSERVACIONES`, con la observación en su historial

### Requirement: Reintentos de envío
Si el proveedor no responde o falla al comunicarse, el comprobante SHALL seguir `PENDIENTE`, registrar el intento y reintentarse solo, con espera creciente entre intentos. Un usuario con `FACTURACION:EMITIR` SHALL poder reenviarlo de inmediato.

#### Scenario: Proveedor caído
- **WHEN** el proveedor no responde al enviar la factura F001-120
- **THEN** la factura sigue `PENDIENTE` con el intento registrado, y el siguiente reintento la deja `ACEPTADO` cuando el proveedor responde

### Requirement: Comprobante rechazado
Un comprobante `RECHAZADO` es final: su correlativo queda usado y su venta queda sin comprobante válido. Después de corregir los datos, un usuario con `FACTURACION:EMITIR` SHALL emitir un comprobante nuevo para la misma venta, con un correlativo nuevo.

#### Scenario: Rechazo y nuevo comprobante
- **WHEN** la factura F001-121 de una venta queda `RECHAZADA` y se corrige el cliente
- **THEN** se emite para la misma venta la factura F001-122, y F001-121 sigue en la lista como rechazada

### Requirement: Plazo de envío
Un comprobante SHALL quedar aceptado dentro del plazo de envío desde su fecha de emisión: el parámetro global `PLAZO_ENVIO_COMPROBANTES_DIAS` (3 por defecto, de 1 a 7). Un comprobante fuera de plazo se sigue intentando enviar y queda marcado como fuera de plazo.

#### Scenario: Factura fuera de plazo
- **WHEN** una factura emitida hace 4 días sigue `PENDIENTE` con el plazo de 3 días
- **THEN** la factura se sigue reintentando y aparece marcada como fuera de plazo

### Requirement: Resumen diario de boletas
Cuando el proveedor espera que la plataforma arme el resumen diario, las boletas y sus notas de crédito MUST NOT enviarse una por una. El sistema SHALL armar cada día el resumen de las boletas y notas de crédito de boleta emitidas la víspera, y de las boletas dadas de baja, y enviarlo. Un usuario con `FACTURACION:EMITIR` SHALL poder enviar antes el resumen de una fecha.

#### Scenario: Resumen del día
- **WHEN** el 2027-03-10 se emitieron las boletas B001-200 a B001-260 y la nota de crédito BC01-5
- **THEN** el 2027-03-11 se envía un resumen con esos 62 comprobantes

### Requirement: Resultado del resumen diario
El proveedor responde al resumen con un ticket, que el sistema SHALL consultar hasta tener el resultado. Al aceptarse, sus boletas y notas quedan `ACEPTADO`, y las boletas dadas de baja quedan `ANULADO`. Al rechazarse, vuelven a `PENDIENTE` para el siguiente resumen.

#### Scenario: Ticket sin respuesta
- **WHEN** el proveedor devuelve un ticket y todavía no tiene el resultado
- **THEN** el resumen queda `ENVIADO` y el sistema vuelve a consultar su ticket más tarde

#### Scenario: Resumen aceptado
- **WHEN** el proveedor acepta el resumen del 2027-03-10
- **THEN** las boletas B001-200 a B001-260 y la nota BC01-5 quedan `ACEPTADO`

### Requirement: Comunicación de baja
Un usuario con `FACTURACION:EMITIR` SHALL dar de baja, con un motivo, un comprobante `ACEPTADO` sin notas de crédito aceptadas ni en curso (`PENDIENTE` o `ENVIADO`), dentro de los días del parámetro global `PLAZO_BAJA_COMPROBANTES_DIAS` (7 por defecto) desde su emisión. Si no, responde 422 `BAJA_NO_PERMITIDA` y el comprobante se corrige con una nota de crédito. Una factura se da de baja por comunicación de baja, con ticket; una boleta, en el siguiente resumen diario o como lo haga su proveedor.

#### Scenario: Baja fuera de plazo
- **WHEN** se intenta dar de baja una factura emitida hace 10 días con el plazo de 7
- **THEN** el sistema responde 422 `BAJA_NO_PERMITIDA`

### Requirement: Efecto de la baja
Al aceptarse la baja, el comprobante SHALL quedar `ANULADO` y su venta sin comprobante válido, para emitir otro. La baja MUST NOT anular la venta.

#### Scenario: Boleta en vez de factura
- **WHEN** se dio de baja la boleta B001-300 porque el cliente pedía factura, y la baja fue aceptada
- **THEN** B001-300 queda `ANULADO`, la venta sigue vigente y se emite para ella la factura F001-130

### Requirement: Nota de crédito por anulación
Al anular una venta que tiene un comprobante `PENDIENTE`, `ENVIADO` o aceptado, el sistema SHALL emitir una nota de crédito por anulación de la operación, por el total, con la serie de notas de crédito de su sede para el tipo del comprobante, referida a él. Una venta cuyo comprobante está rechazado o dado de baja se anula sin nota de crédito.

#### Scenario: Anulación de una venta con boleta aceptada
- **WHEN** se anula la venta de la boleta B001-42, aceptada por 25.00
- **THEN** se emite la nota de crédito BC01-6 por 25.00, por anulación, referida a B001-42

### Requirement: Orden de envío de las notas de crédito
Una nota de crédito MUST enviarse solo después de que su comprobante quede aceptado. Si su comprobante queda rechazado, la nota no se envía y queda `ANULADO`.

#### Scenario: Anulación antes del envío
- **WHEN** se anula una venta cuya factura sigue `PENDIENTE`
- **THEN** la nota de crédito queda `PENDIENTE` y se envía recién cuando la factura queda aceptada

### Requirement: Nota de crédito por devolución
Al registrar la devolución parcial de una venta con comprobante, el sistema SHALL emitir una nota de crédito por devolución por ítem, con las líneas y cantidades devueltas y sus importes, calculados como en el comprobante original, con sus descuentos repartidos. La suma de las notas de crédito de un comprobante MUST NOT superar su total.

#### Scenario: Devolución de un polo
- **WHEN** se devuelve 1 de los 3 polos de 35.00 de la factura F001-130
- **THEN** se emite una nota de crédito por devolución de 35.00 referida a F001-130, con esa línea

### Requirement: Consulta de comprobantes
Un usuario con `FACTURACION:CONSULTAR` SHALL listar los comprobantes, del más reciente al más antiguo y paginados, filtrando por fechas, sede, tipo, serie y número, estado, cliente y venta, y ver las ventas por emitir. Un usuario sin acceso a todas las sedes solo ve los comprobantes de sus sedes; el de otra sede responde 404.

#### Scenario: Comprobante de otra sede
- **WHEN** un usuario con acceso solo a la sede Norte abre una boleta de la sede Centro
- **THEN** el sistema responde 404

### Requirement: Detalle de un comprobante
El detalle SHALL mostrar emisor, cliente, líneas, importes, forma de pago, referencias, historial de estados, y los datos para la representación impresa: el hash y el texto del código QR.

#### Scenario: Datos para imprimir
- **WHEN** se consulta el detalle de la boleta B001-42 aceptada
- **THEN** la respuesta trae su hash y el texto del QR con el RUC del emisor, el tipo, la serie, el número, el IGV, el total, la fecha y el documento del cliente

### Requirement: Descarga de archivos
Un usuario con `FACTURACION:CONSULTAR` SHALL descargar el XML firmado, la constancia de recepción y el PDF de un comprobante, cuando el proveedor los entregó; si no, responde 404. Los archivos SHALL guardarse en el almacenamiento privado de la empresa y entrar en sus respaldos.

#### Scenario: Constancia de una factura aceptada
- **WHEN** se descarga la constancia de la factura F001-122 aceptada
- **THEN** se recibe el archivo que devolvió el proveedor

### Requirement: Registro de ventas del mes
Un usuario con `FACTURACION:CONSULTAR` SHALL descargar en CSV los comprobantes de un mes: fecha, tipo, serie, número, documento y nombre del cliente, operaciones gravadas, exoneradas e inafectas, IGV, total, estado y, en las notas de crédito, el comprobante al que se refieren. Las notas de crédito van con importes negativos, y los comprobantes anulados o rechazados aparecen con su estado e importes en cero, porque no tienen efecto tributario. Los comprobantes de prueba MUST NOT incluirse.

#### Scenario: Registro de marzo
- **WHEN** el contador descarga el registro de ventas de 2027-03
- **THEN** recibe un CSV con todos los comprobantes emitidos en marzo, con sus importes por afectación y su estado, y los anulados con importes en cero

### Requirement: Memoria acotada del proveedor simulado
El proveedor simulado de facturación SHALL guardar hasta 10 000 tickets de resúmenes y bajas. Al pasar ese número, MUST descartar los más antiguos. Consultar un ticket descartado responde como un ticket que no existe.

#### Scenario: Ticket número 10 001
- **WHEN** el proveedor simulado recibe el ticket número 10 001
- **THEN** descarta el más antiguo y guarda el nuevo

### Requirement: Respuesta del proveedor siempre guardada
El tiempo máximo de espera entre operaciones MUST NOT cancelar el registro de la respuesta del proveedor al envío de un comprobante, un resumen o una baja. La consulta de un ticket SHALL poder cortarse y repetirse.

#### Scenario: Rechazo con la venta ocupada
- **WHEN** el proveedor rechaza un comprobante y los datos de su venta están ocupados más de 10 segundos
- **THEN** al liberarse, el comprobante queda rechazado y no se vuelve a enviar
