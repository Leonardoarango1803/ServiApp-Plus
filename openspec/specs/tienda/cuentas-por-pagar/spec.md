# tienda/cuentas-por-pagar Specification

## Purpose

Lleva lo que la tienda debe a sus proveedores por compras a crédito: documentos por pagar con vencimiento, abonos desde la caja, el fondo de guardado o un medio externo, estado de cuenta y antigüedad de la deuda. Así el dueño sabe a quién le debe, cuánto y desde cuándo.

## Requirements

### Requirement: Documento por pagar por compra a crédito
Cada compra con saldo a crédito SHALL generar un documento por pagar del proveedor, con monto y saldo iguales a lo que quedó a crédito. Su fecha de emisión es la de la compra y su vencimiento es esa fecha más el plazo de crédito del proveedor. La deuda con un proveedor MUST ser la suma de los saldos de sus documentos vigentes.

#### Scenario: Compra mixta
- **WHEN** "Confecciones Rosita" tiene plazo de 15 días y el 2026-12-03 se le compran 1840.00 pagando 500.00 del fondo
- **THEN** se genera un documento por pagar de 1340.00 con vencimiento 2026-12-18 y la deuda con el proveedor aumenta en 1340.00

#### Scenario: Compra al contado
- **WHEN** una compra se paga completa al registrarla
- **THEN** no se genera ningún documento por pagar

### Requirement: Deuda inicial con un proveedor
Un usuario con COMPRAS:PAGAR SHALL registrar la deuda que ya existía antes de usar el sistema, como un documento por pagar sin compra. Lleva proveedor, monto positivo, fecha de emisión, vencimiento opcional (por defecto según el plazo del proveedor) y nota obligatoria. Se paga y consulta igual que los demás documentos.

#### Scenario: Deuda anterior al sistema
- **WHEN** se registra que a "Textil Norte" se le deben 2500.00 del 2026-11-20 con nota "Saldo del cuaderno"
- **THEN** la deuda con "Textil Norte" incluye ese documento de 2500.00

### Requirement: Registro de abonos a proveedores
Un usuario con COMPRAS:PAGAR SHALL registrar abonos a un proveedor con monto positivo, origen (CAJA, FONDO o EXTERNO), fecha no futura, nota opcional y clave de idempotencia. El abono MUST aplicarse a los documentos indicados o, si no se indican, a los vigentes por vencimiento más próximo. Un abono mayor que la deuda pendiente MUST rechazarse.

#### Scenario: Abono a los que vencen primero
- **WHEN** un proveedor tiene documentos de 1340.00 que vence el 2026-12-18 y de 600.00 que vence el 2026-12-28 y se le abonan 1500.00 sin indicar documentos
- **THEN** el de 1340.00 queda pagado, al de 600.00 le quedan 440.00 y la deuda pasa a 440.00

#### Scenario: Abono a un documento elegido
- **WHEN** se abonan 600.00 indicando el documento que vence el 2026-12-28
- **THEN** ese documento queda pagado y el otro conserva su saldo

#### Scenario: Abono mayor que la deuda
- **WHEN** se intenta abonar 2000.00 a un proveedor que debe 1940.00
- **THEN** el sistema rechaza el abono indicando la deuda pendiente de 1940.00

#### Scenario: Reintento con la misma clave
- **WHEN** se envía dos veces el mismo abono con la misma clave de idempotencia
- **THEN** se registra un solo abono

### Requirement: Origen del abono
Un abono con origen CAJA SHALL salir como egreso de la categoría de sistema "Pago a proveedor", con naturaleza COMPRA_MERCADERIA. Sale de la sesión abierta de quien lo registra y sigue las reglas de efectivo de la caja. Un abono con origen FONDO SHALL salir del saldo general o de un apartado del fondo de la sede, sin superar su saldo, y requiere CAJA:OPERAR. Un abono EXTERNO SHALL registrar el medio y una referencia opcional.

#### Scenario: Pago al proveedor desde el fondo
- **WHEN** se abonan 800.00 a "Confecciones Rosita" desde el saldo general del fondo
- **THEN** el fondo registra una salida COMPRA_MERCADERIA de 800.00 con ese proveedor y la referencia al abono, y su saldo baja en 800.00

#### Scenario: Pago al proveedor desde la caja
- **WHEN** el cajero abona 200.00 desde su sesión abierta
- **THEN** la sesión registra un egreso "Pago a proveedor" de 200.00 con el proveedor y la referencia al abono

#### Scenario: Transferencia del dueño
- **WHEN** se abonan 1000.00 con el medio externo "Transferencia" y la referencia de la operación
- **THEN** la deuda baja en 1000.00 sin movimientos en la caja ni en el fondo

### Requirement: Anulación de abonos
Un usuario con COMPRAS:PAGAR SHALL anular un abono con motivo obligatorio. La anulación MUST devolver el saldo de los documentos a los que se aplicó y revertir su salida en la caja o en el fondo. El abono queda ANULADO, sin borrarse.

#### Scenario: Abono registrado por error
- **WHEN** se anula con motivo "Monto equivocado" un abono de 800.00 desde el fondo
- **THEN** los documentos recuperan su saldo, la deuda aumenta en 800.00 y el fondo registra la reversión de 800.00

