# tienda/compras Specification

## Purpose

Registra lo que el dueño compra en persona o le pide a un proveedor: qué se compró, a quién, cuánto costó, con qué comprobante y foto, y cómo se pagó (al contado desde la caja, el fondo de guardado o un medio externo, a crédito, o una mezcla), para que el costo y la deuda queden registrados.

## Requirements

### Requirement: Registro de compras
Un usuario con COMPRAS:GESTIONAR SHALL registrar una compra para una sede con fecha no futura, proveedor activo opcional, comprobante opcional, pedido de origen opcional, nota y al menos una línea. El total MUST ser la suma de cantidad por costo unitario de sus líneas, en PEN con dos decimales. El registro MUST aceptar una clave de idempotencia: repetirla devuelve la compra ya registrada sin duplicarla.

#### Scenario: Compra al por menor del dueño
- **WHEN** el dueño registra una compra del 2026-12-03 sin proveedor, con 80 polos negros varón a 9.50 y 120 polos blancos varón a 9.00
- **THEN** la compra queda registrada con total 1840.00

#### Scenario: Reintento con la misma clave
- **WHEN** se envía dos veces la misma compra con la misma clave de idempotencia
- **THEN** se registra una sola compra y el segundo envío devuelve la misma

#### Scenario: Fecha futura
- **WHEN** se registra una compra con fecha de mañana
- **THEN** el sistema rechaza la compra con un error de validación de la fecha

### Requirement: Líneas de compra
Cada línea SHALL tener descripción libre, cantidad positiva y costo unitario mayor o igual a cero. Opcionalmente puede llevar producto del catálogo, tallas y colores de las listas de la empresa, y línea del pedido de origen. Si se vincula un producto sin escribir descripción, la descripción MUST tomarse del nombre del producto. El costo unitario MUST ser lo efectivamente pagado: el IGV del comprobante, si lo hay, no se separa.

#### Scenario: Línea en texto libre
- **WHEN** se registra la línea "Polera dama ciene talla M" por 35 a 22.00, sin producto
- **THEN** la línea queda con su descripción, sin vínculo al catálogo, y suma 770.00 al total

#### Scenario: Factura con IGV
- **WHEN** se registra una factura con un producto a 100.00 más IGV, pagado a 118.00
- **THEN** la línea se registra con costo unitario 118.00

#### Scenario: Cantidad cero
- **WHEN** se registra una línea con cantidad 0
- **THEN** el sistema rechaza la compra con un error de validación de la línea

### Requirement: Comprobante de compra
El comprobante SHALL indicar un tipo de la lista TIPO_COMPROBANTE_COMPRA y, opcionalmente, su serie y número. Una misma combinación de proveedor, tipo, serie y número MUST NOT registrarse en dos compras vigentes. Los datos del comprobante y la nota SHALL poder corregirse después de registrada la compra.

#### Scenario: Factura repetida
- **WHEN** se registra una compra con la factura F001-345 de "Textil Norte" y esa factura ya está en otra compra vigente
- **THEN** el sistema rechaza la compra por conflicto

#### Scenario: Corregir el número
- **WHEN** se corrige el número de comprobante de una compra registrada
- **THEN** la compra guarda el nuevo número y quién lo cambió

### Requirement: Compra desde un pedido
Una compra con pedido de origen SHALL poder ligar sus líneas a líneas de ese pedido, que no debe estar cerrado ni anulado. Ligar una línea de compra MUST sumar su cantidad a lo comprado de la línea del pedido y marcarla COMPRADO, o COMPRADO_PARCIAL si todavía no se cubre lo pedido. Varias compras MAY cubrir una misma línea del pedido.

#### Scenario: Compra que cubre el pedido
- **WHEN** el pedido P-0007 tiene la línea "Polo varón" por 12 y una compra liga 12 polos varón a esa línea
- **THEN** la línea del pedido queda COMPRADO con 12 comprados y la referencia a la compra

#### Scenario: Dos compras para una línea
- **WHEN** una compra liga 8 y otra compra liga 4 a la misma línea de 12
- **THEN** la línea queda COMPRADO_PARCIAL después de la primera compra y COMPRADO después de la segunda

#### Scenario: Pedido cerrado
- **WHEN** se intenta ligar una compra al pedido P-0005, que ya está cerrado
- **THEN** el sistema rechaza la compra con un error de regla de negocio

### Requirement: Pago al contado, a crédito o mixto
Al registrar la compra SHALL indicarse cero o más pagos, cada uno con origen CAJA, FONDO o EXTERNO y monto positivo. La suma de los pagos MUST NOT superar el total. Lo que falta pagar es crédito: genera un documento por pagar del proveedor y, por eso, exige proveedor. Una compra sin pagos es toda a crédito.

