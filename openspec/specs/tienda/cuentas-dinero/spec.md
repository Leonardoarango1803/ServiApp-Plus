# tienda/cuentas-dinero Specification

## Purpose

Lleva las cuentas de dinero de la empresa fuera de la caja y del fondo (bancos, billeteras como Yape y el POS de tarjetas), con su saldo alimentado por ventas, cobros, depósitos y pagos, para saber cuánto dinero hay en cada lugar y si lo abonado cuadra.

## Requirements

### Requirement: Registro de cuentas de dinero
Un usuario con FINANZAS:GESTIONAR SHALL registrar cuentas de tipo BANCO, BILLETERA, TARJETA u OTRA con nombre, entidad de la lista ENTIDAD_FINANCIERA, número opcional, sede opcional y saldo inicial con su fecha. El nombre MUST ser único entre las cuentas activas. Una cuenta TARJETA MUST indicar el porcentaje de comisión, los días de abono y la cuenta BANCO donde abona. Todas las cuentas son en soles.

#### Scenario: Cuenta del banco
- **WHEN** se registra la cuenta BANCO "BCP Tienda" de la entidad BCP con saldo inicial 1200.00 al 2026-12-01
- **THEN** la cuenta queda activa con saldo 1200.00 y un movimiento de saldo inicial en esa fecha

#### Scenario: POS sin cuenta de abono
- **WHEN** se registra la cuenta TARJETA "POS Niubiz" sin indicar la cuenta donde abona
- **THEN** el sistema rechaza la cuenta con un error de validación

#### Scenario: Nombre repetido
- **WHEN** se registra otra cuenta activa con el nombre "BCP Tienda"
- **THEN** el sistema rechaza la cuenta con un conflicto

### Requirement: Desactivación de cuentas
Un usuario con FINANZAS:GESTIONAR SHALL desactivar una cuenta solo si su saldo y su monto por liquidar son cero (CUENTA_CON_SALDO). Una cuenta inactiva MUST NOT recibir movimientos nuevos ni asociarse a medios de pago, y sus asociaciones vigentes se quitan.

#### Scenario: Cuenta con saldo
- **WHEN** se intenta desactivar "BCP Tienda" con saldo 350.00
- **THEN** el sistema rechaza la desactivación con CUENTA_CON_SALDO

#### Scenario: Cuenta en cero
- **WHEN** se desactiva una cuenta con saldo 0.00 asociada al medio Plin
- **THEN** la cuenta queda inactiva y el medio Plin queda sin cuenta

### Requirement: Medios de pago asociados a cuentas
Un usuario con FINANZAS:GESTIONAR SHALL asociar cada medio de pago que no sea efectivo, a cuenta ni descuento por planilla a una cuenta activa, para la empresa o para una sede. La asociación de la sede MUST prevalecer sobre la de la empresa. La configuración MUST listar los medios de pago activos sin cuenta asociada.

#### Scenario: Yape al banco
- **WHEN** se asocia el medio Yape de la empresa a la cuenta "BCP Tienda"
- **THEN** los cobros por Yape de todas las sedes alimentan "BCP Tienda"

#### Scenario: Cuenta propia de una sede
- **WHEN** la sede Norte asocia Yape a la cuenta "Interbank Norte" y la empresa lo tiene en "BCP Tienda"
- **THEN** los cobros por Yape de la sede Norte alimentan "Interbank Norte" y los de las otras sedes "BCP Tienda"

#### Scenario: Efectivo no se asocia
- **WHEN** se intenta asociar el medio Efectivo o "A cuenta" a una cuenta
- **THEN** el sistema rechaza la asociación con un error de validación

#### Scenario: Medios sin cuenta
- **WHEN** se consulta la configuración y el medio Plin no tiene cuenta para la sede Centro
- **THEN** la configuración muestra Plin como medio sin cuenta en la sede Centro

### Requirement: Ingresos por ventas y cobros
Con el módulo FINANZAS activo, cada pago de una venta detallada o de un cobro de cuentas por cobrar con un medio asociado SHALL registrar un ingreso en la cuenta asociada, en la fecha de la operación, con su origen y referencia. Una anulación MUST registrar el egreso de reversión en la misma cuenta. Un pago con un medio sin cuenta MUST NOT mover ninguna cuenta.

