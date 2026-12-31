# tienda/planilla Specification

## Purpose

Calcula y registra lo que se paga a cada empleado en su periodo: lo trabajado según la asistencia y sus condiciones de pago, menos adelantos, consumos y pagos ya entregados. Registra también de dónde salió el dinero y liquida lo pendiente cuando un empleado cesa.

## Requirements

### Requirement: Acceso a la planilla
Las operaciones de planilla SHALL requerir que el módulo PLANILLA tenga acceso efectivo en la empresa y el permiso correspondiente:
- PLANILLA:VER para consultar.
- PLANILLA:GESTIONAR para generar, editar, recalcular, confirmar y anular periodos.
- PLANILLA:PAGAR para pagar y anular pagos.

Un periodo de otra empresa MUST NOT ser visible.

#### Scenario: Módulo no contratado
- **WHEN** un usuario de una empresa sin el módulo PLANILLA consulta los pagos por hacer
- **THEN** el sistema responde 403 indicando que el módulo no está activo

#### Scenario: Sin permiso para pagar
- **WHEN** un usuario con PLANILLA:GESTIONAR pero sin PLANILLA:PAGAR intenta pagar un periodo
- **THEN** el sistema responde 403

#### Scenario: Periodo de otra empresa
- **WHEN** un usuario consulta el id de un periodo que pertenece a otra empresa
- **THEN** el sistema responde 404

### Requirement: Periodos de pago por empleado
Cada empleado SHALL tener periodos de pago consecutivos según su frecuencia:
- DIARIA: cada día.
- SEMANAL: los 7 días que terminan en su día de pago.
- QUINCENAL: del 1 al 15 y del 16 al fin de mes.
- MENSUAL: el mes calendario.
- AL_TERMINO: un solo periodo, que se paga con la liquidación.

El primer periodo empieza en la fecha de inicio de pagos del empleado. Cada periodo siguiente empieza el día después del último periodo no anulado.

#### Scenario: Semana que termina el día de pago
- **WHEN** Brígida cobra los martes y su último periodo terminó el martes 2
- **THEN** su siguiente periodo va del miércoles 3 al martes 9

#### Scenario: Primer periodo incompleto
- **WHEN** Showy cobra los martes y su inicio de pagos es el jueves 4
- **THEN** su primer periodo va del jueves 4 al martes 9

#### Scenario: Personal de apoyo pagado a diario
- **WHEN** un empleado EVENTUAL tiene frecuencia DIARIA
- **THEN** cada día trabajado es un periodo que se puede pagar al cierre de ese día

### Requirement: Pagos por hacer
Un usuario con PLANILLA:VER SHALL consultar, para una sede y una fecha, los pagos por hacer:
- los periodos de empleados activos que terminan en esa fecha o antes y no se han generado;
- los periodos generados que no están pagados.

Un usuario con PLANILLA:GESTIONAR SHALL generar en BORRADOR un periodo o todos los que vencen. Un periodo que termina después de hoy MUST rechazarse con la regla PERIODO_EN_CURSO.

#### Scenario: Martes en la tienda
- **WHEN** el martes 9 se consultan los pagos por hacer de la sede, Brígida y Showy cobran los martes y Leonardo cobra los viernes
- **THEN** la lista muestra los periodos de Brígida y Showy que terminan el martes 9, y no el de Leonardo

#### Scenario: Pago atrasado
- **WHEN** el periodo de Melany terminó el miércoles 3 y nunca se generó
- **THEN** el martes 9 aparece como pago por hacer atrasado

#### Scenario: Periodo en curso
- **WHEN** el lunes 8 se intenta generar el periodo de Brígida que termina el martes 9
- **THEN** el sistema rechaza la generación con la regla PERIODO_EN_CURSO

### Requirement: Cálculo del pago por día
Para un empleado con pago por día, el periodo SHALL sumar, con la tarifa vigente de cada día:
- los días COMPLETO a su tarifa de día completo;
- los días MEDIO_DIA a su tarifa de medio día;
- las horas extra a su tarifa de hora extra.

DESCANSO y las faltas no suman. El periodo MUST listar los días sin marcar, que no suman. Los importes se redondean a dos decimales, con las mitades hacia arriba.

#### Scenario: Semana de Brígida
- **WHEN** Brígida cobra 40.00 por día completo y 20.00 por medio día, y en su semana tiene 5 días completos, 1 medio día y 1 descanso
- **THEN** la base de su periodo es 220.00