#### Scenario: Mixto
- **WHEN** una compra de 1840.00 a "Confecciones Rosita" se paga con 500.00 del fondo y el resto queda a crédito
- **THEN** se registra el pago de 500.00 del fondo y un documento por pagar de 1340.00 a "Confecciones Rosita"

#### Scenario: Crédito sin proveedor
- **WHEN** una compra de 600.00 sin proveedor se registra con pagos por 400.00
- **THEN** el sistema rechaza la compra indicando que el saldo a crédito exige proveedor

#### Scenario: Pagos mayores al total
- **WHEN** una compra de 300.00 se registra con pagos por 350.00
- **THEN** el sistema rechaza la compra con un error de validación de los pagos

### Requirement: Origen del pago de una compra
Un pago con origen CAJA SHALL salir como egreso COMPRA_MERCADERIA de una sesión abierta de la sede. Lo opera quien la tiene a su cargo, con las reglas de efectivo de la caja. Un pago con origen FONDO SHALL salir del saldo general o de un apartado del fondo de la sede, sin superar su saldo, y requiere CAJA:OPERAR. Un pago EXTERNO SHALL registrar el medio (dinero del dueño, transferencia, Yape u otro) y una referencia opcional, y no mueve la caja ni el fondo.

#### Scenario: Pago desde la caja
- **WHEN** el cajero, con su sesión abierta, registra una compra de 150.00 pagada con 150.00 de la caja
- **THEN** la sesión registra un egreso COMPRA_MERCADERIA de 150.00 con el proveedor y la referencia a la compra

#### Scenario: Fondo insuficiente
- **WHEN** se paga una compra con 900.00 del fondo y su saldo general es 700.00
- **THEN** el sistema rechaza la compra indicando el saldo disponible del fondo

#### Scenario: Dinero del dueño
- **WHEN** el dueño registra su compra de 1840.00 pagada con 1840.00 en el medio externo "Dinero del dueño"
- **THEN** la compra queda pagada sin movimientos en la caja ni en el fondo

### Requirement: Anulación de compras
Un usuario con COMPRAS:GESTIONAR SHALL anular una compra con motivo si su mercadería no ha entrado al stock y su documento por pagar no tiene abonos vigentes. La anulación MUST revertir sus pagos en la caja y en el fondo, anular su documento por pagar y restar lo comprado de las líneas de pedido ligadas. La compra queda ANULADA, sin borrarse.

#### Scenario: Compra registrada dos veces
- **WHEN** se anula con motivo "Registrada dos veces" una compra pagada con 150.00 de la caja y sin recepción aprobada
- **THEN** la compra queda ANULADA, la caja registra la reversión de 150.00 y la línea del pedido vuelve a su estado anterior

#### Scenario: Mercadería ya ingresada
- **WHEN** se intenta anular una compra cuya recepción ya se aprobó
- **THEN** el sistema rechaza la anulación con un error de regla de negocio

#### Scenario: Deuda con abonos
- **WHEN** se intenta anular una compra a crédito con un abono vigente
- **THEN** el sistema rechaza la anulación indicando que primero se anulen los abonos

### Requirement: Adjuntos de compras
Las compras, los pedidos y las recepciones SHALL aceptar fotos o documentos adjuntos en JPG, PNG, WEBP o PDF, de hasta 5 MB cada uno, con una descripción opcional. Los adjuntos MUST poder listarse, descargarse y quitarse. Quitar un adjunto requiere el mismo permiso que registrar el documento al que pertenece.

#### Scenario: Foto del comprobante
- **WHEN** se adjunta a una compra la foto del comprobante en JPG de 2 MB
- **THEN** la compra muestra el adjunto y se puede descargar

#### Scenario: Archivo no permitido
- **WHEN** se adjunta un archivo .exe o una imagen de 8 MB
- **THEN** el sistema rechaza el adjunto con un error de validación

### Requirement: Consulta de compras
Un usuario con COMPRAS:VER SHALL listar las compras por sede, proveedor, estado y rango de fechas, con paginación. El listado SHALL mostrar los totales de lo comprado, lo pagado y lo que quedó a crédito. Cada compra SHALL mostrar sus líneas, pagos, documento por pagar, pedido de origen, recepción y adjuntos.

#### Scenario: Compras del mes por proveedor
- **WHEN** se consultan las compras de diciembre de 2026 de "Confecciones Rosita"
- **THEN** el resultado lista cada compra con su total, lo pagado y el crédito, y los totales del periodo

### Requirement: Pago de compras desde una cuenta de dinero
Con el módulo FINANZAS activo, un pago de compra SHALL poder tener origen CUENTA, con una cuenta BANCO, BILLETERA u OTRA activa y una referencia opcional. El pago sale de la cuenta como egreso COMPRA_MERCADERIA con el proveedor y la referencia a la compra, sin superar su saldo (SALDO_CUENTA_INSUFICIENTE). Al anular la compra se registra su reversión. Sin el módulo, el origen CUENTA se rechaza con FINANZAS_NO_DISPONIBLE.

