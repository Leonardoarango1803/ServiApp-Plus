# tienda/caja Specification

## Purpose

Controla el efectivo de cada punto de cobro de una sede: apertura con el fondo que quedó del día anterior, movimientos clasificados por naturaleza y cierre con arqueo, envío de lo guardado al fondo de guardado y monto que queda, para que la tienda sepa si su caja cuadra y cuánto vendió aunque no registre cada venta.

## Requirements

### Requirement: Cajas por sede
El sistema SHALL permitir definir cajas (puntos de cobro) por sede, con código único dentro de la sede, nombre y estado activo. Solo usuarios con CAJA:CONFIGURAR MUST poder crearlas o desactivarlas, y una caja con una sesión abierta MUST NOT desactivarse.

#### Scenario: Alta de caja
- **WHEN** un usuario con CAJA:CONFIGURAR crea la caja "CAJA-1" en la sede principal
- **THEN** la caja queda activa y disponible para abrir sesiones en esa sede

#### Scenario: Código repetido en la sede
- **WHEN** se intenta crear una segunda caja con el código "CAJA-1" en la misma sede
- **THEN** el sistema rechaza la operación con un error de conflicto

#### Scenario: Desactivar caja con sesión abierta
- **WHEN** se intenta desactivar una caja que tiene una sesión abierta
- **THEN** el sistema rechaza la operación indicando la sesión abierta

### Requirement: Apertura de sesión con fondo heredado
Un usuario con CAJA:OPERAR SHALL abrir una sesión en una caja activa declarando el fondo inicial; el sistema MUST proponer como fondo el monto que quedó en el último cierre de esa caja y registrar la diferencia de apertura si el declarado es distinto. Cada caja MUST tener como máximo una sesión abierta y cada usuario como máximo una por sede.

#### Scenario: Apertura con el fondo que quedó
- **WHEN** el último cierre de "CAJA-1" dejó 38.90 y el cajero abre declarando 38.90
- **THEN** la sesión queda ABIERTA con fondo 38.90 y sin diferencia de apertura

#### Scenario: Fondo distinto al que quedó
- **WHEN** el último cierre de "CAJA-1" dejó 38.90 y el cajero abre declarando 30.00
- **THEN** la sesión queda ABIERTA con fondo 30.00 y registra una diferencia de apertura de −8.90

#### Scenario: Primera apertura de la caja
- **WHEN** se abre por primera vez "CAJA-1" declarando 100.00
- **THEN** la sesión queda ABIERTA con fondo 100.00 y sin diferencia de apertura

#### Scenario: Caja ya abierta
- **WHEN** un segundo usuario intenta abrir "CAJA-1" mientras tiene una sesión abierta
- **THEN** el sistema rechaza la apertura indicando quién tiene la sesión abierta

#### Scenario: Usuario con otra sesión abierta
- **WHEN** un cajero con una sesión abierta en "CAJA-1" intenta abrir "CAJA-2" de la misma sede
- **THEN** el sistema rechaza la apertura indicando la sesión que ya tiene abierta

### Requirement: Modo de caja por usuario o compartida
El parámetro MODO_CAJA SHALL definir por sede a qué sesión van las operaciones. Con POR_USUARIO, cada operación va a la sesión abierta de quien la realiza. Con COMPARTIDA, un usuario sin sesión propia MUST usar la caja que indique o, si no indica, la única sesión abierta de la sede.

#### Scenario: Venta de un vendedor en caja compartida
- **WHEN** la sede está en COMPARTIDA con una sola sesión abierta y un vendedor sin sesión propia registra una venta en efectivo
- **THEN** el ingreso se registra en esa sesión a nombre del vendedor

#### Scenario: Caja compartida sin caja determinable
- **WHEN** la sede está en COMPARTIDA con dos sesiones abiertas y un vendedor sin sesión propia registra una venta en efectivo sin indicar la caja
- **THEN** el sistema rechaza la venta pidiendo indicar la caja

#### Scenario: Caja por usuario
- **WHEN** la sede está en POR_USUARIO y un vendedor sin sesión propia registra una venta en efectivo
- **THEN** la venta se trata como hecha sin sesión de caja