#### Scenario: Horas extra
- **WHEN** Anyi tiene en su semana un medio día con 2 horas extra y su tarifa de hora extra es 6.00
- **THEN** el periodo suma 12.00 por horas extra

#### Scenario: Días sin marcar
- **WHEN** el periodo de Melany tiene el jueves sin marcar
- **THEN** el periodo lista el jueves como sin marcar y no lo paga

### Requirement: Cálculo con sueldo fijo
Para un empleado con sueldo fijo, el periodo SHALL partir del sueldo del periodo. El valor del día es ese sueldo entre 30, 15 o 7, según sea mensual, quincenal o semanal, y se aplica así:
- Si el empleado empezó o cesó dentro del periodo, el sueldo se prorratea por días calendario.
- Cada falta descuenta un valor del día, y cada medio día, medio valor del día.
- DESCANSO no descuenta.
- Las horas extra se pagan a su tarifa.

#### Scenario: Mes con faltas
- **WHEN** un cajero de 1200.00 mensuales tiene en el mes 2 faltas y 1 medio día
- **THEN** su periodo muestra base 1200.00, descuento por faltas 80.00 y descuento por medios días 20.00

#### Scenario: Ingreso a mitad de mes
- **WHEN** un cajero de 1200.00 mensuales empezó el 21 de enero
- **THEN** su base de enero es 440.00 (11 días a 40.00)

### Requirement: Descuento de cargos
Para un empleado con cargos pendientes (adelantos y consumos), el periodo SHALL proponer como descuento de cargos el menor valor entre:
- el total pendiente;
- los ingresos del periodo menos sus demás descuentos.

El encargado MAY fijar un descuento menor, desde 0.00. Al confirmar, el descuento MUST aplicarse primero a los cargos más antiguos. Lo no descontado queda pendiente para el siguiente periodo.

#### Scenario: Adelanto descontado completo
- **WHEN** la base de Brígida es 220.00 y tiene un adelanto pendiente de 41.00
- **THEN** el periodo propone un descuento de cargos de 41.00 y un neto de 179.00

#### Scenario: Prenda y adelanto
- **WHEN** Melany tiene un consumo de 35.00 por una prenda y un adelanto de 10.00, y su base es 200.00
- **THEN** el periodo descuenta 45.00 y muestra cada cargo por separado

#### Scenario: Cargos mayores que el pago
- **WHEN** la base es 220.00 y los cargos pendientes suman 300.00
- **THEN** el periodo propone descontar 220.00, el neto es 0.00 y al confirmar quedan 80.00 pendientes

#### Scenario: Descuento reducido por el encargado
- **WHEN** el encargado fija en 20.00 el descuento de un adelanto pendiente de 50.00 y confirma
- **THEN** el adelanto queda con 30.00 por descontar

### Requirement: Pagos a cuenta desde la caja
El periodo SHALL descontar como pagos a cuenta los egresos de caja con naturaleza PAGO_PERSONAL que:
- están a nombre del empleado, en la sede y con fecha dentro del periodo;
- no los originó un pago de planilla;
- no los usa otro periodo no anulado.

El encargado MAY excluir un pago a cuenta, y ese pago queda disponible para otro periodo.

#### Scenario: Pago adelantado en la caja
- **WHEN** la base de Leonardo es 240.00 y a mitad de semana se le pagaron 100.00 desde la caja como PAGO_PERSONAL a su nombre
- **THEN** el periodo muestra un pago a cuenta de 100.00 con referencia al movimiento y un neto de 140.00

#### Scenario: Pago a cuenta ya usado
- **WHEN** un egreso PAGO_PERSONAL ya se descontó en un periodo confirmado y se genera otro periodo que cubre su fecha
- **THEN** el nuevo periodo no vuelve a descontarlo

### Requirement: Conceptos manuales y neto
En un periodo en BORRADOR, el encargado SHALL agregar, editar y quitar conceptos manuales: bonos (ingreso) y otros descuentos, con descripción y monto mayor que cero.

El neto es la base, más los bonos y las horas extra, menos las faltas, los pagos a cuenta, los cargos y los otros descuentos. El neto MUST NOT quedar negativo: una edición que lo haga negativo se rechaza con la regla NETO_NEGATIVO.

