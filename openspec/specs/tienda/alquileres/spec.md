# tienda/alquileres Specification

## Purpose

Lleva los contratos de alquiler que la tienda cobra (incluido el subarriendo de parte de su local) y los que paga por su local, con su renta mensual, garantía, servicios repartidos, mora y ajustes. Así se sabe cuánto debe cada inquilino, cuánto se debe al arrendador y cuánto cuesta en neto el local.

## Requirements

### Requirement: Registro de contratos de alquiler
Un usuario con FINANZAS:GESTIONAR SHALL registrar un contrato COBRADO (la tienda alquila un espacio a un inquilino) o PAGADO (la tienda alquila un local) con:
- contraparte (nombre, documento y teléfono opcionales);
- descripción del espacio, sede opcional, fecha de inicio y fin opcional;
- renta mensual mayor que cero y día de pago de 1 a 31.

Recibe un número por empresa (AL-0001) y queda VIGENTE. Un COBRADO MAY indicar el contrato PAGADO vigente del local que subarrienda.

#### Scenario: Stand subarrendado
- **WHEN** se registra un contrato COBRADO con "Rosa Huamán" por el "Stand 2 de la entrada", desde 2027-01-01, renta 600.00 y día de pago 5, dentro del contrato PAGADO del local
- **THEN** el contrato queda VIGENTE como AL-0002 vinculado al contrato del local

#### Scenario: Contrato del local
- **WHEN** se registra un contrato PAGADO con el arrendador "Inmobiliaria Sol" por el local de la avenida, renta 2500.00 y día de pago 1
- **THEN** el contrato queda VIGENTE como PAGADO

#### Scenario: Renta cero
- **WHEN** se intenta registrar un contrato con renta 0.00
- **THEN** el sistema rechaza el contrato con un error de validación

#### Scenario: Subarriendo de un contrato cobrado
- **WHEN** se intenta vincular un contrato COBRADO a otro contrato COBRADO
- **THEN** el sistema rechaza el contrato con un error de validación

### Requirement: Cuotas mensuales del contrato
El sistema SHALL generar una cuota por cada mes del contrato vigente desde su inicio hasta el primer vencimiento posterior a la fecha actual, sin pasar de su fin. Cada cuota:
- vence el día de pago de su mes, o el último día si el mes es más corto;
- en el primer mes, vence en la fecha de inicio si el día de pago es anterior;
- lleva la renta vigente en su mes, más cargos y mora;
- queda PENDIENTE, PARCIAL, PAGADA o VENCIDA.

#### Scenario: Primeros meses del stand
- **WHEN** el 2027-02-20 se consulta el contrato del stand, desde 2027-01-01 con día de pago 5
- **THEN** tiene cuotas de 600.00 que vencen el 2027-01-05, el 2027-02-05 y el 2027-03-05

#### Scenario: Inicio después del día de pago
- **WHEN** un contrato empieza el 2027-01-10 con día de pago 5
- **THEN** la cuota de enero vence el 2027-01-10 y la de febrero el 2027-02-05

### Requirement: Garantía del contrato
Un contrato SHALL poder indicar una garantía mayor que cero. Un usuario con FINANZAS:OPERAR registra su movimiento con fecha y origen CAJA, FONDO, CUENTA o EXTERNO:
- en un COBRADO, la garantía recibida entra como FINANCIAMIENTO;
- en un PAGADO, la garantía entregada sale como FINANCIAMIENTO.

Ninguno de los dos es venta ni gasto. La garantía queda PENDIENTE, RECIBIDA o ENTREGADA, y al final LIQUIDADA.

#### Scenario: Garantía del stand
- **WHEN** Rosa entrega 1200.00 de garantía en la caja
- **THEN** la sesión registra un ingreso "Garantía recibida" de 1200.00 como FINANCIAMIENTO y la garantía queda RECIBIDA

#### Scenario: Garantía entregada al arrendador
- **WHEN** se entregan 5000.00 de garantía a "Inmobiliaria Sol" desde "BCP Tienda"
- **THEN** la cuenta registra un egreso de 5000.00 como FINANCIAMIENTO y la garantía queda ENTREGADA