#### Scenario: Compra pagada por transferencia del banco
- **WHEN** se registra una compra de 1340.00 a "Confecciones Rosita" pagada con 1340.00 desde "BCP Tienda" con la referencia "OP-889201"
- **THEN** "BCP Tienda" registra un egreso COMPRA_MERCADERIA de 1340.00 con el proveedor y la referencia a la compra

#### Scenario: Cuenta sin saldo
- **WHEN** se intenta pagar una compra con 900.00 desde una cuenta con saldo 350.00
- **THEN** el sistema rechaza la compra con SALDO_CUENTA_INSUFICIENTE indicando el saldo disponible

#### Scenario: Anulación de la compra pagada desde la cuenta
- **WHEN** se anula esa compra de 1340.00
- **THEN** "BCP Tienda" registra un ingreso de reversión de 1340.00 con la referencia a la compra

#### Scenario: Sin el módulo de finanzas
- **WHEN** la empresa no tiene FINANZAS activo y se paga una compra con origen CUENTA
- **THEN** el sistema rechaza la compra con FINANZAS_NO_DISPONIBLE

### Requirement: Compras solo de las sedes del usuario
Un usuario sin acceso a todas las sedes SHALL ver, corregir y anular solo las compras de sus sedes, y ver, agregar y quitar solo los adjuntos de documentos de sus sedes. Leer un documento de otra sede MUST responder 404; cambiarlo MUST responder 403 `SEDE_NO_PERMITIDA` sin guardar nada. Repetir una `Idempotency-Key` usada en otra sede MUST NOT mostrar esa compra. Un pago MUST NOT salir de la cuenta de dinero de una sede sin acceso para el usuario; una cuenta sin sede sirve a todos.

#### Scenario: Compra de otra sede
- **WHEN** un usuario de NORTE pide una compra de CENTRO y luego intenta anularla
- **THEN** recibe 404 al leerla y 403 al anularla, y la compra sigue vigente

#### Scenario: Adjunto de otra sede
- **WHEN** un usuario de NORTE descarga y luego intenta quitar la foto de una compra de CENTRO
- **THEN** recibe 404 y 403, y la foto sigue ahí

#### Scenario: Clave repetida de otra sede
- **WHEN** un usuario de NORTE registra una compra con una clave ya usada en CENTRO
- **THEN** recibe 403 sin datos de la compra de CENTRO

#### Scenario: Pago desde la cuenta de otra sede
- **WHEN** un usuario de NORTE paga una compra de NORTE con la cuenta bancaria de CENTRO
- **THEN** recibe 403, no se registra la compra y el saldo de la cuenta no cambia

### Requirement: Préstamos visibles en una compra
El detalle de una compra SHALL mostrar solo los préstamos que la financian y que son de las sedes del usuario.

#### Scenario: Préstamo de otra sede
- **WHEN** un préstamo de CENTRO financia una compra de NORTE y la consulta un usuario de NORTE
- **THEN** el detalle de la compra no muestra ese préstamo

### Requirement: Permiso para pagar una compra desde una cuenta
Registrar una compra con algún pago de origen CUENTA SHALL exigir FINANZAS:OPERAR, además de los permisos de compras. Sin él MUST responder 403 `PERMISO_REQUERIDO`, sin guardar la compra ni mover dinero de ningún origen. Anularla SHALL seguir devolviendo el dinero a la cuenta sin exigir ese permiso.

#### Scenario: Sin permiso de finanzas
- **WHEN** un usuario con COMPRAS:GESTIONAR y sin FINANZAS:OPERAR registra una compra de 100.00 pagada desde "BCP Tienda"
- **THEN** recibe 403 `PERMISO_REQUERIDO`, la compra no existe y el saldo de la cuenta no cambia

#### Scenario: Un solo pago desde la cuenta
- **WHEN** ese usuario registra una compra con 40.00 por un medio externo y 60.00 desde la cuenta
- **THEN** recibe 403 `PERMISO_REQUERIDO` y no se guarda ninguno de los dos pagos

#### Scenario: Con permiso
- **WHEN** un usuario con COMPRAS:GESTIONAR y FINANZAS:OPERAR registra la misma compra
- **THEN** la compra se guarda y la cuenta baja 60.00

#### Scenario: Otros orígenes
- **WHEN** el usuario sin FINANZAS:OPERAR registra la compra pagada por un medio externo
- **THEN** la compra se guarda como hoy

#### Scenario: Anular sin permiso de finanzas
- **WHEN** ese usuario anula una compra que otra persona pagó con 60.00 desde la cuenta
- **THEN** la compra queda ANULADA y los 60.00 vuelven a la cuenta