### Requirement: Movimientos automáticos de efectivo
Las ventas y las anulaciones de ventas pagadas en efectivo, y las demás operaciones que otros módulos registren en caja, SHALL registrarse automáticamente como ingresos o egresos en la sesión que corresponda según MODO_CAJA, con referencia a la operación de origen. Los pagos con otros medios MUST registrarse solo como información de la sesión. Un medio de pago cuenta como efectivo según su atributo en la lista de medios de pago.

#### Scenario: Venta en efectivo con sesión abierta
- **WHEN** un cajero con sesión abierta y fondo 100.00 registra una venta de 50.00 pagada con 30.00 en efectivo y 20.00 por Yape
- **THEN** la sesión registra un ingreso de efectivo de 30.00 con referencia a la venta, el efectivo esperado pasa a 130.00 y el resumen muestra Yape 20.00

#### Scenario: Anulación de una venta en efectivo
- **WHEN** el cajero anula una venta que tuvo 30.00 en efectivo
- **THEN** su sesión abierta registra un egreso de 30.00 con referencia a la anulación

### Requirement: Caja obligatoria
Cuando el parámetro CAJA_OBLIGATORIA está activo para la sede, el sistema SHALL rechazar las ventas, anulaciones y demás operaciones que muevan efectivo si no se puede determinar una sesión abierta según MODO_CAJA. Con el parámetro inactivo, la operación MUST registrarse sin sesión de caja.

#### Scenario: Venta en efectivo sin caja abierta
- **WHEN** CAJA_OBLIGATORIA está activo y un usuario sin sesión abierta registra una venta con pago en efectivo en una sede POR_USUARIO
- **THEN** el sistema rechaza la venta con el código CAJA_NO_ABIERTA

#### Scenario: Venta solo con Yape sin caja abierta
- **WHEN** CAJA_OBLIGATORIA está activo y un usuario sin sesión abierta registra una venta pagada íntegramente por Yape
- **THEN** la venta se registra porque no mueve efectivo

#### Scenario: Caja no obligatoria
- **WHEN** CAJA_OBLIGATORIA está inactivo y un usuario sin sesión abierta registra una venta en efectivo
- **THEN** la venta se registra sin asociarse a ninguna sesión de caja

### Requirement: Categorías de movimientos con naturaleza
Los movimientos manuales SHALL clasificarse con categorías configurables por la empresa en las listas de egresos e ingresos de caja, cada una con naturaleza fija. Para egresos: GASTO, GASTO_FINANCIERO, PAGO_PERSONAL, ADELANTO_PERSONAL, COMPRA_MERCADERIA, FINANCIAMIENTO, TRASLADO o RETIRO_DUENO; para ingresos: FINANCIAMIENTO, TRASLADO, INGRESO_FINANCIERO u OTRO_INGRESO. Una categoría con movimientos MUST NOT cambiar de naturaleza.

#### Scenario: Categoría propia
- **WHEN** la empresa agrega la categoría de egreso "Cebada para la casa" con naturaleza GASTO
- **THEN** la categoría queda disponible para registrar egresos y se reporta como gasto

#### Scenario: Categoría sin naturaleza
- **WHEN** se intenta agregar una categoría de egreso sin naturaleza o con una naturaleza no permitida
- **THEN** el sistema rechaza la categoría con un error de validación

#### Scenario: Cambio de naturaleza con movimientos
- **WHEN** se intenta cambiar a GASTO la naturaleza de una categoría COMPRA_MERCADERIA que ya tiene movimientos
- **THEN** el sistema rechaza el cambio

#### Scenario: Gastos del cuaderno por naturaleza
- **WHEN** en un día se registran pago a Leonardo 280.00 (PAGO_PERSONAL), adelanto a Ángel 50.00 (ADELANTO_PERSONAL), encomienda, cebada, gaseosa, luz y agua y menú por 69.00 (GASTO), interés a la Sra. Lucy 100.00 (GASTO_FINANCIERO) y 100.00 guardados para la meta de la casa (TRASLADO)
- **THEN** la sesión suma egresos por 599.00, de los cuales 449.00 se reportan como gasto del negocio

#### Scenario: Interés cobrado
- **WHEN** se registra un ingreso de 50.00 en la categoría "Interés cobrado" con naturaleza INGRESO_FINANCIERO
- **THEN** el efectivo esperado sube en 50.00 y el resumen lo muestra como ingreso financiero, no como venta

#### Scenario: Naturaleza de ingreso no permitida
- **WHEN** se intenta agregar una categoría de ingreso con naturaleza GASTO
- **THEN** el sistema rechaza la categoría con un error de validación