### Requirement: Servicios repartidos al inquilino
Un contrato COBRADO SHALL poder repartir uno o más gastos fijos del local. Cada uno indica un monto fijo por período o un porcentaje del monto real. Cuando la obligación del gasto tiene su monto real, la cuota del contrato del mes de su vencimiento recibe un cargo de servicios. El cargo se recalcula si el recibo se corrige y el cargo aún no tiene pagos aplicados.

#### Scenario: Parte de la luz del stand
- **WHEN** el stand paga el 30 % de "Luz del local" y se registra el recibo de enero por 196.40 con vencimiento 2027-01-18
- **THEN** la cuota de enero del stand recibe un cargo de servicios de 58.92

#### Scenario: Agua con monto fijo
- **WHEN** el stand paga 15.00 fijos del agua y se registra el recibo de febrero
- **THEN** la cuota de febrero del stand recibe un cargo de servicios de 15.00

### Requirement: Cargos adicionales de la cuota
Un usuario con FINANZAS:OPERAR SHALL agregar a una cuota un cargo con concepto y monto mayor que cero, como los servicios que el arrendador cobra en un contrato PAGADO o una reparación. Un cargo se quita solo si no tiene pagos aplicados.

#### Scenario: Arbitrios cobrados por el arrendador
- **WHEN** se agrega a la cuota de febrero del local un cargo "Arbitrios" de 120.00
- **THEN** la cuota de febrero del local pasa de 2500.00 a 2620.00

### Requirement: Mora por atraso
Un contrato SHALL poder pactar mora FIJA (un monto por cuota atrasada) o POR_DIA (un monto por cada día de atraso), con días de gracia. La mora:
- se genera cuando una cuota sigue con saldo después de su vencimiento más los días de gracia;
- POR_DIA se cuenta hasta la fecha del pago que salda la cuota o hasta la fecha actual;
- se condona total o parcialmente con FINANZAS:GESTIONAR y una nota.

#### Scenario: Stand con mora diaria
- **WHEN** la cuota de enero del stand (vence 2027-01-05) tiene mora de 5.00 por día con 3 días de gracia y se paga completa el 2027-01-12
- **THEN** la cuota lleva 20.00 de mora, por los días 9, 10, 11 y 12

#### Scenario: Pago dentro de la gracia
- **WHEN** la cuota se paga completa el 2027-01-08
- **THEN** la cuota no lleva mora

#### Scenario: Mora perdonada
- **WHEN** se condonan los 20.00 de mora de enero con la nota "Primer atraso"
- **THEN** la cuota queda sin mora pendiente y el historial muestra la condonación

### Requirement: Ajuste de renta
Un usuario con FINANZAS:GESTIONAR SHALL cambiar la renta de un contrato desde un mes, con nota, siempre que las cuotas de ese mes en adelante no tengan pagos. La renta anterior y la fecha del cambio MUST quedar en el historial.

#### Scenario: Renovación con aumento
- **WHEN** desde 2027-07 la renta del stand sube de 600.00 a 650.00
- **THEN** las cuotas hasta junio quedan en 600.00, desde julio en 650.00 y el historial guarda el cambio

#### Scenario: Ajuste sobre un mes pagado
- **WHEN** se intenta cambiar la renta desde un mes cuya cuota ya tiene un pago
- **THEN** el sistema rechaza el ajuste con un conflicto

### Requirement: Cobros y pagos de cuotas
Un usuario con FINANZAS:OPERAR SHALL registrar un cobro (COBRADO) o pago (PAGADO) con monto, fecha no futura y origen CAJA, FONDO, CUENTA o EXTERNO. Se aplica a la cuota más antigua con saldo: mora, después cargos y al final renta; lo que sobra pasa a las siguientes. MUST NOT superar el total pendiente (PAGO_EXCEDE_DEUDA) y MUST aceptar una clave de idempotencia.

#### Scenario: Rosa paga enero y parte de febrero
- **WHEN** las cuotas de enero (600.00 más 58.92 de servicios) y febrero (600.00) están pendientes y Rosa paga 900.00
- **THEN** enero queda PAGADA y febrero PARCIAL con 241.08 de renta pagada

#### Scenario: Cobro mayor que la deuda
- **WHEN** Rosa debe 358.92 y se intenta cobrar 400.00
- **THEN** el sistema rechaza el cobro con PAGO_EXCEDE_DEUDA indicando lo pendiente

