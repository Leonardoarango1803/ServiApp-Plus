## ADDED Requirements

### Requirement: Efectivo esperado reservado
En modo DETALLADO o AMBOS, mientras una sesión está abierta, el sistema MUST NOT entregar su efectivo esperado ni su total de ventas en efectivo a quien no tiene CAJA:SUPERVISAR, tampoco en los mensajes de error. Los demás medios de pago y los movimientos SHALL seguir visibles. Al cerrar la sesión, su titular la ve completa.

#### Scenario: Cajero consulta su sesión abierta
- **WHEN** un cajero sin CAJA:SUPERVISAR consulta su sesión abierta, con fondo 100.00, 30.00 vendidos en efectivo y 20.00 por Yape
- **THEN** la respuesta trae el fondo, los movimientos y Yape 20.00, sin el efectivo esperado ni el total en efectivo

#### Scenario: Supervisor consulta la misma sesión
- **WHEN** un usuario con CAJA:SUPERVISAR consulta esa sesión
- **THEN** la respuesta trae el efectivo esperado de 130.00

#### Scenario: Egreso mayor al efectivo sin supervisar
- **WHEN** un cajero sin CAJA:SUPERVISAR intenta un egreso de 200.00 con efectivo esperado de 130.00
- **THEN** el sistema lo rechaza con el código EFECTIVO_INSUFICIENTE, sin decir cuánto hay

#### Scenario: Error que no depende del efectivo
- **WHEN** un cajero sin CAJA:SUPERVISAR intenta separar dinero a un apartado que no existe, con un monto mayor y otro menor al efectivo esperado
- **THEN** los dos intentos responden el mismo error, y nada cambia

#### Scenario: Sede que registra solo el total del día
- **WHEN** en modo REPORTE_DIARIO un cajero consulta su sesión abierta
- **THEN** la respuesta trae el efectivo esperado como antes de este cambio

### Requirement: Conteo antes de cerrar
En modo DETALLADO o AMBOS, el titular de una sesión abierta, o un usuario con CAJA:SUPERVISAR, SHALL poder registrar el efectivo contado, opcionalmente por denominación, sin cerrar la sesión. El sistema MUST guardar cada conteo con el efectivo esperado en ese momento, el usuario y la hora, y recién entonces responder con la diferencia. Un conteo MUST NOT editarse ni borrarse. Un conteo es vigente si es el último de la sesión, lo registró quien cierra y el efectivo esperado no cambió desde entonces. Mientras la sesión sigue abierta, quien no tiene CAJA:SUPERVISAR MUST ver solo sus propios conteos.

#### Scenario: Primer conteo del cajero
- **WHEN** un cajero cuenta 120.00 en una sesión con efectivo esperado de 130.00
- **THEN** el conteo queda guardado y la respuesta muestra que debía haber 130.00 y faltan 10.00

#### Scenario: Corregir el conteo
- **WHEN** el cajero vuelve a contar y registra 130.00
- **THEN** la sesión tiene dos conteos y el primero sigue mostrando 120.00

#### Scenario: Ventas después de contar
- **WHEN** después de un conteo la sesión recibe otra venta en efectivo y el cajero la consulta
- **THEN** ve lo que debía haber cuando contó, pero no el efectivo esperado actual

#### Scenario: Conteo de control de la encargada
- **WHEN** una encargada con CAJA:SUPERVISAR cuenta 130.00 en la sesión abierta de un cajero y el cajero la consulta
- **THEN** el cajero no ve ese conteo, y para cerrar debe registrar el suyo

#### Scenario: Conteo de una sesión ajena
- **WHEN** un cajero sin CAJA:SUPERVISAR intenta registrar un conteo en la sesión de otro cajero
- **THEN** el sistema responde acceso denegado y no guarda el conteo

#### Scenario: Conteo en modo reporte diario
- **WHEN** en modo REPORTE_DIARIO se intenta registrar un conteo
- **THEN** el sistema lo rechaza con el código CONTEO_NO_APLICA

