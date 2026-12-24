# Spec Delta

## MODIFIED Requirements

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

## ADDED Requirements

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
