# tienda/fondo-guardado Specification

## Purpose

Lleva el dinero que la tienda separa de las ventas y guarda en el negocio hasta usarlo: su saldo, los apartados con metas de ahorro y cada salida (depósito, pago de mercadería, gasto o retiro del dueño), para saber siempre cuánto hay guardado y adónde fue.

## Requirements

### Requirement: Fondo de guardado por sede
Cada sede SHALL tener un fondo de guardado con saldo general y apartados. Su saldo MUST ser la suma de entradas menos salidas, y ni el saldo general ni el de un apartado MUST quedar negativos. Las entradas MUST provenir de separaciones y guardados de la caja o de ingresos manuales con categoría.

#### Scenario: Guardado de varios días
- **WHEN** los cierres del 30/08 y del 31/08 guardan 2050.00 y 650.00 sin apartado
- **THEN** el saldo general del fondo es 2700.00 con las dos entradas y su sesión de origen

#### Scenario: Salida mayor al saldo
- **WHEN** se intenta sacar 3000.00 de un fondo con saldo general de 2700.00
- **THEN** el sistema rechaza la salida indicando el saldo disponible

### Requirement: Salidas del fondo
Un usuario con CAJA:OPERAR SHALL registrar salidas del saldo general o de un apartado con categoría de egreso (y su naturaleza), monto, fecha, responsable y motivo. Con ese permiso solo se saca para gastos y mercadería (GASTO y COMPRA_MERCADERIA); una salida de otra naturaleza MUST exigir además CAJA:SUPERVISAR. Los depósitos MUST registrar además el banco y el número de operación, y los pagos de mercadería MAY registrar el proveedor.

#### Scenario: Depósitos por partes
- **WHEN** de un saldo de 2700.00 Melany, que tiene CAJA:SUPERVISAR, deposita 2000.00 con su número de operación y otra persona con ese permiso deposita 700.00
- **THEN** el fondo registra dos salidas TRASLADO con responsable, banco y número de operación, y su saldo queda en 0.00

#### Scenario: Pago de mercadería a crédito
- **WHEN** se pagan 800.00 del fondo a un proveedor por mercadería que se compró a cuenta
- **THEN** se registra una salida COMPRA_MERCADERIA con el nombre del proveedor y el saldo baja en 800.00

#### Scenario: Depósito sin número de operación
- **WHEN** se registra un depósito sin número de operación
- **THEN** el sistema rechaza la salida con un error de validación

#### Scenario: Cajero paga un gasto
- **WHEN** un cajero sin CAJA:SUPERVISAR saca 50.00 del fondo en la categoría "Gasto menor"
- **THEN** el fondo registra la salida GASTO de 50.00

#### Scenario: Retiro del dueño sin supervisar
- **WHEN** un cajero sin CAJA:SUPERVISAR intenta sacar 500.00 del fondo en la categoría "Retiro del dueño"
- **THEN** el sistema responde acceso denegado y el saldo no cambia

#### Scenario: Depósito sin supervisar
- **WHEN** un cajero sin CAJA:SUPERVISAR intenta registrar un depósito en banco desde el fondo, con todos sus datos
- **THEN** el sistema responde acceso denegado y ni el fondo ni la cuenta de destino cambian

### Requirement: Apartados con meta de ahorro
El sistema SHALL permitir crear apartados con nombre, monto meta opcional y fecha objetivo opcional. Para un apartado con meta y fecha, MUST informar lo acumulado, el avance y el aporte sugerido por día: lo que falta dividido entre los días que restan hasta la fecha objetivo, incluido el día de hoy.

#### Scenario: Aporte sugerido
- **WHEN** el lunes se crea el apartado "Casa semana 1" con meta 500.00 y fecha objetivo el viernes de esa semana
- **THEN** el apartado muestra acumulado 0.00, avance 0 % y aporte sugerido de 100.00 por día

#### Scenario: Meta cumplida
- **WHEN** el apartado "Casa semana 1" recibe 100.00 de lunes a viernes
- **THEN** el apartado muestra acumulado 500.00, avance 100 % y la meta como cumplida

#### Scenario: Retiro del dueño al cumplir la meta
- **WHEN** el dueño se lleva los 500.00 del apartado cumplido
- **THEN** se registra una salida RETIRO_DUENO del apartado, su saldo queda en 0.00 y el apartado se cierra

### Requirement: Traspaso entre apartados
Un usuario con CAJA:CONFIGURAR SHALL traspasar saldo entre el saldo general y un apartado, o entre apartados, sin que cambie el saldo total del fondo.

