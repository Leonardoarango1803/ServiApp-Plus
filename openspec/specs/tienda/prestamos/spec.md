# tienda/prestamos Specification

## Purpose

Lleva los préstamos que la empresa recibe de bancos, cajas y personas, y los que otorga a otros, con la forma en que se pactaron, su cronograma o sus períodos de interés, los pagos y cobros con el origen del dinero y el uso que se dio al préstamo, para saber cuánto se debe, cuándo vence y cuánto cuestan los intereses.

## Requirements

### Requirement: Registro de préstamos
Un usuario con FINANZAS:GESTIONAR SHALL registrar un préstamo RECIBIDO u OTORGADO con contraparte (nombre, documento y teléfono opcionales), fecha de desembolso, capital mayor que cero, modalidad (INTERES_MENSUAL, MONTO_FIJO, CRONOGRAMA o CUOTA_FIJA) y nota opcional. El préstamo recibe un número correlativo por empresa (PR-0001) y queda VIGENTE. El registro MUST aceptar una clave de idempotencia.

#### Scenario: Préstamo de la Sra. Lucy
- **WHEN** se registra un préstamo RECIBIDO de "Lucy Quispe" por 5000.00 el 2026-12-01 con modalidad INTERES_MENSUAL de 100.00 por mes
- **THEN** el préstamo queda VIGENTE como PR-0001 con capital pendiente 5000.00

#### Scenario: Capital cero
- **WHEN** se intenta registrar un préstamo con capital 0.00
- **THEN** el sistema rechaza el préstamo con un error de validación

#### Scenario: Reintento con la misma clave
- **WHEN** se reenvía el registro del préstamo con la misma clave de idempotencia
- **THEN** el sistema devuelve el préstamo ya registrado sin crear otro ni repetir el desembolso

### Requirement: Desembolso del préstamo
El desembolso SHALL tener destino CAJA, FONDO, CUENTA o EXTERNO. Un préstamo RECIBIDO entra al destino como FINANCIAMIENTO; uno OTORGADO sale del destino como FINANCIAMIENTO, sin superar el dinero disponible. EXTERNO no mueve dinero del sistema. Los destinos CAJA y FONDO requieren el módulo CAJA (CAJA_NO_DISPONIBLE).

#### Scenario: Préstamo recibido en el banco
- **WHEN** se registra un préstamo RECIBIDO de Caja Arequipa por 3000.00 con destino la cuenta "BCP Tienda"
- **THEN** "BCP Tienda" registra un ingreso de 3000.00 con naturaleza FINANCIAMIENTO y la referencia al préstamo

#### Scenario: Préstamo otorgado sin efectivo suficiente
- **WHEN** en modo DETALLADO se intenta otorgar 500.00 desde una sesión con 300.00 de efectivo esperado
- **THEN** el sistema rechaza el préstamo indicando el efectivo disponible

#### Scenario: Dinero que no pasa por la tienda
- **WHEN** se registra un préstamo RECIBIDO con destino EXTERNO porque el dueño lo recibió en su cuenta personal
- **THEN** el préstamo queda VIGENTE sin movimientos en la caja, el fondo ni las cuentas

### Requirement: Períodos de interés mensual
En la modalidad INTERES_MENSUAL el interés SHALL pactarse como monto fijo o como porcentaje del capital pendiente al inicio de cada período. Los períodos van de la fecha de desembolso al mismo día del mes siguiente, o al último día si ese mes es más corto. El interés de cada período vence al final de este. El interés no pagado se acumula sin generar interés y MUST NOT descontarse del capital.

#### Scenario: Interés de la Sra. Lucy
- **WHEN** el 2027-02-10 se consulta el préstamo de Lucy de 5000.00 desembolsado el 2026-12-01 a 100.00 por mes, sin pagos
- **THEN** los períodos que terminaron el 2027-01-01 y el 2027-02-01 tienen 100.00 de interés vencido cada uno, el período en curso termina el 2027-03-01 y el capital pendiente sigue en 5000.00

#### Scenario: Porcentaje sobre lo que se debe
- **WHEN** un préstamo de 5000.00 al 5 % mensual recibe en su primer período una devolución de 2000.00 de capital
- **THEN** el interés del primer período es 250.00 y el del segundo es 150.00

#### Scenario: Mes más corto
- **WHEN** un préstamo INTERES_MENSUAL se desembolsa el 2027-01-31
- **THEN** su primer período termina el 2027-02-28 y el segundo el 2027-03-31