#### Scenario: Venta pagada en parte con Yape
- **WHEN** se registra una venta de 120.00 pagada con 70.00 en efectivo y 50.00 por Yape, asociado a "BCP Tienda"
- **THEN** "BCP Tienda" registra un ingreso de 50.00 con la referencia a la venta, y la caja solo recibe los 70.00

#### Scenario: Anulación de la venta
- **WHEN** se anula esa venta
- **THEN** "BCP Tienda" registra un egreso de reversión de 50.00 con la referencia a la venta

#### Scenario: Cobro por transferencia
- **WHEN** se cobra 300.00 a un cliente con el medio Transferencia, asociado a "BCP Tienda"
- **THEN** "BCP Tienda" registra un ingreso de 300.00 con la referencia al cobro

#### Scenario: Medio sin cuenta
- **WHEN** se vende con Plin y Plin no tiene cuenta asociada
- **THEN** la venta se registra y ninguna cuenta cambia

### Requirement: Ingresos por el reporte diario
Con el módulo FINANZAS activo, el monto de cada medio asociado en un reporte diario de ventas SHALL registrarse como un ingreso en su cuenta, en la fecha del reporte. Cuando el reporte se corrige o un cierre de caja le suma montos, la cuenta MUST registrar solo la diferencia, con la referencia al reporte, de modo que su aporte siempre iguale el monto vigente del reporte.

#### Scenario: Reporte del día
- **WHEN** se registra el reporte del 2026-12-03 con Yape 594.00 y Yape está asociado a "BCP Tienda"
- **THEN** "BCP Tienda" registra un ingreso de 594.00 con fecha 2026-12-03 y la referencia al reporte

#### Scenario: Corrección del reporte
- **WHEN** el reporte se corrige y Yape pasa de 594.00 a 610.00
- **THEN** "BCP Tienda" registra un ingreso de 16.00 y el aporte del reporte a la cuenta queda en 610.00

#### Scenario: Reporte corregido a menos
- **WHEN** después Yape se corrige a 580.00
- **THEN** "BCP Tienda" registra un egreso de 30.00 y el aporte queda en 580.00

### Requirement: Liquidación de tarjeta
Lo cobrado con un medio asociado a una cuenta TARJETA SHALL quedar por liquidar en esa cuenta, agrupado por fecha de venta. Para cada grupo el sistema MUST proponer el abono neto (bruto menos la comisión) y su fecha esperada (fecha de venta más los días de abono). Un usuario con FINANZAS:OPERAR SHALL confirmarlo con el monto y la fecha reales.

#### Scenario: Ventas con tarjeta del día
- **WHEN** el 2026-12-03 se cobran 200.00 con tarjeta en una cuenta TARJETA con 3.50 % de comisión y 2 días de abono
- **THEN** la cuenta del POS tiene 200.00 por liquidar y se propone un abono de 193.00 para el 2026-12-05

#### Scenario: Grupo con anulación
- **WHEN** después se anula una venta de ese día pagada con 40.00 en tarjeta
- **THEN** el grupo del 2026-12-03 queda en 160.00 por liquidar y la propuesta se recalcula a 154.40

### Requirement: Confirmación del abono de tarjeta
Al confirmar un abono, la cuenta TARJETA SHALL bajar en el bruto del grupo, la cuenta de abono SHALL subir en el monto recibido y la diferencia MUST registrarse como comisión con naturaleza GASTO_FINANCIERO. Un monto recibido mayor que el bruto MUST rechazarse. Los grupos cuya fecha esperada pasó sin confirmarse MUST mostrarse como vencidos.

#### Scenario: Abono con otra comisión
- **WHEN** se confirma el abono del grupo de 200.00 con 192.50 recibidos el 2026-12-05
- **THEN** el POS baja en 200.00, "BCP Tienda" sube en 192.50 y se registra una comisión de 7.50 como GASTO_FINANCIERO

