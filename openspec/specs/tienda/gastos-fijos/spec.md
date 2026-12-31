# tienda/gastos-fijos Specification

## Purpose

Programa los gastos que la tienda paga cada cierto tiempo (luz, agua, internet, teléfono, alquiler, vigilancia) con su monto fijo o por recibo, para saber qué vence, qué se pagó y desde dónde, y cuánto se gastó frente a lo estimado.

## Requirements

### Requirement: Registro de gastos fijos
Un usuario con FINANZAS:GESTIONAR SHALL registrar un gasto fijo con:
- nombre;
- una categoría activa de egreso de caja que no sea de sistema;
- frecuencia MENSUAL, BIMESTRAL, TRIMESTRAL, SEMESTRAL o ANUAL;
- día de vencimiento de 1 a 31;
- mes de inicio y mes de fin opcional;
- sede, proveedor y número de suministro opcionales.

La forma de monto MUST ser FIJO, con monto mayor que cero, o RECIBO, con monto estimado opcional.

#### Scenario: Luz con recibo
- **WHEN** se registra "Luz del local" con la categoría "Servicios básicos", frecuencia MENSUAL, día 15, inicio 2027-01, forma RECIBO, estimado 180.00 y suministro "1234567"
- **THEN** el gasto queda activo con forma RECIBO y estimado 180.00

#### Scenario: Vigilancia fija
- **WHEN** se registra "Vigilancia" con forma FIJO de 50.00 mensuales el día 5
- **THEN** el gasto queda activo con forma FIJO y monto 50.00

#### Scenario: Fijo sin monto
- **WHEN** se intenta registrar un gasto con forma FIJO sin monto
- **THEN** el sistema rechaza el gasto con un error de validación

#### Scenario: Categoría de sistema
- **WHEN** se intenta registrar un gasto con la categoría de sistema "Comisión de tarjeta"
- **THEN** el sistema rechaza el gasto con un error de validación

### Requirement: Obligaciones por período
El sistema SHALL generar una obligación por cada período del gasto activo desde su inicio hasta el primer vencimiento posterior a la fecha actual, sin pasar del mes de fin. Cada obligación:
- vence el día del gasto en el último mes de su período, o el último día de ese mes si es más corto;
- toma el monto FIJO o, en RECIBO, el estimado hasta que llegue el recibo;
- queda PENDIENTE, PARCIAL, PAGADA, VENCIDA u OMITIDA.

#### Scenario: Meses de la luz
- **WHEN** el 2027-02-20 se consulta "Luz del local", mensual desde 2027-01 con vencimiento el día 15
- **THEN** hay obligaciones de enero (vence 2027-01-15), febrero (vence 2027-02-15) y marzo (vence 2027-03-15)

#### Scenario: Día 31 en febrero
- **WHEN** un gasto mensual vence el día 31
- **THEN** su obligación de febrero de 2027 vence el 2027-02-28

#### Scenario: Gasto bimestral
- **WHEN** un gasto BIMESTRAL empieza en 2027-01 con vencimiento el día 10
- **THEN** su primera obligación cubre enero y febrero y vence el 2027-02-10

### Requirement: Cambios y desactivación del gasto
Un usuario con FINANZAS:GESTIONAR SHALL editar un gasto fijo. Los cambios de monto, estimado, día o categoría MUST aplicarse solo a las obligaciones sin pagos ni recibo. Al desactivar un gasto, el sistema deja de generar obligaciones y conserva las ya generadas.

#### Scenario: Aumento de la vigilancia
- **WHEN** la vigilancia sube de 50.00 a 60.00 y la obligación de enero ya está pagada
- **THEN** enero queda en 50.00 y las obligaciones sin pagos pasan a 60.00

#### Scenario: Internet dado de baja
- **WHEN** se desactiva "Internet" el 2027-03-02
- **THEN** no se generan obligaciones nuevas y las existentes se conservan con su estado

### Requirement: Recibo del período
Un usuario con FINANZAS:OPERAR SHALL registrar el recibo de una obligación con monto real, número, fecha de emisión y vencimiento opcional. El recibo reemplaza el monto y, si lo indica, el vencimiento. Se corrige solo mientras la obligación no tenga pagos. Una obligación RECIBO MUST NOT pagarse sin recibo (RECIBO_PENDIENTE). En una FIJO el recibo es opcional y no cambia el monto.

#### Scenario: Recibo de la luz de enero
- **WHEN** se registra el recibo de enero de "Luz del local" por 196.40, número "S001-88412", con vencimiento 2027-01-18
- **THEN** la obligación de enero queda en 196.40 con vencimiento 2027-01-18

#### Scenario: Pago sin recibo
- **WHEN** se intenta pagar la obligación de febrero de la luz sin haber registrado su recibo
- **THEN** el sistema rechaza el pago con RECIBO_PENDIENTE

#### Scenario: Recibo con pagos
- **WHEN** se intenta corregir el recibo de una obligación que ya tiene un pago
- **THEN** el sistema rechaza la corrección con un conflicto

### Requirement: Pago de obligaciones
Un usuario con FINANZAS:OPERAR SHALL pagar una obligación en una o varias partes, con fecha no futura, origen CAJA, FONDO, CUENTA o EXTERNO, y referencia opcional. Cada pago:
- sale del origen como egreso con la categoría del gasto, su naturaleza, el proveedor y la referencia al pago;
- MUST NOT superar lo pendiente (PAGO_EXCEDE_DEUDA);
- MUST aceptar una clave de idempotencia.

CAJA y FONDO requieren el módulo CAJA.