#### Scenario: Bono
- **WHEN** el encargado agrega a Brígida un bono "Inventario" de 30.00
- **THEN** los ingresos y el neto del periodo suben en 30.00

#### Scenario: Descuento que deja el neto negativo
- **WHEN** un periodo tiene un neto de 30.00 y el encargado agrega un descuento de 50.00
- **THEN** el sistema rechaza el concepto con la regla NETO_NEGATIVO

### Requirement: Recálculo del borrador
Mientras está en BORRADOR, un periodo SHALL admitir recalcularse o eliminarse. Recalcular MUST volver a tomar la asistencia, las tarifas, los cargos y los pagos a cuenta vigentes, y MUST conservar los conceptos manuales.

#### Scenario: Recálculo tras corregir la asistencia
- **WHEN** después de generar el periodo de Melany se marca su jueves como COMPLETO y se recalcula
- **THEN** la base incluye el jueves y se conserva el bono manual que tenía

### Requirement: Confirmación del periodo
Un usuario con PLANILLA:GESTIONAR SHALL confirmar un periodo en BORRADOR. La confirmación MUST:
- rechazarse con ASISTENCIA_INCOMPLETA si quedan días sin marcar en el periodo;
- rechazarse con PERIODO_DESACTUALIZADO si un cargo ya no tiene el saldo que se va a descontar;
- aplicar los descuentos de cargos y reservar los pagos a cuenta;
- cerrar la asistencia de sus días;
- marcar como pagado, sin mover dinero, un periodo con neto 0.00.

#### Scenario: Confirmación
- **WHEN** se confirma el periodo de Brígida con un descuento de 41.00 de su adelanto
- **THEN** el periodo queda CONFIRMADO y el adelanto queda DESCONTADO con saldo 0.00

#### Scenario: Asistencia incompleta
- **WHEN** se intenta confirmar el periodo de Melany con el jueves sin marcar
- **THEN** el sistema rechaza la confirmación con la regla ASISTENCIA_INCOMPLETA indicando el jueves

#### Scenario: Cargos cambiados
- **WHEN** el periodo propone descontar 41.00 pero el adelanto ya no tiene ese saldo pendiente
- **THEN** la confirmación se rechaza con la regla PERIODO_DESACTUALIZADO

### Requirement: Anulación de periodos
Un periodo en BORRADOR, o CONFIRMADO sin pagos vigentes, SHALL poder anularse con motivo. Al anular un periodo CONFIRMADO:
- los cargos MUST recuperar el saldo descontado;
- los pagos a cuenta MUST quedar disponibles;
- su asistencia MUST volver a ser editable.

Un periodo con pagos vigentes MUST NOT anularse.

#### Scenario: Anulación de un periodo confirmado
- **WHEN** se anula con motivo el periodo confirmado de Brígida que había descontado 41.00 de su adelanto
- **THEN** el periodo queda ANULADO y el adelanto vuelve a PENDIENTE con saldo 41.00

#### Scenario: Anulación con pagos
- **WHEN** se intenta anular un periodo con un pago vigente
- **THEN** el sistema rechaza la anulación con conflicto indicando que primero se anule el pago

### Requirement: Pago de periodos
Un usuario con PLANILLA:PAGAR SHALL pagar periodos CONFIRMADOS, o en BORRADOR, que se confirman en la misma operación. Se paga uno o varios a la vez, y cada periodo por su neto completo en un solo pago con origen CAJA, FONDO o EXTERNO.

El pago acepta clave de idempotencia. Un pago de varios periodos MUST registrarse completo o no registrarse. El periodo pagado MUST quedar PAGADO.

#### Scenario: Confirmar y pagar en un paso
- **WHEN** la cajera paga desde la caja el periodo en BORRADOR de Brígida con neto 179.00
- **THEN** el periodo se confirma, queda PAGADO y la grilla marca el martes como día de pago

#### Scenario: Pago repetido
- **WHEN** se reenvía el mismo pago con la misma clave de idempotencia
- **THEN** el sistema devuelve el pago ya registrado sin registrar otro movimiento

#### Scenario: Pago por transferencia
- **WHEN** se paga un periodo como EXTERNO con medio "Transferencia BCP" y número de operación 123456
- **THEN** el periodo queda pagado con ese medio y número, y ni la caja ni el fondo cambian