#### Scenario: Abono mayor que lo vendido
- **WHEN** se intenta confirmar ese grupo con 205.00
- **THEN** el sistema rechaza la confirmación con un error de validación

#### Scenario: Abono atrasado
- **WHEN** el 2026-12-08 se consulta lo por liquidar y el grupo del 2026-12-03 sigue sin confirmar
- **THEN** el grupo aparece vencido desde el 2026-12-05

### Requirement: Traslados entre cuentas y a la caja
Un usuario con FINANZAS:OPERAR SHALL trasladar dinero entre dos cuentas BANCO, BILLETERA u OTRA, y retirar dinero de una cuenta a la sesión de caja abierta que le corresponde. Los traslados tienen naturaleza TRASLADO, no son gasto ni venta y MUST NOT superar el saldo de la cuenta de origen (SALDO_CUENTA_INSUFICIENTE).

#### Scenario: Transferencia entre cuentas
- **WHEN** se transfieren 500.00 de "BCP Tienda" a "Interbank Norte"
- **THEN** "BCP Tienda" baja en 500.00, "Interbank Norte" sube en 500.00 y ninguno cuenta como gasto

#### Scenario: Retiro para la caja
- **WHEN** el cajero retira 200.00 de "BCP Tienda" para tener vuelto en su sesión abierta
- **THEN** "BCP Tienda" baja en 200.00 y la sesión registra un ingreso "Retiro de banco" de 200.00 que no es venta

#### Scenario: Saldo insuficiente
- **WHEN** se intenta transferir 900.00 de una cuenta con saldo 350.00
- **THEN** el sistema rechaza el traslado con SALDO_CUENTA_INSUFICIENTE indicando el saldo disponible

### Requirement: Movimientos manuales de cuenta
Un usuario con FINANZAS:OPERAR SHALL registrar ingresos y egresos manuales en una cuenta BANCO, BILLETERA u OTRA, con una categoría de las listas de caja (y su naturaleza), monto positivo, fecha, motivo y referencia opcional. Un egreso MUST NOT superar el saldo. Las cuentas TARJETA MUST NOT recibir movimientos manuales. FINANZAS:GESTIONAR SHALL anular un movimiento manual con motivo, registrando su reversión.

#### Scenario: Luz pagada por banca móvil
- **WHEN** se registra un egreso de 85.00 en "BCP Tienda" con la categoría "Servicios básicos"
- **THEN** la cuenta baja en 85.00 y el movimiento se reporta como GASTO

#### Scenario: Egreso mayor que el saldo
- **WHEN** se intenta registrar un egreso de 400.00 en una cuenta con saldo 350.00
- **THEN** el sistema rechaza el egreso con SALDO_CUENTA_INSUFICIENTE

#### Scenario: Movimiento en el POS
- **WHEN** se intenta registrar un egreso manual en la cuenta TARJETA "POS Niubiz"
- **THEN** el sistema rechaza el movimiento con un error de regla de negocio

### Requirement: Ajuste al saldo del extracto
Un usuario con FINANZAS:GESTIONAR SHALL ajustar el saldo de una cuenta al saldo de su extracto a una fecha, con una nota obligatoria. El sistema MUST registrar un movimiento AJUSTE por la diferencia entre el saldo calculado a esa fecha y el del extracto; si no hay diferencia, no registra nada.

#### Scenario: Extracto con menos
- **WHEN** "BCP Tienda" tiene saldo 1850.00 al 2026-12-10 y se ajusta al extracto con 1842.50 y la nota "Cobro de mantenimiento"
- **THEN** se registra un AJUSTE de −7.50 y el saldo queda en 1842.50

#### Scenario: Ajuste sin nota
- **WHEN** se intenta ajustar el saldo sin nota
- **THEN** el sistema rechaza el ajuste con un error de validación

### Requirement: Consulta de cuentas y movimientos
Un usuario con FINANZAS:VER SHALL consultar las cuentas con su saldo y su monto por liquidar, y los movimientos de una cuenta por rango de fechas con saldo inicial, saldo acumulado por movimiento, origen, referencia, naturaleza, quién lo registró y un resumen de ingresos y egresos por naturaleza. Las reversiones MUST mostrarse junto con el movimiento que revierten.