#### Scenario: Alquiler cobrado en la caja
- **WHEN** se registra un ingreso de 600.00 en la categoría "Alquiler cobrado" con naturaleza OTRO_INGRESO
- **THEN** el efectivo esperado sube en 600.00 y el resumen lo muestra como otro ingreso, no como venta ni como ingreso financiero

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

### Requirement: Separación al fondo de guardado durante el día
Quien opera una sesión abierta SHALL poder separar efectivo hacia el fondo de guardado de la sede, opcionalmente a un apartado. El sistema MUST registrar un egreso de naturaleza TRASLADO en la sesión y, en la misma operación, la entrada correspondiente en el fondo.

#### Scenario: Aporte diario a la meta
- **WHEN** el cajero separa 100.00 hacia el apartado "Casa semana 1" durante el día
- **THEN** el efectivo esperado de la sesión baja en 100.00 y el apartado aumenta en 100.00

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

### Requirement: Sobrante como venta sin registro
En modo DETALLADO o AMBOS, al cerrar con sobrante el usuario SHALL poder clasificarlo como "venta sin registro"; el monto MUST sumarse a las ventas en efectivo del día de la sede, separado de las ventas registradas. Sin esa clasificación, el sobrante queda como diferencia de arqueo.

#### Scenario: Ventas sin guía
- **WHEN** una sesión con fondo 10.40, ventas registradas en efectivo por 1648.00 y egresos por 309.50 se cierra declarando 1638.90 y clasificando el sobrante como venta sin registro
- **THEN** la sesión queda CERRADA con un sobrante de 290.00 clasificado como venta sin registro y diferencia de arqueo 0.00

#### Scenario: Sobrante no clasificado
- **WHEN** se cierra con un sobrante de 15.00 sin clasificarlo
- **THEN** la sesión queda CERRADA con una diferencia de arqueo de +15.00 que no se suma a las ventas

### Requirement: Cuadre en modo reporte diario
En una sede en modo REPORTE_DIARIO, el cierre SHALL calcular las ventas en efectivo como contado + egresos − fondo − ingresos que no son venta (manuales o registrados por otros módulos, como cobros), y MUST sumar ese monto y los totales declarados de los demás medios al reporte diario de la sede en la fecha de apertura de la sesión, creándolo si no existe y dejando historial. En este modo no hay diferencia de arqueo.

#### Scenario: Cuadre del cuaderno
- **WHEN** en modo REPORTE_DIARIO una sesión con fondo 10.40 y egresos de 296.00 y 13.50 se cierra declarando 1638.90 en efectivo y 594.00 por Yape
- **THEN** el cierre calcula ventas en efectivo de 1938.00 y el reporte diario de ese día queda con efectivo 1938.00, Yape 594.00 y total 2532.00

#### Scenario: Segundo cierre del mismo día
- **WHEN** en modo REPORTE_DIARIO se cierra una segunda sesión de la sede el mismo día con 300.00 de ventas en efectivo calculadas
- **THEN** el reporte diario de ese día suma 300.00 al efectivo y registra el cambio en su historial

#### Scenario: Préstamo no cuenta como venta
- **WHEN** en modo REPORTE_DIARIO una sesión con fondo 0.00 y un ingreso manual de 1000.00 de préstamo se cierra declarando 1500.00
- **THEN** el cierre calcula ventas en efectivo de 500.00

### Requirement: Guardado al cierre y monto que queda
Al cerrar, el usuario SHALL poder indicar el monto a guardar, repartido opcionalmente entre apartados del fondo de guardado; el sistema MUST registrarlo como egreso TRASLADO después del arqueo y como entrada en el fondo, y el monto que queda (contado − guardado, no negativo) MUST proponerse como fondo de la siguiente apertura.

#### Scenario: Guardado y queda
- **WHEN** se cierra declarando 1141.90 contados y 1100.00 para guardar
- **THEN** la sesión registra el traslado de 1100.00, el fondo de guardado aumenta en 1100.00, quedan 41.90 y la siguiente apertura de esa caja propone un fondo de 41.90

#### Scenario: Guardado repartido entre apartados
- **WHEN** se cierra guardando 1100.00 con 100.00 para el apartado "Casa semana 1" y el resto sin apartado
- **THEN** el apartado aumenta en 100.00 y el saldo general del fondo aumenta en 1000.00