### Requirement: Pagos de un préstamo con interés mensual
Un pago o cobro de un préstamo INTERES_MENSUAL SHALL indicar cuánto es interés y cuánto es capital. El interés se aplica a los períodos más antiguos y puede cubrir el período en curso, pero no los siguientes. El capital baja el capital pendiente y MUST NOT superarlo. Lo que exceda lo permitido MUST rechazarse con PAGO_EXCEDE_DEUDA.

#### Scenario: Lucy cobra su interés
- **WHEN** el 2027-01-02 se pagan 100.00 de interés del préstamo de Lucy
- **THEN** el período que terminó el 2027-01-01 queda PAGADO y el capital pendiente sigue en 5000.00

#### Scenario: Devolución en partes
- **WHEN** se devuelven 2000.00 de capital de un préstamo con 5000.00 pendientes
- **THEN** el capital pendiente queda en 3000.00 y el préstamo sigue VIGENTE

#### Scenario: Interés de meses futuros
- **WHEN** se intenta pagar 300.00 de interés cuando solo hay 100.00 vencidos y 100.00 del período en curso
- **THEN** el sistema rechaza el pago con PAGO_EXCEDE_DEUDA

### Requirement: Cancelación de un préstamo con interés mensual
Al devolver todo el capital pendiente SHALL elegirse el interés del período en curso: COMPLETO, PROPORCIONAL (interés del período por días transcurridos sobre días del período, a dos decimales) o SIN_INTERES. El interés vencido de períodos anteriores MUST estar pagado o condonado (INTERES_PENDIENTE). Con todo cubierto el préstamo queda CANCELADO.

#### Scenario: Lucy recibe su capital a mitad del mes
- **WHEN** el 2027-01-16, con el período del 2027-01-01 al 2027-02-01 en curso (31 días) y sin interés vencido, se devuelven los 5000.00 eligiendo PROPORCIONAL
- **THEN** el interés del período es 48.39, se paga junto con el capital y el préstamo queda CANCELADO

#### Scenario: El dueño decide pagar el mes completo
- **WHEN** en la misma situación se elige COMPLETO
- **THEN** el interés del período es 100.00 y el préstamo queda CANCELADO

#### Scenario: Cancelación sin elegir
- **WHEN** se devuelve todo el capital sin indicar cómo se cobra el período en curso
- **THEN** el sistema rechaza el pago con un error de validación

#### Scenario: Interés vencido sin pagar
- **WHEN** se devuelve todo el capital y queda un período anterior con 100.00 de interés sin pagar ni condonar
- **THEN** el sistema rechaza el pago con INTERES_PENDIENTE indicando el monto

### Requirement: Condonación de interés
Un usuario con FINANZAS:GESTIONAR SHALL condonar total o parcialmente el interés de períodos o cuotas, con nota obligatoria. La condonación no mueve dinero, baja el interés pendiente y MUST quedar en el historial del préstamo con quién la hizo.

#### Scenario: Lucy perdona un mes
- **WHEN** se condonan los 100.00 del período que terminó el 2027-02-01 con la nota "Acuerdo con Lucy"
- **THEN** ese período queda sin interés pendiente y el historial muestra la condonación

### Requirement: Cuotas de monto fijo
En la modalidad MONTO_FIJO SHALL indicarse el total a devolver (no menor que el capital), el número de cuotas, la frecuencia (DIARIA, SEMANAL, QUINCENAL o MENSUAL) y la primera fecha. Las cuotas son iguales a dos decimales y la última ajusta el redondeo. La diferencia entre total y capital es interés, repartido igual entre las cuotas. En DIARIA se puede saltar los domingos.

#### Scenario: Prestamista semanal
- **WHEN** se registra un préstamo de 1000.00 a devolver 1200.00 en 10 cuotas semanales desde el 2026-12-07
- **THEN** cada cuota es de 120.00, con 20.00 de interés y 100.00 de capital, y la última vence el 2027-02-08

#### Scenario: Cuotas diarias sin domingo
- **WHEN** un préstamo diario que salta domingos tiene su primera cuota el sábado 2026-12-12
- **THEN** la segunda cuota vence el lunes 2026-12-14

#### Scenario: Total menor que el capital
- **WHEN** se intenta registrar un préstamo de 1000.00 a devolver 900.00
- **THEN** el sistema rechaza el préstamo con un error de validación