#### Scenario: Movimientos de diciembre
- **WHEN** se consultan los movimientos de "BCP Tienda" del 2026-12-01 al 2026-12-31 con saldo inicial 1200.00, ingresos por Yape de 594.00 y un egreso por luz de 85.00
- **THEN** la consulta muestra saldo inicial 1200.00, los dos movimientos con su saldo acumulado y saldo final 1709.00

### Requirement: Posición de dinero
Un usuario con FINANZAS:VER SHALL consultar la posición de dinero de la empresa o de una sede: efectivo esperado de las sesiones de caja abiertas, saldo del fondo de guardado (general y apartados), saldo de cada cuenta y monto por liquidar de las cuentas TARJETA, con su total. Sin el módulo CAJA, la posición muestra solo las cuentas.

#### Scenario: Cuánto dinero hay
- **WHEN** la sede tiene una sesión abierta con 300.00 esperados, un fondo con 800.00, "BCP Tienda" con 1709.00 y el POS con 160.00 por liquidar
- **THEN** la posición muestra cada monto y un total de 2969.00

### Requirement: Cuentas solo con el módulo activo
Sin el módulo FINANZAS activo, las ventas, los cobros, el reporte diario, la caja y el fondo SHALL funcionar como antes y MUST NOT mover cuentas. Las cuentas solo reciben movimientos automáticos desde que el módulo está activo; lo anterior se refleja con el saldo inicial o un ajuste.

#### Scenario: Ventas antes de activar
- **WHEN** se vendió por Yape antes de activar FINANZAS y luego se activa el módulo
- **THEN** esas ventas no generan movimientos en ninguna cuenta

### Requirement: Reversión de una venta con devoluciones
Al anular una venta que tuvo devoluciones reembolsadas en efectivo, Finanzas SHALL revertir por cada medio solo lo que queda tras descontar lo ya reembolsado. Lo reembolsado se descuenta primero de los medios de efectivo y luego de los demás medios, salvo los a cuenta y los en línea, en el orden de los pagos, igual que en la caja. Un medio con resto menor que su ingreso MUST revertir solo ese resto, y uno sin resto MUST NOT mover su cuenta.

#### Scenario: Venta con Yape y devolución en efectivo
- **WHEN** una venta de 100.00 pagada por Yape, asociado a "BCP Tienda", tiene una devolución de 30.00 reembolsada en efectivo y luego se anula
- **THEN** "BCP Tienda" registra un egreso de reversión de 70.00 con la referencia a la venta, su saldo queda 30.00 por encima del inicial y la caja tiene un egreso de 30.00 en efectivo por la devolución

#### Scenario: Pago mixto con efectivo
- **WHEN** una venta de 100.00 pagada con 50.00 en efectivo y 50.00 por Yape, asociado a "BCP Tienda", tiene una devolución de 30.00 en efectivo y luego se anula
- **THEN** "BCP Tienda" registra un egreso de reversión de 50.00 y la caja registra en la anulación un egreso de 20.00 en efectivo

#### Scenario: Medio sin resto
- **WHEN** una venta de 100.00 pagada con 50.00 por Yape, asociado a "BCP Tienda", y 50.00 por transferencia, asociada a "BBVA Tienda", tiene una devolución de 60.00 en efectivo y luego se anula
- **THEN** "BCP Tienda" no registra ninguna reversión y "BBVA Tienda" registra un egreso de reversión de 40.00

#### Scenario: Venta con tarjeta y devolución en efectivo
- **WHEN** el 2026-12-03 una venta de 40.00 con tarjeta en una cuenta TARJETA tiene una devolución de 10.00 en efectivo y luego se anula
- **THEN** el grupo por liquidar del 2026-12-03 baja en 30.00, no en 40.00

#### Scenario: Venta sin devoluciones
- **WHEN** se anula una venta de 50.00 pagada por Yape, asociado a "BCP Tienda", que no tuvo devoluciones
- **THEN** "BCP Tienda" registra un egreso de reversión de 50.00, como antes