### Requirement: Dinero de los cobros y pagos de alquiler
Cada parte de un cobro o pago SHALL registrarse en su origen con su categoría y la referencia al cobro o pago:
- en un COBRADO, entran la renta ("Alquiler cobrado"), los cargos ("Reembolso de servicios") y la mora ("Mora cobrada"), todos como OTRO_INGRESO, que no es venta;
- en un PAGADO, la renta y la mora salen como "Alquiler" (GASTO) y cada cargo con su categoría de egreso, por defecto "Servicios básicos".

#### Scenario: Cobro del stand en la cuenta
- **WHEN** Rosa paga por Yape a "BCP Tienda" los 658.92 de enero
- **THEN** la cuenta registra un ingreso "Alquiler cobrado" de 600.00 y otro "Reembolso de servicios" de 58.92, ambos OTRO_INGRESO con la referencia al cobro

#### Scenario: Alquiler del local desde el fondo
- **WHEN** se pagan los 2620.00 de febrero del local desde el apartado "Alquiler"
- **THEN** el apartado registra salidas GASTO de 2500.00 y 120.00 con la referencia al pago

### Requirement: Anulación de cobros y pagos de alquiler
Un usuario con FINANZAS:GESTIONAR SHALL anular un cobro o pago de alquiler con motivo. La anulación MUST devolver los saldos de las cuotas a las que se aplicó, recalcular la mora y registrar la reversión del dinero en su origen. Un cobro anulado, o aplicado a la renta de un mes con renta pagada de más, MUST NOT anularse.

#### Scenario: Yape que no llegó
- **WHEN** se anula el cobro de 658.92 de Rosa registrado en "BCP Tienda"
- **THEN** la cuota de enero vuelve a tener 658.92 pendientes y la cuenta registra los egresos de reversión

#### Scenario: Anular dos veces
- **WHEN** se intenta anular un cobro ya anulado
- **THEN** el sistema rechaza la anulación con un conflicto

#### Scenario: Cobro de un mes con renta devuelta
- **WHEN** Rosa pagó los 600.00 de febrero, el contrato terminó por días devolviéndole 300.00, y se intenta anular ese cobro
- **THEN** el sistema rechaza la anulación con un conflicto y no mueve dinero

#### Scenario: Yape del último mes que no llegó
- **WHEN** Rosa pagó 200.00 de febrero, el contrato terminó por días con 300.00 de renta, y se anula ese cobro
- **THEN** la cuota de febrero vuelve a tener 300.00 de renta pendiente

### Requirement: Finalización y liquidación de la garantía
Un usuario con FINANZAS:GESTIONAR SHALL finalizar un contrato con fecha de fin, origen y cobro del último mes. Se quitan las cuotas posteriores sin pagos y la garantía se liquida así:
1. Cubre la deuda como un cobro o pago compensado, sin cambiar el saldo del origen.
2. Descuenta daños (COBRADO: OTRO_INGRESO; PAGADO: GASTO), también compensados.
3. El resto se devuelve o se recupera como FINANCIAMIENTO.

La deuda no cubierta sigue pendiente. El contrato queda FINALIZADO.

#### Scenario: Rosa deja el stand
- **WHEN** se finaliza el contrato del stand con 358.92 de deuda, 1200.00 de garantía y 100.00 de daños, devolviendo el resto desde la caja
- **THEN** la deuda queda cubierta como cobro, los 100.00 de daños se reportan como OTRO_INGRESO, el efectivo esperado de la sesión baja en 741.08 y la garantía queda LIQUIDADA

#### Scenario: Deuda mayor que la garantía
- **WHEN** se finaliza un contrato con 1500.00 de deuda y 1200.00 de garantía
- **THEN** la garantía cubre 1200.00, no se devuelve nada y quedan 300.00 pendientes en el contrato FINALIZADO

### Requirement: Anulación de contratos
Un usuario con FINANZAS:GESTIONAR SHALL anular con motivo un contrato registrado por error, solo si no tiene cobros, pagos ni movimientos de garantía vigentes (CONTRATO_CON_MOVIMIENTOS). El contrato queda ANULADO.

#### Scenario: Contrato con cobros
- **WHEN** se intenta anular el contrato del stand con un cobro vigente
- **THEN** el sistema rechaza la anulación con CONTRATO_CON_MOVIMIENTOS