### Requirement: Pago desde la caja
Un pago con origen CAJA o FONDO SHALL requerir el módulo CAJA con acceso efectivo (regla CAJA_NO_DISPONIBLE). El origen CAJA:
- requiere una sesión abierta determinable según MODO_CAJA, aunque CAJA_OBLIGATORIA esté inactivo (regla CAJA_NO_ABIERTA);
- registra un egreso de efectivo PAGO_PERSONAL con el empleado y la referencia al pago, que cuenta como gasto del día;
- en modo DETALLADO o AMBOS, no puede superar el efectivo esperado (regla EFECTIVO_INSUFICIENTE).

#### Scenario: Pago desde la caja
- **WHEN** se paga desde la caja el periodo de Brígida con neto 179.00 y la sesión tiene 500.00 de efectivo esperado
- **THEN** la sesión registra un egreso de 179.00 con naturaleza PAGO_PERSONAL a nombre de Brígida

#### Scenario: Caja sin sesión abierta
- **WHEN** se intenta pagar desde la caja y no hay una sesión abierta determinable
- **THEN** el sistema rechaza el pago con la regla CAJA_NO_ABIERTA

### Requirement: Pago desde el fondo de guardado
Un pago con origen FONDO SHALL registrar una salida PAGO_PERSONAL del saldo general o del apartado indicado del fondo de guardado de la sede, con el empleado como responsable. Si el saldo no alcanza, el pago MUST rechazarse con la regla SALDO_INSUFICIENTE.

#### Scenario: Varios periodos desde el fondo
- **WHEN** se pagan desde el saldo general del fondo tres periodos por 1500.00 en total y el saldo es 2000.00
- **THEN** el fondo registra tres salidas PAGO_PERSONAL y su saldo queda en 500.00

#### Scenario: Fondo insuficiente
- **WHEN** se intenta pagar desde el fondo un periodo de 1200.00 y el saldo general es 800.00
- **THEN** el sistema rechaza el pago con la regla SALDO_INSUFICIENTE y el periodo sigue sin pagar

### Requirement: Anulación de pagos de planilla
Un usuario con PLANILLA:PAGAR SHALL anular un pago vigente con motivo obligatorio. Según el origen del pago:
- CAJA: registra un ingreso de reversión con naturaleza PAGO_PERSONAL en la sesión abierta determinable; si no la hay, se rechaza con CAJA_NO_ABIERTA.
- FONDO: registra una entrada al mismo apartado, o al saldo general si el apartado está cerrado.
- EXTERNO: solo deja constancia.

El periodo MUST volver a CONFIRMADO.

#### Scenario: Anulación de un pago desde la caja
- **WHEN** se anula con motivo el pago de 179.00 a Brígida hecho desde la caja
- **THEN** la sesión abierta registra el ingreso de reversión de 179.00 y el periodo vuelve a CONFIRMADO

#### Scenario: Anulación sin motivo
- **WHEN** se intenta anular un pago sin motivo
- **THEN** el sistema rechaza la anulación con un error de validación

### Requirement: Consultas de planilla
Un usuario con PLANILLA:VER SHALL:
- listar periodos por sede, empleado, estado, tipo y rango de fechas;
- consultar el resumen de una fecha de pago con los totales de ingresos, descuentos, neto, pagado y por pagar;
- consultar el historial de pagos de un empleado.

#### Scenario: Resumen del martes
- **WHEN** el martes se generaron los periodos de Brígida (neto 179.00) y Showy (neto 160.00) y solo el de Brígida está pagado
- **THEN** el resumen del martes muestra neto 339.00, pagado 179.00 y por pagar 160.00

### Requirement: Boleta interna
Un usuario con PLANILLA:VER SHALL obtener la boleta interna de un periodo. La boleta MUST mostrar:
- empresa, sede y periodo;
- empleado, documento, puesto, régimen laboral y sistema de pensión;
- la asistencia por día, con las tarifas aplicadas;
- cada ingreso y cada descuento, con cada cargo y pago a cuenta;
- el neto y el estado del pago, con su fecha y origen.

#### Scenario: Boleta de Brígida
- **WHEN** se consulta la boleta del periodo pagado de Brígida
- **THEN** la boleta muestra sus 5 días completos, 1 medio día y 1 descanso, base 220.00, el adelanto de 41.00 con su fecha, neto 179.00 y el pago desde la caja