### Requirement: Cronograma del banco
En la modalidad CRONOGRAMA SHALL ingresarse las cuotas que entrega la entidad, cada una con vencimiento, capital, interés y otros cargos (seguros, comisiones), no negativos y con vencimientos crecientes. La suma del capital de las cuotas MUST igualar el capital del préstamo (CRONOGRAMA_NO_CUADRA, con la diferencia).

#### Scenario: Cronograma de Caja Arequipa
- **WHEN** se registra un préstamo de 3000.00 con cuotas al 2027-01-10 (capital 980.00, interés 90.00, cargos 5.00), 2027-02-10 (1000.00, 60.00, 5.00) y 2027-03-10 (1020.00, 30.60, 5.00)
- **THEN** el préstamo queda con tres cuotas de 1075.00, 1065.00 y 1055.60

#### Scenario: Capital que no suma
- **WHEN** las cuotas suman 2990.00 de capital para un préstamo de 3000.00
- **THEN** el sistema rechaza el cronograma con CRONOGRAMA_NO_CUADRA indicando la diferencia de 10.00

### Requirement: Cuota fija calculada
En la modalidad CUOTA_FIJA SHALL indicarse la tasa efectiva anual o mensual, el número de cuotas mensuales, el primer vencimiento y otros cargos fijos por cuota opcionales. La TEA se convierte a TEM como (1+TEA)^(1/12)−1. La cuota es fija y el interés de cada cuota es el saldo por la TEM, a dos decimales; la última ajusta el saldo a cero. El cronograma MUST poder simularse sin registrar.

#### Scenario: Simulación de un préstamo bancario
- **WHEN** se simulan 10000.00 a una TEM de 2 % en 12 cuotas
- **THEN** la cuota es 945.60, la primera tiene 200.00 de interés y 745.60 de capital, y el saldo después de la última es 0.00

#### Scenario: Tasa anual
- **WHEN** se simula con una TEA de 30 %
- **THEN** el cronograma usa una TEM de 2.2104 %

#### Scenario: Simular no registra
- **WHEN** se simula un cronograma
- **THEN** no se crea ningún préstamo ni movimiento de dinero

### Requirement: Pagos y cobros de cuotas
En las modalidades con cuotas, un pago o cobro SHALL aplicarse a la cuota más antigua con saldo, primero a otros cargos, después a interés y al final a capital; lo que sobre pasa a las cuotas siguientes. Una cuota queda PENDIENTE, PARCIAL o PAGADA, y VENCIDA si pasó su fecha con saldo. El pago MUST aceptar una clave de idempotencia y MUST NOT superar lo pendiente (PAGO_EXCEDE_DEUDA).

#### Scenario: Pago parcial de la cuota
- **WHEN** se pagan 60.00 de la primera cuota semanal de 120.00
- **THEN** se aplican 20.00 a interés y 40.00 a capital, y la cuota queda PARCIAL con saldo 60.00

#### Scenario: Adelanto de cuotas
- **WHEN** con ninguna cuota pagada se pagan 300.00
- **THEN** las cuotas 1 y 2 quedan PAGADAS y la cuota 3 queda PARCIAL con 20.00 de interés y 40.00 de capital pagados

#### Scenario: Pago mayor que la deuda
- **WHEN** quedan 240.00 pendientes y se intenta pagar 250.00
- **THEN** el sistema rechaza el pago con PAGO_EXCEDE_DEUDA indicando lo pendiente

#### Scenario: Último pago
- **WHEN** se paga el saldo de la última cuota
- **THEN** el préstamo queda CANCELADO

### Requirement: Origen del dinero de pagos y cobros
Un pago o cobro SHALL tener origen CAJA, FONDO, CUENTA o EXTERNO (medio y referencia opcional). Sus partes se registran por separado: en un préstamo RECIBIDO, interés y cargos como GASTO_FINANCIERO y capital como FINANCIAMIENTO; en uno OTORGADO, interés como INGRESO_FINANCIERO y capital como FINANCIAMIENTO. Los orígenes CAJA y FONDO requieren el módulo CAJA.

#### Scenario: Cuota del banco desde la cuenta
- **WHEN** se paga desde "BCP Tienda" la primera cuota de 945.60 de un préstamo CUOTA_FIJA
- **THEN** la cuenta registra un egreso de 200.00 como GASTO_FINANCIERO y otro de 745.60 como FINANCIAMIENTO, ambos con la referencia al pago