#### Scenario: Luz pagada desde el banco
- **WHEN** se pagan los 196.40 de la luz de enero desde la cuenta "BCP Tienda" con la referencia "OP-77120"
- **THEN** la obligación queda PAGADA y "BCP Tienda" registra un egreso GASTO de 196.40 con la referencia al pago

#### Scenario: Agua en dos partes
- **WHEN** el recibo de agua es de 88.00 y se pagan 50.00 desde la caja
- **THEN** la obligación queda PARCIAL con 38.00 pendientes y la sesión registra un egreso "Servicios básicos" de 50.00

#### Scenario: Pago mayor que lo pendiente
- **WHEN** se intentan pagar 40.00 de una obligación con 38.00 pendientes
- **THEN** el sistema rechaza el pago con PAGO_EXCEDE_DEUDA indicando lo pendiente

#### Scenario: Reintento del pago
- **WHEN** se reenvía un pago con la misma clave de idempotencia
- **THEN** el sistema devuelve el pago ya registrado sin mover dinero otra vez

### Requirement: Anulación de pagos de gastos
Un usuario con FINANZAS:GESTIONAR SHALL anular un pago de gasto fijo con motivo. La anulación MUST devolver lo pendiente de la obligación y registrar la reversión del dinero en su origen. Un pago anulado MUST NOT anularse otra vez.

#### Scenario: Pago duplicado de internet
- **WHEN** se anula un pago de internet de 99.00 hecho desde la cuenta "BCP Tienda"
- **THEN** la obligación vuelve a tener 99.00 pendientes y la cuenta registra un ingreso de reversión de 99.00

#### Scenario: Anular dos veces
- **WHEN** se intenta anular un pago de gasto ya anulado
- **THEN** el sistema rechaza la anulación con un conflicto

### Requirement: Omisión de un período
Un usuario con FINANZAS:GESTIONAR SHALL omitir con motivo una obligación sin pagos, por ejemplo un mes sin consumo o un gasto que ese mes pagó otra persona. Una obligación OMITIDA no vence ni suma a lo pendiente, y se puede reabrir.

#### Scenario: Local cerrado en febrero
- **WHEN** se omite la obligación de febrero del agua con el motivo "Local cerrado por inventario"
- **THEN** la obligación queda OMITIDA y no aparece en los vencimientos

#### Scenario: Omitir con pagos
- **WHEN** se intenta omitir una obligación PARCIAL
- **THEN** el sistema rechaza la omisión con un conflicto

### Requirement: Vencimientos de gastos fijos
Un usuario con FINANZAS:VER SHALL consultar las obligaciones con saldo que vencen en los próximos días indicados y las vencidas, ordenadas por vencimiento. Cada una muestra:
- el gasto, la sede y el período;
- el monto, lo pendiente y si espera su recibo.

#### Scenario: Lo que vence esta semana
- **WHEN** el 2027-02-10 se consultan los vencimientos de los próximos 7 días con la vigilancia vencida el 2027-02-05 sin pagar y el internet por vencer el 2027-02-12
- **THEN** la consulta lista primero la vigilancia como vencida y después el internet

### Requirement: Resumen de gastos fijos
Un usuario con FINANZAS:VER SHALL consultar por rango de meses los gastos fijos por categoría y por gasto, con:
- el estimado, el monto real, lo pagado y lo pendiente;
- las obligaciones omitidas.

Lo estimado de una obligación es el monto FIJO o el estimado vigente al generarla.

#### Scenario: Luz de enero contra lo estimado
- **WHEN** se consulta enero de 2027 con la luz estimada en 180.00 y su recibo de 196.40 pagado
- **THEN** el resumen muestra para la luz 180.00 estimado, 196.40 real, 196.40 pagado y una diferencia de 16.40

### Requirement: Gastos fijos solo de las sedes del usuario
Un usuario sin acceso a todas las sedes SHALL ver y operar solo los gastos de sus sedes y los que no tienen sede. Leer uno de otra sede MUST responder 404; editarlo, activarlo, registrar su recibo, omitir o reabrir un período, pagarlo o anular su pago MUST responder 403 `SEDE_NO_PERMITIDA` sin guardar nada. Un pago MUST NOT salir de la cuenta de dinero de una sede sin acceso para el usuario. Repetir una `Idempotency-Key` usada en otra sede MUST NOT mostrar ese pago. Crear, editar, activar o desactivar un gasto sin sede, y quitarle o ponerle la sede a un gasto, MUST exigir acceso a todas las sedes.

#### Scenario: Pago del gasto de otra sede
- **WHEN** un usuario de NORTE paga con la caja de NORTE la luz de CENTRO
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y no sale dinero de la caja

#### Scenario: Pago de un gasto de toda la empresa
- **WHEN** un usuario de NORTE paga con la caja de NORTE el internet, que no tiene sede
- **THEN** el sistema registra el pago

#### Scenario: Editar un gasto de toda la empresa
- **WHEN** un usuario de NORTE cambia el monto de un gasto sin sede
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y el gasto no cambia

### Requirement: Operaciones simultáneas sobre gastos fijos
Un pago, recibo u omisión de una obligación MUST conservarse aunque a la vez se edite, consulte o desactive su gasto. La operación que llega segunda SHALL esperar a la primera y partir de lo que dejó.

#### Scenario: Editar el gasto mientras se paga
- **WHEN** se paga una obligación de 100.00 y a la vez otra persona cambia el monto del gasto a 120.00
- **THEN** la obligación pagada sigue con 100.00 pagados y no vuelve a aparecer pendiente

#### Scenario: Corregir un recibo mientras se cobra su reparto
- **WHEN** se corrige de 100.00 a 200.00 un recibo que un inquilino paga al 50 % y a la vez se cobra la cuota de ese inquilino
- **THEN** el cargo queda en 100.00 y el cobro se aplica sobre ese monto