### Requirement: Paso del fondo a la caja
Un usuario con CAJA:OPERAR y CAJA:SUPERVISAR SHALL poder pasar dinero del saldo general del fondo, o de un apartado, a una sesión abierta de la misma sede, con responsable y motivo. El sistema MUST registrar la salida del fondo y el ingreso en la sesión en la misma operación, ambos con naturaleza TRASLADO y referencia entre sí. No cuenta como venta ni como gasto.

#### Scenario: Sencillo para la caja
- **WHEN** la encargada pasa 200.00 del saldo general, que tiene 1200.00, a la sesión abierta de "CAJA-1"
- **THEN** el fondo queda en 1000.00, el efectivo esperado de la sesión sube en 200.00 y las ventas no cambian

#### Scenario: Fondo sin saldo
- **WHEN** se intentan pasar 1500.00 desde un saldo general de 1200.00
- **THEN** el sistema lo rechaza con el código SALDO_INSUFICIENTE y ni el fondo ni la sesión cambian

#### Scenario: Paso a una sesión cerrada
- **WHEN** se intenta pasar dinero a una sesión CERRADA
- **THEN** el sistema lo rechaza y el fondo no cambia

#### Scenario: Paso sin supervisar
- **WHEN** un cajero sin CAJA:SUPERVISAR intenta pasar 200.00 del fondo a su sesión
- **THEN** el sistema responde acceso denegado y ni el fondo ni la sesión cambian

## MODIFIED Requirements

### Requirement: Movimientos manuales de efectivo
Quien opera una sesión abierta SHALL registrar ingresos y egresos manuales de efectivo con categoría, monto positivo y motivo obligatorio. Los egresos PAGO_PERSONAL MAY indicar el empleado y los ADELANTO_PERSONAL MUST indicarlo. En modo DETALLADO o AMBOS, un egreso MUST NOT superar el efectivo esperado de la sesión; en REPORTE_DIARIO las ventas no se registran y el efectivo del cajón solo se conoce al contarlo. En cualquier modo, un egreso RETIRO_DUENO MUST exigir además CAJA:SUPERVISAR.

#### Scenario: Pago a personal
- **WHEN** el cajero registra un egreso de 280.00 en la categoría "Pago de personal" indicando al empleado Leonardo
- **THEN** la sesión registra el egreso con naturaleza PAGO_PERSONAL y la referencia al empleado

#### Scenario: Adelanto sin empleado
- **WHEN** el cajero intenta registrar un egreso de naturaleza ADELANTO_PERSONAL sin indicar el empleado
- **THEN** el sistema rechaza el egreso con un error de validación del empleado

#### Scenario: Préstamo recibido en efectivo
- **WHEN** el cajero registra un ingreso de 1000.00 en la categoría "Préstamo recibido" con motivo "Préstamo de Leo para compras"
- **THEN** el efectivo esperado aumenta en 1000.00 y el ingreso se reporta como FINANCIAMIENTO, no como venta

#### Scenario: Egreso mayor al efectivo
- **WHEN** en modo DETALLADO un usuario con CAJA:SUPERVISAR intenta registrar un egreso de 200.00 con efectivo esperado de 130.00
- **THEN** el sistema rechaza el egreso indicando el efectivo disponible

#### Scenario: Retiro del dueño desde la caja sin supervisar
- **WHEN** un cajero sin CAJA:SUPERVISAR intenta registrar en su sesión un egreso de 200.00 en la categoría "Retiro del dueño"
- **THEN** el sistema responde acceso denegado y el efectivo esperado de la sesión no cambia

### Requirement: Cierre con arqueo
El titular de la sesión, o un usuario con CAJA:SUPERVISAR, SHALL cerrar la sesión declarando el efectivo contado (opcionalmente por denominación), los totales de los demás medios de pago y observaciones. En modo DETALLADO o AMBOS el sistema MUST calcular la diferencia contra el esperado y exigir justificación si un faltante supera TOLERANCIA_CAJA. En esos modos, quien cierra sin CAJA:SUPERVISAR MUST tener un conteo vigente con el mismo monto. Una sesión cerrada MUST NOT recibir movimientos.