#### Scenario: Cobro de un préstamo otorgado
- **WHEN** se cobran en la caja 250.00 de un préstamo OTORGADO, 50.00 de interés y 200.00 de capital
- **THEN** la sesión registra un ingreso "Interés cobrado" de 50.00 como INGRESO_FINANCIERO y un ingreso "Cobro de préstamo" de 200.00 como FINANCIAMIENTO, y ninguno es venta

#### Scenario: Pago por fuera
- **WHEN** se paga la cuota con origen EXTERNO, medio "Transferencia del dueño" y referencia "OP-55123"
- **THEN** la cuota queda pagada sin movimientos en la caja, el fondo ni las cuentas

### Requirement: Anulación de pagos de préstamos
Un usuario con FINANZAS:GESTIONAR SHALL anular un pago o cobro con motivo. La anulación MUST devolver los saldos de las cuotas o períodos a los que se aplicó, registrar la reversión del dinero en su origen y devolver a VIGENTE un préstamo CANCELADO. Un pago anulado MUST NOT anularse otra vez.

#### Scenario: Pago registrado por error
- **WHEN** se anula el pago de 300.00 que cubrió las cuotas 1 y 2 y parte de la 3, pagado desde la caja
- **THEN** las tres cuotas vuelven a su saldo anterior y la sesión registra los ingresos de reversión

#### Scenario: Anular dos veces
- **WHEN** se intenta anular un pago ya anulado
- **THEN** el sistema rechaza la anulación con un conflicto

### Requirement: Reprogramación y cambio del interés pactado
Un usuario con FINANZAS:GESTIONAR SHALL reemplazar las cuotas sin pagos de un préstamo con cuotas por un cronograma nuevo cuyo capital sume el capital de las cuotas reemplazadas. En INTERES_MENSUAL SHALL cambiar el monto o porcentaje de interés desde el período siguiente. Las cuotas reemplazadas y el interés anterior MUST quedar en el historial.

#### Scenario: El banco reprograma
- **WHEN** a un préstamo con la cuota 1 pagada y las cuotas 2 y 3 sin pagos (capital 2020.00) se le carga un cronograma nuevo de 4 cuotas con capital total 2020.00
- **THEN** el préstamo queda con la cuota 1 pagada y las 4 cuotas nuevas, y el historial guarda las cuotas reemplazadas

#### Scenario: Lucy baja el interés
- **WHEN** durante el período del 2027-01-01 al 2027-02-01 se cambia el interés de Lucy de 100.00 a 80.00
- **THEN** ese período mantiene 100.00 y desde el período que empieza el 2027-02-01 el interés es 80.00

### Requirement: Anulación de préstamos
Un usuario con FINANZAS:GESTIONAR SHALL anular un préstamo sin pagos ni cobros vigentes, con motivo. La anulación MUST revertir el desembolso en su destino y dejar el préstamo ANULADO. Un préstamo con pagos vigentes MUST rechazarse con PRESTAMO_CON_PAGOS.

#### Scenario: Préstamo registrado dos veces
- **WHEN** se anula un préstamo recibido sin pagos cuyo desembolso entró a la caja
- **THEN** el préstamo queda ANULADO y la sesión registra el egreso de reversión del desembolso

#### Scenario: Préstamo con pagos
- **WHEN** se intenta anular un préstamo con una cuota pagada
- **THEN** el sistema rechaza la anulación con PRESTAMO_CON_PAGOS

### Requirement: Uso del préstamo en compras
Un usuario con FINANZAS:GESTIONAR SHALL vincular un préstamo RECIBIDO a las compras que financió, con un monto por compra. La suma vinculada MUST NOT superar el capital (ASIGNACION_EXCEDE_CAPITAL). El préstamo muestra sus compras y lo que falta asignar, y la compra muestra el préstamo. Si la compra se anula, el vínculo deja de contar.

#### Scenario: Préstamo para mercadería
- **WHEN** el préstamo de Lucy de 5000.00 se vincula a una compra con 1840.00 y a otra con 2500.00
- **THEN** el préstamo muestra las dos compras y 660.00 sin asignar, y cada compra muestra el préstamo PR-0001

#### Scenario: Más que el capital
- **WHEN** se intenta vincular otra compra con 700.00 a ese préstamo
- **THEN** el sistema rechaza el vínculo con ASIGNACION_EXCEDE_CAPITAL indicando 660.00 disponibles