#### Scenario: Guardado mayor al contado
- **WHEN** se intenta guardar 1200.00 de 1141.90 contados
- **THEN** el sistema rechaza el cierre indicando que lo guardado supera el efectivo contado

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

### Requirement: Operaciones de otros módulos con naturaleza
Una operación que otro módulo registra en caja SHALL poder indicar una naturaleza y un empleado, como el pago de planilla con PAGO_PERSONAL. El movimiento MUST guardarlos y el resumen MUST contarlo en esa naturaleza y, si corresponde, en el gasto del negocio. En modo DETALLADO o AMBOS, un egreso con naturaleza MUST NOT superar el efectivo esperado de la sesión (regla EFECTIVO_INSUFICIENTE).

#### Scenario: Pago de planilla en la caja
- **WHEN** la planilla paga 230.00 a Ángel desde una sesión con 500.00 de efectivo esperado
- **THEN** la sesión registra un egreso de 230.00 con naturaleza PAGO_PERSONAL y referencia al pago, y el resumen lo suma al gasto del negocio

#### Scenario: Pago de planilla mayor que el efectivo
- **WHEN** en modo DETALLADO la planilla intenta pagar 600.00 desde una sesión con 500.00 de efectivo esperado
- **THEN** el sistema rechaza el pago con la regla EFECTIVO_INSUFICIENTE

### Requirement: Reversiones en el resumen de la sesión
Un ingreso que revierte un egreso de otro módulo, como la anulación de un pago de planilla, SHALL llevar la naturaleza del egreso y marcarse como reversión. El resumen de la sesión MUST restarlo de esa naturaleza y del gasto del negocio, sin contarlo como ingreso que no es venta. El efectivo esperado MUST subir en su monto.

#### Scenario: Reversión de un pago de planilla
- **WHEN** se anula el pago de 230.00 a Ángel y la sesión abierta registra el ingreso de reversión
- **THEN** el resumen de la sesión ya no cuenta esos 230.00 en PAGO_PERSONAL ni en el gasto del negocio, y el efectivo esperado sube en 230.00

### Requirement: Pagos y gastos registrados por compras
Las compras SHALL registrar en la sesión abierta de quien opera tres tipos de egreso: pagos de compras al contado, abonos a proveedores y gastos de recepción. Cada egreso lleva su categoría, su naturaleza (COMPRA_MERCADERIA o GASTO), el proveedor si lo hay y la referencia a la compra, el abono o la recepción. Siguen la regla EFECTIVO_INSUFICIENTE. Sus anulaciones MUST registrarse como reversiones de esa naturaleza.

#### Scenario: Compra pagada desde la caja
- **WHEN** se registra una compra de 150.00 pagada desde una sesión con 400.00 de efectivo esperado
- **THEN** la sesión registra un egreso COMPRA_MERCADERIA de 150.00 con el proveedor y la referencia a la compra, y el efectivo esperado baja a 250.00

#### Scenario: Flete de la encomienda
- **WHEN** se registra un gasto de recepción de 25.00 en "Pago de encomienda" desde la caja
- **THEN** la sesión registra un egreso GASTO de 25.00 con referencia a la recepción y el resumen lo suma al gasto del negocio

#### Scenario: Anulación de un abono pagado en caja
- **WHEN** se anula un abono de 200.00 que salió de la caja y la sesión abierta registra la reversión
- **THEN** el resumen ya no cuenta esos 200.00 en COMPRA_MERCADERIA y el efectivo esperado sube en 200.00

#### Scenario: Pago mayor que el efectivo
- **WHEN** en modo DETALLADO se intenta pagar una compra con 500.00 desde una sesión con 300.00 de efectivo esperado
- **THEN** el sistema rechaza la compra con la regla EFECTIVO_INSUFICIENTE

### Requirement: Depósitos y retiros entre la caja y las cuentas
Con el módulo FINANZAS activo, un egreso de la categoría "Depósito en banco" SHALL indicar una cuenta BANCO, BILLETERA u OTRA activa, que sube en el mismo monto. Los retiros de una cuenta a la caja entran como ingreso "Retiro de banco" con naturaleza TRASLADO. Ninguno de los dos es venta ni gasto. Sin el módulo, el depósito se registra como antes y no pide cuenta.