#### Scenario: Caja cuadrada
- **WHEN** en una sede en modo DETALLADO se cierra una sesión con efectivo esperado 130.00 declarando 130.00 contados
- **THEN** la sesión queda CERRADA con diferencia 0.00

#### Scenario: Faltante dentro de la tolerancia
- **WHEN** TOLERANCIA_CAJA es 5.00 y se cierra una sesión con esperado 130.00 declarando 127.00
- **THEN** la sesión queda CERRADA con un faltante de 3.00 sin requerir justificación

#### Scenario: Faltante fuera de la tolerancia
- **WHEN** TOLERANCIA_CAJA es 5.00 y se intenta cerrar una sesión con esperado 130.00 declarando 110.00 sin justificación
- **THEN** el sistema rechaza el cierre indicando un faltante de 20.00 y que la justificación es obligatoria

#### Scenario: Conteo por denominación
- **WHEN** se cierra declarando 1 billete de 100, 1 billete de 20 y 2 monedas de 5
- **THEN** el sistema calcula 130.00 contados y guarda el desglose con la sesión

#### Scenario: Movimiento en sesión cerrada
- **WHEN** se intenta registrar un movimiento en una sesión CERRADA
- **THEN** el sistema rechaza el movimiento

#### Scenario: Cajero cierra sin haber contado
- **WHEN** en modo DETALLADO un cajero sin CAJA:SUPERVISAR intenta cerrar su sesión sin conteos, declarando 110.00
- **THEN** el sistema rechaza el cierre con el código CONTEO_REQUERIDO, sin indicar el esperado ni la diferencia

#### Scenario: Cajero declara un monto distinto al que contó
- **WHEN** el último conteo del cajero fue de 127.00 e intenta cerrar declarando 130.00
- **THEN** el sistema rechaza el cierre con el código CONTEO_REQUERIDO

#### Scenario: Venta después del conteo
- **WHEN** en una caja compartida el titular cuenta 130.00, otro vendedor registra una venta de 20.00 en efectivo en esa sesión y el titular, sin CAJA:SUPERVISAR, intenta cerrar declarando 130.00
- **THEN** el sistema rechaza el cierre con el código CONTEO_REQUERIDO hasta que vuelva a contar

#### Scenario: Supervisor cierra sin conteo previo
- **WHEN** un usuario con CAJA:SUPERVISAR cierra la sesión de un cajero con esperado 130.00 declarando 130.00
- **THEN** la sesión queda CERRADA con diferencia 0.00

### Requirement: Consulta de sesiones
El sistema SHALL permitir consultar una sesión con su fondo, movimientos, efectivo esperado si corresponde mostrarlo, resumen por medio de pago y naturaleza, conteos, arqueo, guardado y monto que queda. Con CAJA:VER el usuario MUST ver solo sus sesiones; con CAJA:SUPERVISAR, las de todos en la sede, filtrando por caja, usuario, estado y fechas. Solo GASTO, GASTO_FINANCIERO y PAGO_PERSONAL MUST sumarse como gasto del negocio.

#### Scenario: Resumen por naturaleza
- **WHEN** se consulta una sesión con egresos de 296.00 en pago de personal, 13.50 en gasto y 1600.00 guardados
- **THEN** el resumen muestra PAGO_PERSONAL 296.00, GASTO 13.50 y TRASLADO 1600.00, sin sumar el traslado a los gastos

#### Scenario: Cajero consulta sesión ajena
- **WHEN** un cajero sin CAJA:SUPERVISAR consulta la sesión de otro cajero
- **THEN** el sistema responde acceso denegado

#### Scenario: Supervisor revisa los cierres del día
- **WHEN** un supervisor consulta las sesiones cerradas de la sede en la fecha de hoy
- **THEN** obtiene cada sesión con su usuario, esperado, contado, diferencia y monto que queda

#### Scenario: Conteos de una sesión cerrada
- **WHEN** un cajero contó 120.00, después 130.00 y cerró con 130.00, y un supervisor consulta esa sesión
- **THEN** ve los dos conteos en orden, cada uno con su monto, lo que debía haber en ese momento, quién contó y cuándo