### Requirement: Consulta de contratos y deuda
Un usuario con FINANZAS:VER SHALL consultar los contratos por dirección, estado y contraparte con su deuda y próximo vencimiento. El detalle muestra:
- las cuotas con renta, cargos, mora, pagado y saldo;
- los cobros o pagos con su origen;
- la garantía y su estado;
- los servicios repartidos y el historial.

#### Scenario: Inquilinos que deben
- **WHEN** se consultan los contratos COBRADOS VIGENTES
- **THEN** la consulta lista cada contrato con su inquilino, espacio, deuda y próximo vencimiento, y el total que deben

### Requirement: Vencimientos de alquileres
Un usuario con FINANZAS:VER SHALL consultar las cuotas con saldo que vencen en los próximos días indicados y las vencidas, de contratos COBRADOS y PAGADOS. Se ordenan por vencimiento, con su contrato, contraparte, dirección, saldo y mora a la fecha.

#### Scenario: Alquileres de la semana
- **WHEN** el 2027-02-03 se consultan los vencimientos de los próximos 7 días
- **THEN** la consulta lista la cuota del local que vence el 2027-02-01 como vencida y la del stand que vence el 2027-02-05

### Requirement: Neto del local subarrendado
Un usuario con FINANZAS:VER SHALL consultar, por contrato PAGADO y rango de meses, la renta y los cargos del local frente a la renta y los cargos de sus contratos COBRADOS vinculados, con el costo neto del local. Los montos son los de las cuotas de cada mes, pagadas o no.

#### Scenario: Costo neto del local
- **WHEN** en febrero el local cuesta 2500.00 y sus dos stands pagan 600.00 y 450.00 de renta
- **THEN** la consulta muestra 2500.00 del local, 1050.00 cobrados y un costo neto de 1450.00

### Requirement: Alquileres solo de las sedes del usuario
Un usuario sin acceso a todas las sedes SHALL ver y cambiar solo los contratos de sus sedes, con sus cuotas, cargos, garantía, cobros y pagos, y el neto de un local SHALL sumar solo los subarriendos de esas sedes. Leer uno de otra sede MUST responder 404; cambiarlo MUST responder 403 `SEDE_NO_PERMITIDA` sin guardar nada ni mover dinero. Un cobro, pago o garantía MUST NOT usar la cuenta de dinero de una sede sin acceso para el usuario. El contrato del local y los gastos que se reparten MUST ser visibles para el usuario; uno de otra sede MUST responder como inexistente, salvo el gasto que ya se repartía y se envía sin cambios, que MUST conservarse sin recalcular sus cargos. Repetir una `Idempotency-Key` usada en otra sede MUST NOT mostrar ese contrato o cobro.

#### Scenario: Cobro de un contrato de otra sede
- **WHEN** un usuario de NORTE cobra con la caja de NORTE un alquiler de CENTRO
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y la cuota sigue pendiente

#### Scenario: Cargo de un contrato de otra sede
- **WHEN** un usuario de NORTE quita un cargo de una cuota de CENTRO
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y el cargo se conserva

#### Scenario: Repartir el gasto de otra sede
- **WHEN** un usuario de NORTE reparte en su contrato un gasto fijo de CENTRO
- **THEN** el sistema responde 400 y no crea cargos

### Requirement: Operaciones simultáneas sobre alquileres
Lo cobrado o pagado de una cuota y de sus cargos MUST conservarse aunque a la vez otra operación cambie, consulte o repita un cobro del mismo contrato. La operación que llega segunda SHALL esperar a la primera y partir de lo que dejó.

#### Scenario: Agregar un cargo mientras se cobra
- **WHEN** se cobra completa una cuota con renta de 300.00 y a la vez otra persona le agrega un cargo de 20.00
- **THEN** la renta sigue pagada y solo quedan pendientes los 20.00 del cargo

#### Scenario: Quitar un cargo mientras se cobra
- **WHEN** se cobra una cuota con un cargo de 20.00 y a la vez otra persona quita ese cargo
- **THEN** quitar el cargo responde 409, porque ya tiene pagos aplicados

#### Scenario: Repetir un cobro mientras entra otro
- **WHEN** se repite un cobro con la misma Idempotency-Key mientras se registra otro del mismo contrato
- **THEN** el cobro repetido no se registra otra vez y el nuevo conserva lo que pagó