#### Scenario: Depósito del efectivo al banco
- **WHEN** el cajero registra un egreso "Depósito en banco" de 500.00 indicando la cuenta "BCP Tienda"
- **THEN** la sesión registra el egreso TRASLADO de 500.00 y "BCP Tienda" sube en 500.00 con la referencia al movimiento de caja

#### Scenario: Depósito sin cuenta
- **WHEN** con FINANZAS activo se registra un egreso "Depósito en banco" sin indicar la cuenta
- **THEN** el sistema rechaza el egreso con un error de validación de la cuenta

#### Scenario: Retiro del banco para el vuelto
- **WHEN** se retiran 200.00 de "BCP Tienda" hacia la sesión abierta
- **THEN** la sesión registra un ingreso "Retiro de banco" de 200.00 y su efectivo esperado sube en 200.00 sin contar como venta

### Requirement: Movimientos de préstamos en la caja
Los desembolsos, pagos y cobros de préstamos con origen o destino CAJA SHALL registrarse en la sesión abierta que corresponde con las reglas de efectivo de la caja, la referencia al préstamo (desembolso) o al pago y sus categorías: "Préstamo recibido", "Préstamo otorgado", "Pago de préstamo" y "Cobro de préstamo" (FINANCIAMIENTO), "Interés de préstamo" (GASTO_FINANCIERO) e "Interés cobrado" (INGRESO_FINANCIERO). Sus anulaciones se registran como reversiones.

#### Scenario: Interés de Lucy desde la caja
- **WHEN** se pagan desde la sesión abierta 100.00 de interés del préstamo de Lucy
- **THEN** la sesión registra un egreso "Interés de préstamo" de 100.00 con la referencia al pago y el gasto del negocio sube en 100.00

#### Scenario: Devolución de capital desde la caja
- **WHEN** se devuelven desde la sesión 2000.00 de capital de un préstamo recibido
- **THEN** la sesión registra un egreso "Pago de préstamo" de 2000.00 como FINANCIAMIENTO, que no es gasto del negocio

#### Scenario: Cobro en modo reporte diario
- **WHEN** en REPORTE_DIARIO una sesión con fondo 0.00 recibe el cobro de un préstamo otorgado de 250.00 (50.00 de interés y 200.00 de capital) y se cierra con 1250.00 contados, sin egresos ni guardado
- **THEN** las ventas en efectivo calculadas son 1000.00 y los 250.00 se reportan como ingresos que no son venta

### Requirement: Movimientos de gastos fijos y alquileres en la caja
Los pagos de gastos fijos y los cobros, pagos y garantías de alquileres con origen CAJA SHALL registrarse en la sesión abierta con las reglas de efectivo de la caja, la referencia al pago o cobro y su categoría:
- "Alquiler cobrado", "Reembolso de servicios" y "Mora cobrada" como OTRO_INGRESO;
- "Alquiler" como GASTO;
- "Garantía recibida", "Garantía recuperada", "Garantía entregada" y "Devolución de garantía" como FINANCIAMIENTO.

Sus anulaciones se registran como reversiones.

#### Scenario: Luz pagada desde la caja
- **WHEN** se pagan desde la sesión abierta 196.40 de la luz de enero
- **THEN** la sesión registra un egreso "Servicios básicos" de 196.40 con la referencia al pago y el gasto del negocio sube en 196.40

#### Scenario: Alquiler cobrado en modo reporte diario
- **WHEN** en REPORTE_DIARIO una sesión con fondo 0.00 recibe 600.00 de alquiler del stand y se cierra con 1600.00 contados, sin egresos ni guardado
- **THEN** las ventas en efectivo calculadas son 1000.00 y los 600.00 se reportan como ingresos que no son venta

#### Scenario: Devolución de garantía sin efectivo
- **WHEN** en modo DETALLADO se intenta devolver 741.08 de garantía desde una sesión con 500.00 de efectivo esperado
- **THEN** el sistema rechaza la finalización con EFECTIVO_INSUFICIENTE

### Requirement: Cajas y sesiones de otra sede
Consultar una sesión de caja de una sede sin acceso para el usuario MUST responder 404, igual que una inexistente, aunque tenga CAJA:SUPERVISAR o sea su titular. Editar una caja, abrirla, registrar movimientos, separar dinero o cerrar una sesión de esa sede MUST responder 403 `SEDE_NO_PERMITIDA`, sin guardar nada y sin informar el estado de la caja o de la sesión.