### Requirement: Cuentas solo de las sedes del usuario
Un usuario sin acceso a todas las sedes SHALL ver y operar solo las cuentas de sus sedes y las que no tienen sede, con sus movimientos, liquidaciones y medios de pago. Leer una cuenta de otra sede MUST responder 404; editarla, activarla, ajustarla, mover su dinero, anular sus movimientos o confirmar sus liquidaciones MUST responder 403 `SEDE_NO_PERMITIDA` sin guardar nada. Un traslado, un retiro, la cuenta de abono de una tarjeta y un medio de pago MUST NOT usar la cuenta de una sede sin acceso para el usuario.

#### Scenario: Movimientos de la cuenta de otra sede
- **WHEN** un usuario de NORTE pide los movimientos de "Banco Centro"
- **THEN** el sistema responde 404

#### Scenario: Traslado desde la cuenta de otra sede
- **WHEN** un usuario de NORTE traslada 100.00 de "Banco Centro" a "Banco Norte"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y los dos saldos no cambian

#### Scenario: Cuenta de toda la empresa
- **WHEN** un usuario de NORTE registra un egreso manual en una cuenta sin sede
- **THEN** el sistema lo registra

### Requirement: Configuración de cuentas de toda la empresa
Crear, editar, activar o desactivar una cuenta sin sede, quitarle o ponerle la sede a una cuenta, y asociar un medio de pago para toda la empresa SHALL exigir acceso a todas las sedes. Sin él MUST responder 403 `SEDE_NO_PERMITIDA` sin guardar nada. Desactivar una cuenta con un medio de pago asociado para toda la empresa, o para una sede sin acceso para el usuario, MUST responder lo mismo. Un medio de pago que va a la cuenta de una sede sin acceso para el usuario MUST mostrarse sin el nombre de la cuenta.

#### Scenario: Desactivar la cuenta que recibe los cobros de todos
- **WHEN** Yape de toda la empresa va a "Banco Norte" y un usuario de NORTE desactiva esa cuenta
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA`, la cuenta sigue activa y Yape sigue asociado

#### Scenario: Medio de pago de toda la empresa
- **WHEN** un usuario de NORTE asocia Yape a "Interbank Norte" sin indicar sede
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y los cobros de las otras sedes siguen yendo a su cuenta

### Requirement: Operaciones simultáneas sobre una cuenta
El saldo de una cuenta MUST incluir todos sus movimientos, aunque varias operaciones lleguen a la vez. Confirmar un abono de tarjeta o anular un movimiento manual MUST aplicarse una sola vez: si coinciden dos peticiones, la segunda SHALL responder 409 sin mover dinero.

#### Scenario: Dos cobros a la vez en la misma cuenta
- **WHEN** en una cuenta con 1000.00 entran a la vez dos cobros por Yape, de 40.00 y de 30.00
- **THEN** los dos quedan registrados y el saldo es 1070.00

#### Scenario: Dos confirmaciones del mismo abono
- **WHEN** dos personas confirman a la vez el abono de 96.00 de una venta con tarjeta de 100.00
- **THEN** la cuenta del banco recibe 96.00 una sola vez y la segunda petición responde 409

#### Scenario: Venta con tarjeta durante la confirmación
- **WHEN** entra una venta de 50.00 con tarjeta justo antes de confirmar el grupo de ese día, que tenía 100.00
- **THEN** la confirmación cuenta 150.00 vendidos

#### Scenario: Dos anulaciones del mismo movimiento
- **WHEN** dos personas anulan a la vez un egreso manual de 100.00
- **THEN** los 100.00 vuelven a la cuenta una sola vez y la segunda petición responde 409

### Requirement: Entradas automáticas a una cuenta que se desactiva
Una venta, un cobro o un reporte del día MUST NOT registrar una entrada en una cuenta inactiva. Si la cuenta se desactiva mientras la operación espera, esta SHALL registrarse como si su medio de pago no tuviera cuenta asociada.

#### Scenario: Venta durante la desactivación
- **WHEN** se desactiva una cuenta con saldo 0.00 y a la vez entra una venta de 40.00 con su medio de pago
- **THEN** la venta queda registrada, la cuenta queda inactiva y su saldo sigue en 0.00