### Requirement: Liquidación por cese
Un usuario con PLANILLA:GESTIONAR SHALL generar la liquidación de un empleado CESADO que no tenga otra no anulada. Cubre desde el día siguiente a su último periodo no anulado (o desde su inicio de pagos) hasta su fecha de cese. Es como se paga a un empleado AL_TERMINO. Se calcula, confirma, paga y anula con las reglas de un periodo; sin días pendientes, la base es 0.00.

#### Scenario: Liquidación con adelanto
- **WHEN** Leonardo cobra 40.00 por día, su último periodo terminó el viernes 5, cesa el lunes 8 después de trabajar 3 días completos y tiene un adelanto pendiente de 50.00
- **THEN** la liquidación cubre del sábado 6 al lunes 8 con base 120.00, descuento de cargos 50.00 y neto 70.00

#### Scenario: Personal de apoyo al terminar
- **WHEN** un empleado EVENTUAL con frecuencia AL_TERMINO trabajó 4 días completos a 35.00 y se le cesa
- **THEN** su liquidación tiene base 140.00

#### Scenario: Empleado activo
- **WHEN** se intenta generar la liquidación de un empleado ACTIVO
- **THEN** el sistema rechaza la solicitud con la regla EMPLEADO_NO_CESADO

#### Scenario: Liquidación duplicada
- **WHEN** se intenta generar una segunda liquidación para un empleado que ya tiene una no anulada
- **THEN** el sistema rechaza la solicitud con conflicto

### Requirement: Cargos no cubiertos en la liquidación
La liquidación SHALL mostrar el total de cargos pendientes que no alcanza a descontar. Al confirmarla, el encargado MUST elegir una de dos opciones:
- condonarlo con motivo, y esos cargos quedan CONDONADOS;
- dejarlo pendiente.

#### Scenario: Cargos no cubiertos condonados
- **WHEN** la liquidación tiene base 120.00 y cargos pendientes por 200.00, y se confirma condonando lo no cubierto con motivo
- **THEN** el neto es 0.00, se descuentan 120.00 y los 80.00 restantes quedan CONDONADOS

### Requirement: Periodos y pagos de otra sede
La sede de un periodo, de sus pagos y de su boleta es la que tenía el empleado al generarlo. Consultar por identificador un periodo o su boleta MUST responder 404 si esa sede no es accesible para el usuario. Recalcular, editar, eliminar, confirmar, anular o pagar un periodo, cambiar sus conceptos o anular su pago MUST responder 403 `SEDE_NO_PERMITIDA` sin guardar nada. Generar el periodo o la liquidación de un empleado SHALL exigir acceso a la sede actual del empleado.

#### Scenario: Boleta de otra sede
- **WHEN** un usuario con acceso solo a "NORTE" pide la boleta de un periodo de "CENTRO"
- **THEN** el sistema responde 404

#### Scenario: Pago con un periodo de otra sede
- **WHEN** ese usuario paga juntos un periodo de "NORTE" y uno de "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA`, ninguno queda pagado y no sale dinero de la caja

#### Scenario: Repetición de un pago de otra sede
- **WHEN** ese usuario repite la `Idempotency-Key` con la que se pagó un periodo de "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y no muestra el pago

#### Scenario: Liquidación en otra sede
- **WHEN** ese usuario genera la liquidación de un empleado cesado de "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA`

### Requirement: Periodos de un empleado que cambió de sede
Si el empleado pasó a una sede sin acceso para el usuario, los periodos de su sede anterior y sus boletas SHALL mostrar el total de sus cargos pendientes y su descuento, sin el detalle de los cargos, en cualquier estado.

#### Scenario: Consumo en la sede nueva
- **WHEN** un empleado con un borrador en "CENTRO" pasa a "NORTE", consume S/ 25 allí, y un usuario con acceso solo a "CENTRO" recalcula el borrador
- **THEN** ve S/ 25 de cargos pendientes y ningún cargo detallado, tampoco al confirmarlo, pagarlo o ver su boleta

### Requirement: Historial de pagos de un empleado que cambió de sede
El historial de pagos de un empleado SHALL incluir solo los pagos de periodos de las sedes del usuario. Si el empleado es de una sede sin acceso, MUST responder 404.

#### Scenario: Empleado que se mudó
- **WHEN** un empleado cobró dos periodos en "CENTRO", pasó a "NORTE" y cobró uno allí, y lo consulta un usuario con acceso solo a "NORTE"
- **THEN** el historial muestra solo el pago de "NORTE"