### Requirement: Cobro del último mes al finalizar
La finalización SHALL recibir cómo se cobra la renta del mes de fin: COMPLETO, que se usa si no se indica, o PROPORCIONAL. PROPORCIONAL cobra la renta del mes por los días usados sobre los días del mes, a dos decimales. Los días se cuentan desde el primero del mes, o desde el inicio del contrato si es posterior, hasta la fecha de fin incluida. El historial MUST guardar los días, la renta anterior y la nueva.

#### Scenario: Rosa se va a mitad de febrero
- **WHEN** se finaliza el stand, de 600.00 al mes, con fin 2027-02-14, último mes PROPORCIONAL y febrero sin pagar
- **THEN** la cuota de febrero queda en 300.00 y el historial muestra 14 de 28 días, de 600.00 a 300.00

#### Scenario: Sin indicar el último mes
- **WHEN** se finaliza el mismo contrato con fin 2027-02-14 sin indicar cómo se cobra el último mes
- **THEN** la cuota de febrero sigue en 600.00

#### Scenario: Empieza y termina el mismo mes
- **WHEN** un contrato de 600.00 empezó el 2027-04-11 y se finaliza el 2027-04-20 con último mes PROPORCIONAL
- **THEN** la cuota de abril queda en 200.00, por 10 de 30 días

#### Scenario: Valor no permitido
- **WHEN** se finaliza un contrato con último mes "QUINCENA"
- **THEN** el sistema responde un error de validación en `ultimoMes` y el contrato sigue VIGENTE

### Requirement: Cargos, mora y meses posteriores con cobro por días
Con último mes PROPORCIONAL, los cargos y la mora ya generada MUST seguir completos. Una cuota posterior al mes de fin que ya tiene pagos SHALL quedar con renta cero y conservar sus cargos.

#### Scenario: Luz completa
- **WHEN** febrero tiene 600.00 de renta y 58.92 de servicios sin pagar, y el contrato termina el 2027-02-14 con último mes PROPORCIONAL
- **THEN** la cuota de febrero queda con 358.92 pendientes

#### Scenario: Mora que ya corrió
- **WHEN** febrero tiene 300.00 pagados y 20.00 de mora, y al terminar por días su renta queda en 300.00
- **THEN** la cuota conserva los 20.00 de mora pendientes

#### Scenario: Marzo pagado por adelantado
- **WHEN** Rosa ya pagó febrero y marzo, de 600.00 cada uno, y el contrato termina el 2027-02-14 con último mes PROPORCIONAL
- **THEN** febrero queda en 300.00, marzo en 0.00 y la renta pagada de más es 900.00

### Requirement: Devolución de la renta pagada de más
La renta pagada por encima de la que queda al terminar SHALL cubrir la deuda y los daños que la garantía no alcance, y el resto se devuelve desde el origen indicado, aunque el contrato no tenga garantía. MUST registrarse aparte de la garantía:
- en un COBRADO sale como "Devolución de alquiler" (GASTO);
- en un PAGADO entra como "Alquiler devuelto" (OTRO_INGRESO).

#### Scenario: Garantía y renta devueltas
- **WHEN** Rosa pagó los 600.00 de febrero, no debe nada, dejó 1200.00 de garantía y el contrato termina el 2027-02-14 por días, con devolución desde la caja
- **THEN** la caja registra una "Devolución de garantía" de 1200.00 y una "Devolución de alquiler" de 300.00, y su efectivo esperado baja en 1500.00

#### Scenario: Contrato sin garantía
- **WHEN** el mismo contrato no tiene garantía
- **THEN** la caja registra solo la "Devolución de alquiler" de 300.00

#### Scenario: Renta de más que cubre un cargo
- **WHEN** el contrato no tiene garantía, hay 300.00 de renta pagada de más y 58.92 de servicios pendientes
- **THEN** los 58.92 quedan cubiertos como cobro y se devuelven 241.08

#### Scenario: El arrendador devuelve
- **WHEN** la tienda pagó los 2500.00 de febrero del local y su contrato PAGADO termina el 2027-02-14 por días, con devolución a "BCP Tienda"
- **THEN** la cuenta registra un ingreso "Alquiler devuelto" de 1250.00

#### Scenario: Efectivo insuficiente
- **WHEN** la caja no tiene efectivo para la devolución
- **THEN** el sistema rechaza la finalización, y el contrato, sus cuotas y su garantía no cambian
