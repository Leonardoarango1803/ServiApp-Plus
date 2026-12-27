## MODIFIED Requirements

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

### Requirement: Traspaso entre apartados
Un usuario con CAJA:CONFIGURAR SHALL traspasar saldo entre el saldo general y un apartado, o entre apartados, sin que cambie el saldo total del fondo.

#### Scenario: Completar una meta con el saldo general
- **WHEN** el apartado "Casa semana 1" tiene 400.00 y se traspasan 100.00 desde el saldo general
- **THEN** el apartado queda con 500.00, el saldo general baja en 100.00 y el saldo total no cambia

#### Scenario: Traspaso sin permiso para configurar
- **WHEN** un cajero con CAJA:OPERAR y sin CAJA:CONFIGURAR intenta traspasar 100.00 a un apartado
- **THEN** el sistema responde acceso denegado y los saldos no cambian