### Requirement: Cargos usados a la vez
Un cargo del personal SHALL quedar anulado o descontado, nunca las dos cosas, aunque se anule mientras se confirma el periodo que lo descuenta. El saldo de un cargo no anulado MUST ser siempre su monto menos los descuentos vigentes.

#### Scenario: La planilla se confirma primero
- **WHEN** se anula un consumo de 40.00 mientras termina de confirmarse el periodo que lo descuenta
- **THEN** la anulación se rechaza con la regla CONSUMO_DESCONTADO y el descuento sigue vigente

#### Scenario: El consumo se anula primero
- **WHEN** se confirma un periodo que descuenta un consumo de 40.00, el único cargo pendiente del empleado, mientras termina de anularse ese consumo
- **THEN** la confirmación se rechaza con la regla PERIODO_DESACTUALIZADO y el consumo queda anulado sin descuentos

#### Scenario: Un cargo repartido en dos periodos
- **WHEN** un adelanto de 100.00 tiene 60.00 descontados en un periodo, y ese periodo se anula mientras se confirma otro que descuenta los 40.00 restantes
- **THEN** quedan 60.00 por descontar del adelanto

### Requirement: Un pago se anula una sola vez
Un pago de planilla SHALL anularse una sola vez, aunque se pida a la vez desde dos lugares. La segunda anulación MUST responder 409 sin registrar otra reversión en la caja ni en el fondo y sin cambiar el periodo.

#### Scenario: Dos anulaciones a la vez en la caja
- **WHEN** dos personas anulan a la vez el mismo pago de 179.00 hecho desde la caja
- **THEN** una recibe 200 y la otra 409, y la caja registra una sola reversión de 179.00

#### Scenario: Dos anulaciones a la vez en el fondo
- **WHEN** dos personas anulan a la vez el mismo pago de 500.00 hecho desde el fondo
- **THEN** una recibe 200 y la otra 409, y el saldo del fondo sube 500.00 una sola vez

### Requirement: Clave de idempotencia exacta en los pagos
Un pago de planilla SHALL tomarse por repetido solo si su clave de idempotencia es idéntica a la usada y pide lo mismo: el mismo origen y los periodos que se pagaron con ella. La misma clave con otros periodos u otro origen MUST responder 409 sin pagar nada. Una clave de más de 100 caracteres MUST responder 400. Un pago en el que todos los netos son 0.00 no mueve dinero y no guarda su clave.

#### Scenario: Claves parecidas
- **WHEN** se pagó un periodo con la clave "abc:def" y luego se paga otro con la clave "abc"
- **THEN** el segundo pago se registra y mueve su dinero

#### Scenario: Misma clave con otro periodo
- **WHEN** se paga el periodo de Showy con la clave que ya pagó el de Brígida
- **THEN** el sistema responde 409 CONFLICTO y el periodo de Showy sigue sin pagar

#### Scenario: Lote con un neto en cero
- **WHEN** se reenvía con la misma clave un pago de dos periodos, uno de ellos con neto 0.00
- **THEN** el sistema devuelve el pago ya registrado, sin mover dinero otra vez

#### Scenario: Mismo envío a la vez
- **WHEN** el mismo pago llega dos veces a la vez con la misma clave
- **THEN** los dos envíos reciben el mismo pago y el dinero sale una sola vez

### Requirement: Operaciones de planilla a la vez
Generar la planilla de una sede, proponer su asistencia y pagar varios periodos SHALL poder hacerse a la vez sobre los mismos empleados sin que la base de datos cancele ninguna por esperarse entre sí. Si una necesita lo que usa la otra, MUST esperar a que termine.

#### Scenario: Planilla y asistencia de la misma sede
- **WHEN** una persona genera la planilla de una sede mientras otra propone la asistencia de esa sede, con dos empleados del mismo nombre
- **THEN** las dos operaciones terminan bien, una después de la otra si hace falta

#### Scenario: Dos pagos con los mismos empleados
- **WHEN** se pagan a la vez dos grupos de periodos distintos de los mismos dos empleados, pedidos en orden contrario
- **THEN** los dos pagos se registran completos

#### Scenario: Dos pagos de varias sedes desde el fondo
- **WHEN** se pagan a la vez desde el fondo dos grupos de periodos de las mismas sedes, pedidos en orden contrario
- **THEN** los dos pagos se registran completos y cada fondo baja lo que le toca
