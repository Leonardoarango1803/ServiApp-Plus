# Spec Delta

## MODIFIED Requirements

### Requirement: Categorías de movimientos con naturaleza
Los movimientos manuales SHALL clasificarse con categorías configurables por la empresa en las listas de egresos e ingresos de caja, cada una con naturaleza fija. Para egresos: GASTO, GASTO_FINANCIERO, PAGO_PERSONAL, ADELANTO_PERSONAL, COMPRA_MERCADERIA, FINANCIAMIENTO, TRASLADO o RETIRO_DUENO; para ingresos: FINANCIAMIENTO, TRASLADO o INGRESO_FINANCIERO. Una categoría con movimientos MUST NOT cambiar de naturaleza.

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

## ADDED Requirements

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
