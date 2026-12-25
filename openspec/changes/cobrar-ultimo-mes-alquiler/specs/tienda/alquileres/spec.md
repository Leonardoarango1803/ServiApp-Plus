## ADDED Requirements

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

## MODIFIED Requirements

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