### Requirement: Consulta de préstamos
Un usuario con FINANZAS:VER SHALL consultar los préstamos por dirección, estado y contraparte, y el detalle de cada uno: cuotas o períodos con su estado, pagos con su origen, condonaciones, capital pendiente, interés pendiente, total pendiente y próximo vencimiento. SHALL consultar además las cuotas y períodos por vencer en los próximos días y los vencidos.

#### Scenario: Préstamos vigentes recibidos
- **WHEN** se consultan los préstamos RECIBIDOS VIGENTES
- **THEN** la consulta lista cada préstamo con su contraparte, capital pendiente, interés pendiente y próximo vencimiento, y el total adeudado

#### Scenario: Por vencer esta semana
- **WHEN** se consultan los vencimientos de los próximos 7 días
- **THEN** la consulta lista las cuotas y períodos con saldo que vencen en ese rango, ordenados por fecha, con su préstamo y contraparte

### Requirement: Resumen de intereses
Un usuario con FINANZAS:VER SHALL consultar por rango de fechas el interés y los cargos pagados en préstamos recibidos y el interés cobrado en préstamos otorgados, por préstamo y en total, según la fecha de cada pago vigente.

#### Scenario: Intereses de diciembre
- **WHEN** en diciembre se pagaron 100.00 de interés a Lucy y 200.00 de interés al banco, y se cobraron 50.00 de interés de un préstamo otorgado
- **THEN** el resumen muestra 300.00 de interés pagado, 50.00 de interés cobrado y el detalle por préstamo

### Requirement: Tasa máxima de un préstamo
La tasa de un préstamo CUOTA_FIJA, sea TEA o TEM, SHALL estar entre 0 y 1000 por ciento. Una tasa mayor MUST rechazarse con 400 `VALIDACION` en el campo `tasa`, tanto al registrar como al simular.

#### Scenario: Tasa fuera de rango
- **WHEN** un usuario simula un préstamo CUOTA_FIJA con una TEA de 2000
- **THEN** el sistema responde 400 `VALIDACION` en el campo `tasa`

#### Scenario: Tasa alta aceptada
- **WHEN** un usuario simula un préstamo CUOTA_FIJA con una TEM de 1000
- **THEN** el sistema muestra el cronograma

### Requirement: Préstamos solo de las sedes del usuario
Un usuario sin acceso a todas las sedes SHALL ver, pagar y cambiar solo los préstamos de sus sedes, y la lista, los vencimientos y el resumen de intereses SHALL contar solo esos. Leer uno de otra sede MUST responder 404; pagarlo, anularlo, condonarlo, reprogramarlo, cambiar su interés o sus compras MUST responder 403 `SEDE_NO_PERMITIDA` sin guardar nada. Un desembolso, pago o cobro MUST NOT usar la cuenta de dinero de una sede sin acceso para el usuario. Repetir una `Idempotency-Key` usada en otra sede MUST NOT mostrar ese préstamo o pago.

#### Scenario: Totales de la lista
- **WHEN** CENTRO debe 1000.00 y NORTE 200.00, y un usuario de NORTE lista los préstamos
- **THEN** ve solo el de NORTE, con un total pendiente de 200.00

#### Scenario: Pago de un préstamo de otra sede
- **WHEN** un usuario de NORTE paga una cuota de un préstamo de CENTRO
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y la cuota y el dinero no cambian

#### Scenario: Compra de otra sede vinculada
- **WHEN** un préstamo de NORTE financia una compra de CENTRO y lo consulta un usuario de NORTE
- **THEN** ve el monto asignado, sin la fecha, el total ni el proveedor de la compra

### Requirement: Operaciones simultáneas sobre un préstamo
La anulación de un pago MUST aplicarse una sola vez, aunque dos personas la pidan a la vez: la segunda petición SHALL responder 409 sin cambiar la deuda ni devolver el dinero otra vez. Un préstamo consultado mientras se paga SHALL mostrarse con ese pago ya aplicado si la consulta tuvo que esperarlo.

#### Scenario: Dos anulaciones del mismo pago
- **WHEN** dos personas anulan a la vez un pago de 2000.00 de capital de un préstamo de 5000.00, hecho desde una cuenta
- **THEN** se deben 5000.00, la cuenta recupera 2000.00 una sola vez y la segunda petición responde 409

#### Scenario: Consulta durante un pago
- **WHEN** se consulta un préstamo de interés mensual de 5000.00 mientras se registra un pago de 2000.00 de capital
- **THEN** la consulta espera al pago y muestra 3000.00 pendientes
