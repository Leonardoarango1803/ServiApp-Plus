# Spec Delta

## ADDED Requirements

### Requirement: Depósitos a una cuenta de dinero
Con el módulo FINANZAS activo, una salida del fondo de la categoría "Depósito en banco" SHALL indicar una cuenta BANCO, BILLETERA u OTRA activa, además del número de operación. El banco del depósito se toma de la entidad de la cuenta, y la cuenta sube en el monto depositado con la referencia a la salida. Sin el módulo, el depósito se registra como antes, con el banco escrito.

#### Scenario: Depósito de lo guardado
- **WHEN** Melany deposita 2000.00 del saldo general a "BCP Tienda" con su número de operación
- **THEN** el fondo registra la salida TRASLADO de 2000.00 con el banco BCP y "BCP Tienda" sube en 2000.00

#### Scenario: Depósito a la cuenta del POS
- **WHEN** se intenta depositar a la cuenta TARJETA "POS Niubiz"
- **THEN** el sistema rechaza la salida con un error de validación de la cuenta

### Requirement: Movimientos de préstamos en el fondo
Los desembolsos, pagos y cobros de préstamos con origen o destino FONDO SHALL registrarse en el saldo general o en el apartado indicado: lo que entra (préstamo recibido, cobro e interés cobrado) como entrada y lo que sale (préstamo otorgado, pago e interés pagado) como salida, con la referencia al préstamo y su naturaleza. Las salidas siguen el control de saldo (SALDO_INSUFICIENTE) y las anulaciones registran su reversión.

#### Scenario: Préstamo guardado en el fondo
- **WHEN** se registra un préstamo recibido de 3000.00 con destino el apartado "Mercadería"
- **THEN** el apartado recibe una entrada FINANCIAMIENTO de 3000.00 con la referencia al préstamo

#### Scenario: Interés pagado desde un apartado
- **WHEN** se pagan 100.00 de interés del préstamo de Lucy desde el apartado "Mercadería"
- **THEN** el apartado registra una salida GASTO_FINANCIERO de 100.00 con la referencia al pago y el resumen por naturaleza la cuenta como GASTO_FINANCIERO

#### Scenario: Fondo sin saldo para la cuota
- **WHEN** se intenta pagar una cuota de 945.60 desde un saldo general de 700.00
- **THEN** el sistema rechaza el pago con la regla SALDO_INSUFICIENTE