#### Scenario: Supervisor de otra sede
- **WHEN** un supervisor con acceso solo a "NORTE" consulta una sesión de "CENTRO"
- **THEN** el sistema responde 404

#### Scenario: Cierre ajeno
- **WHEN** ese supervisor intenta cerrar esa sesión
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y la sesión sigue abierta

#### Scenario: Caja de otra sede
- **WHEN** un usuario con CAJA:CONFIGURAR y acceso solo a "NORTE" desactiva una caja de "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y la caja sigue activa

### Requirement: Cuentas y empleados de otra sede en la caja
Un depósito desde la caja a una cuenta de una sede sin acceso para el usuario, o un pago o adelanto a un empleado de esa sede, MUST responder 403 `SEDE_NO_PERMITIDA`, sin sacar dinero de la caja. Una cuenta de toda la empresa SHALL aceptarse.

#### Scenario: Depósito a otra sede
- **WHEN** un cajero de "NORTE" deposita S/ 100 en la cuenta de "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y no cambian la caja ni la cuenta

#### Scenario: Cuenta de la empresa
- **WHEN** ese cajero deposita S/ 100 en una cuenta sin sede
- **THEN** el depósito se registra

#### Scenario: Adelanto a otra sede
- **WHEN** ese cajero entrega un adelanto a un empleado de "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y no se crea el cargo

### Requirement: Configuración de caja de toda la empresa
Cambiar la configuración de caja sin indicar sede, también desde los parámetros generales, MUST exigir acceso a todas las sedes. Sin él, el sistema MUST responder 403 `SEDE_NO_PERMITIDA` y no cambiar nada. Configurar una sede con acceso SHALL seguir permitido.

#### Scenario: Configuración general
- **WHEN** un usuario con CAJA:CONFIGURAR y acceso solo a "NORTE" cambia el modo de caja sin indicar sede
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA`

#### Scenario: Su propia sede
- **WHEN** ese usuario cambia el modo de caja de "NORTE"
- **THEN** el cambio se guarda

### Requirement: Operaciones que coinciden con el cierre
Si una sesión se cierra mientras otra operación espera para mover dinero en ella, la operación MUST rechazarse con 409 completa, sin dejar movimiento en la sesión ni ningún otro efecto. Vale para todos los módulos que registran en la caja. Si la operación llegó primero, el cierre SHALL esperarla e incluirla en el efectivo esperado.

#### Scenario: Venta que llega durante el cierre
- **WHEN** una sesión con 130.00 esperados se está cerrando y a la vez se registra en ella una venta de 50.00 en efectivo
- **THEN** la sesión se cierra con 130.00 esperados, y la venta responde 409 sin registrarse ni descontar stock

#### Scenario: Cobro que llega durante el cierre
- **WHEN** se cobran 40.00 en efectivo a un cliente mientras se cierra la caja del cobro
- **THEN** el cobro responde 409 y el cliente sigue debiendo lo mismo

#### Scenario: Retiro de una cuenta durante el cierre
- **WHEN** se retiran 200.00 de una cuenta hacia una caja que se está cerrando
- **THEN** el retiro responde 409 y el saldo de la cuenta no cambia

#### Scenario: Pago de planilla durante el cierre
- **WHEN** se paga un periodo de planilla desde una caja que se está cerrando
- **THEN** el pago responde 409 y el periodo sigue sin pagar

#### Scenario: Venta que llegó antes del cierre
- **WHEN** una venta de 50.00 en efectivo entra a una sesión con 130.00 esperados justo antes de que se cierre
- **THEN** el cierre espera a la venta y calcula 180.00 esperados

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

### Requirement: Rango de la búsqueda de sesiones
La búsqueda de sesiones de caja SHALL abarcar hasta 92 días. Un rango más largo MUST responder 400 en `hasta`, sin consultar las sesiones.

#### Scenario: Búsqueda de un año
- **WHEN** un supervisor busca las sesiones del 2027-01-01 al 2027-12-31
- **THEN** el sistema responde 400 en `hasta`

#### Scenario: Búsqueda de un trimestre
- **WHEN** un supervisor busca las sesiones del 2027-01-01 al 2027-03-31
- **THEN** recibe las sesiones de ese trimestre como hoy