### Requirement: Estado de cuenta del proveedor
Un usuario con COMPRAS:VER SHALL consultar el estado de cuenta de un proveedor en un rango de fechas: deuda inicial, compras a crédito, abonos, anulaciones y deuda final. Cada documento muestra su vencimiento, su saldo y los abonos aplicados.

#### Scenario: Estado de cuenta de diciembre
- **WHEN** se consulta el estado de cuenta de "Confecciones Rosita" de diciembre de 2026
- **THEN** el resultado muestra cada compra a crédito y cada abono con su fecha, y la deuda al inicio y al final del mes

### Requirement: Antigüedad y vencimientos de la deuda
Un usuario con COMPRAS:VER SHALL consultar la deuda con proveedores de una sede agrupada por proveedor y por antigüedad del vencimiento: por vencer, vencida de 1 a 30 días, de 31 a 60, de 61 a 90 y más de 90. También SHALL listar los documentos que vencen en los próximos N días.

#### Scenario: Deuda vencida
- **WHEN** hoy es 2026-12-30 y un documento de 440.00 venció el 2026-12-18
- **THEN** la consulta lo muestra en vencida de 1 a 30 días bajo su proveedor

#### Scenario: Por vencer esta semana
- **WHEN** se listan los documentos que vencen en los próximos 7 días
- **THEN** el resultado muestra cada documento con su proveedor, vencimiento y saldo, del más próximo al más lejano

### Requirement: Abono desde una cuenta de dinero
Con el módulo FINANZAS activo, un abono a un proveedor SHALL poder tener origen CUENTA, con una cuenta BANCO, BILLETERA u OTRA activa y una referencia opcional. El abono sale de la cuenta como egreso COMPRA_MERCADERIA con el proveedor y la referencia al abono, sin superar su saldo (SALDO_CUENTA_INSUFICIENTE). Al anular el abono se registra su reversión. Sin el módulo, el origen CUENTA se rechaza con FINANZAS_NO_DISPONIBLE.

#### Scenario: Abono por transferencia desde el banco
- **WHEN** se abonan 1000.00 a "Confecciones Rosita" desde "BCP Tienda" con la referencia "OP-889305"
- **THEN** la deuda baja en 1000.00 y "BCP Tienda" registra un egreso COMPRA_MERCADERIA de 1000.00 con el proveedor y la referencia al abono

#### Scenario: Anulación del abono desde la cuenta
- **WHEN** se anula ese abono
- **THEN** la deuda vuelve a subir en 1000.00 y "BCP Tienda" registra un ingreso de reversión de 1000.00

#### Scenario: Cuenta inactiva
- **WHEN** se intenta abonar desde una cuenta desactivada
- **THEN** el sistema rechaza el abono con un error de validación de la cuenta

### Requirement: Deuda y abonos solo de las sedes del usuario
Un usuario sin acceso a todas las sedes SHALL ver y anular solo los abonos de sus sedes, y el estado de cuenta de un proveedor SHALL contar solo los documentos y abonos de esas sedes, también en el saldo inicial. Leer un abono de otra sede MUST responder 404; anularlo MUST responder 403 `SEDE_NO_PERMITIDA` sin devolver dinero. Repetir una `Idempotency-Key` usada en otra sede MUST NOT mostrar ese abono. Un abono MUST NOT salir de la cuenta de dinero de una sede sin acceso para el usuario.

#### Scenario: Estado de cuenta con deuda en dos sedes
- **WHEN** se debe S/ 300 al proveedor en CENTRO y S/ 100 en NORTE, y un usuario de NORTE pide su estado de cuenta
- **THEN** ve una deuda de S/ 100 y ningún movimiento de CENTRO

#### Scenario: Anular un abono de otra sede
- **WHEN** un usuario de NORTE anula un abono de CENTRO
- **THEN** recibe 403, el abono sigue vigente y la deuda no cambia

### Requirement: Permiso para abonar desde una cuenta
Registrar un abono con origen CUENTA SHALL exigir FINANZAS:OPERAR, además de COMPRAS:PAGAR. Sin él MUST responder 403 `PERMISO_REQUERIDO`, sin guardar el abono ni cambiar la deuda o la cuenta. Anularlo SHALL seguir devolviendo el dinero a la cuenta sin exigir ese permiso.

#### Scenario: Sin permiso de finanzas
- **WHEN** un usuario con COMPRAS:PAGAR y sin FINANZAS:OPERAR abona 50.00 a "Confecciones Rosita" desde "BCP Tienda"
- **THEN** recibe 403 `PERMISO_REQUERIDO`, y la deuda y el saldo de la cuenta no cambian

#### Scenario: Con permiso
- **WHEN** un usuario con COMPRAS:PAGAR y FINANZAS:OPERAR registra ese abono
- **THEN** la deuda y el saldo de la cuenta bajan 50.00

#### Scenario: Anular sin permiso de finanzas
- **WHEN** el usuario sin FINANZAS:OPERAR anula ese abono
- **THEN** el abono queda ANULADO, y la deuda y el saldo de la cuenta vuelven a como estaban