#### Scenario: Completar una meta con el saldo general
- **WHEN** el apartado "Casa semana 1" tiene 400.00 y se traspasan 100.00 desde el saldo general
- **THEN** el apartado queda con 500.00, el saldo general baja en 100.00 y el saldo total no cambia

#### Scenario: Traspaso sin permiso para configurar
- **WHEN** un cajero con CAJA:OPERAR y sin CAJA:CONFIGURAR intenta traspasar 100.00 a un apartado
- **THEN** el sistema responde acceso denegado y los saldos no cambian

### Requirement: Consulta del fondo
Un usuario con CAJA:VER SHALL consultar el saldo general, cada apartado y los movimientos del fondo por rango de fechas, con un resumen de salidas por naturaleza. Así se ve cuánto de lo guardado fue al banco, a proveedores, a gastos y al dueño.

#### Scenario: Adónde fue lo guardado
- **WHEN** se consulta un mes en que salieron del fondo 5000.00 en depósitos, 1200.00 en mercadería, 300.00 en gastos y 2000.00 al dueño
- **THEN** el resumen muestra TRASLADO 5000.00, COMPRA_MERCADERIA 1200.00, GASTO 300.00 y RETIRO_DUENO 2000.00

### Requirement: Salidas registradas por la planilla
La planilla SHALL registrar salidas del fondo con naturaleza PAGO_PERSONAL, el empleado como responsable y referencia al pago, con el mismo control de saldo (SALDO_INSUFICIENTE). Quien paga solo necesita su permiso de planilla. Al anular el pago, la planilla registra una entrada de reversión al apartado de origen, o al saldo general si el apartado está cerrado. El resumen por naturaleza MUST restar esa entrada de PAGO_PERSONAL.

#### Scenario: Pago de planilla desde el fondo
- **WHEN** la planilla paga 1200.00 a un cajero desde el saldo general, que tiene 2000.00
- **THEN** el fondo registra una salida PAGO_PERSONAL con el cajero como responsable y referencia al pago, y el saldo queda en 800.00

#### Scenario: Anulación de un pago de planilla desde el fondo
- **WHEN** se anula ese pago de 1200.00
- **THEN** el fondo registra una entrada de 1200.00 al saldo general y el resumen por naturaleza ya no cuenta esos 1200.00 como PAGO_PERSONAL

### Requirement: Salidas registradas por compras
Las compras SHALL registrar salidas del fondo con naturaleza COMPRA_MERCADERIA por los pagos de compras al contado y los abonos a proveedores. Cada salida lleva el proveedor del catálogo, cuyo nombre también queda en el campo de proveedor, y la referencia a la compra o al abono. Sigue el control de saldo (SALDO_INSUFICIENTE). Al anular, se registra una entrada de reversión al apartado de origen, o al saldo general si el apartado está cerrado, y el resumen por naturaleza MUST restarla.

#### Scenario: Abono desde un apartado
- **WHEN** se abonan 500.00 a "Textil Norte" desde el apartado "Mercadería" con saldo 900.00
- **THEN** el apartado registra una salida COMPRA_MERCADERIA de 500.00 con el proveedor y la referencia al abono, y su saldo queda en 400.00

#### Scenario: Anulación del abono
- **WHEN** se anula ese abono de 500.00
- **THEN** el apartado recibe una entrada de 500.00 y el resumen por naturaleza ya no la cuenta como COMPRA_MERCADERIA

#### Scenario: Saldo insuficiente
- **WHEN** se intenta pagar una compra con 900.00 de un fondo con 700.00 de saldo general
- **THEN** el sistema rechaza el pago con la regla SALDO_INSUFICIENTE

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

### Requirement: Fondo de otra sede
Cerrar un apartado de una sede sin acceso para el usuario MUST responder 403 `SEDE_NO_PERMITIDA`, sin cambiarlo y sin informar su saldo. Un depósito desde el fondo a una cuenta de una sede sin acceso MUST responder 403 `SEDE_NO_PERMITIDA`, sin sacar dinero del fondo.

#### Scenario: Apartado ajeno
- **WHEN** un usuario con acceso solo a "NORTE" cierra un apartado de "CENTRO" que tiene S/ 500
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA`, sin el saldo, y el apartado sigue abierto

#### Scenario: Depósito a otra sede
- **WHEN** ese usuario deposita desde el fondo de "NORTE" en la cuenta de "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y no cambian el fondo ni la cuenta
