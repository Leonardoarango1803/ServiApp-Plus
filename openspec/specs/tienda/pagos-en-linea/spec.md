# tienda/pagos-en-linea Specification

## Purpose
Cobra en línea los pedidos de la tienda web en la cuenta del negocio. El estado de cada pago se confirma con la pasarela, para que ningún pedido se entregue sin haberse cobrado y cada reembolso quede registrado.

## Requirements

### Requirement: Módulo y permisos de pagos en línea
El sistema SHALL ofrecer el módulo contratable `PAGOS_EN_LINEA`, que depende de `TIENDA_WEB` y se incluye en los planes PRUEBA y PRO. Sus permisos son `PAGOS_EN_LINEA:CONFIGURAR` (cuentas de pasarela), `PAGOS_EN_LINEA:VER` (pagos y conciliación) y `PAGOS_EN_LINEA:REEMBOLSAR`.

#### Scenario: Sin el módulo
- **WHEN** una empresa sin el módulo `PAGOS_EN_LINEA` consulta sus pagos en línea
- **THEN** el sistema responde 403

### Requirement: Creación del cobro
Al registrarse un pedido del canal `WEB` con pago en línea, el sistema SHALL crear un cobro en la cuenta activa de la empresa por el total del pedido en soles. La respuesta MUST traer la dirección de pago de la pasarela, a la que el cliente va para pagar. El cobro vence con el tiempo para pagar de la tienda, de 10 a 60 minutos, 30 por defecto. Si la pasarela no responde, el pedido MUST NOT crearse y el sistema responde 503 `PASARELA_NO_DISPONIBLE`.

#### Scenario: Pedido con pago en línea
- **WHEN** un visitante registra un pedido de 69.20 por el canal `WEB` con pago en línea
- **THEN** se crea un cobro de 69.20 PEN vigente 30 minutos y la respuesta trae la dirección de pago

#### Scenario: Pasarela caída
- **WHEN** la pasarela no responde al crear el cobro
- **THEN** el sistema responde 503 `PASARELA_NO_DISPONIBLE` y no crea el pedido ni la reserva

### Requirement: Estados del cobro
Un cobro SHALL pasar por estos estados:
- `CREADO`: al crearlo;
- `PENDIENTE`: el cliente inició el pago y la pasarela aún no lo resuelve;
- `APROBADO`, `RECHAZADO` o `EXPIRADO`: estados finales del pago;
- `REEMBOLSADO` o `REEMBOLSADO_PARCIAL`: después de un reembolso.

Cada cambio MUST quedar en el historial del cobro con su origen: notificación, consulta, retorno o proceso.

#### Scenario: Pago rechazado
- **WHEN** la pasarela informa que el pago de un cobro fue rechazado
- **THEN** el cobro queda `RECHAZADO` y el cliente puede intentar pagar de nuevo mientras el cobro no venza

### Requirement: Confirmación con la pasarela
Ante una notificación de la pasarela, el sistema SHALL verificar su firma y luego consultar el estado del cobro a la pasarela, sin confiar en el contenido de la notificación. Ante el retorno del cliente, SHALL consultar a la pasarela a lo sumo una vez cada 30 segundos por cobro. Una notificación con firma inválida MUST responder 401 y no cambiar nada. Una notificación repetida MUST NOT repetir efectos.

#### Scenario: Notificación falsificada
- **WHEN** llega una notificación de pago aprobado con una firma inválida
- **THEN** el sistema responde 401 y el cobro no cambia

#### Scenario: Notificación repetida
- **WHEN** la pasarela envía dos veces la notificación de un pago aprobado
- **THEN** el cobro queda `APROBADO` una sola vez, con un solo evento de aprobación

#### Scenario: Retornos repetidos del cliente
- **WHEN** el retorno del pago de un pedido llega 20 veces en 10 segundos con el código correcto
- **THEN** el sistema consulta a la pasarela una sola vez y las 20 respuestas muestran el estado del cobro que conoce

#### Scenario: Retorno después de la espera
- **WHEN** el retorno del pago llega de nuevo 31 segundos después de la última consulta a la pasarela y el cobro sigue `PENDIENTE`
- **THEN** el sistema vuelve a consultar a la pasarela

### Requirement: Monto verificado
Al aprobarse un pago, el sistema SHALL comparar el monto y la moneda que informa la pasarela con los del cobro. Si difieren, MUST marcar el cobro `EN_REVISION`, no dar el pedido por pagado y mostrarlo en la bandeja de pendientes.

#### Scenario: Monto distinto
- **WHEN** la pasarela informa un pago aprobado de 10.00 para un cobro de 69.20
- **THEN** el cobro queda `EN_REVISION` y el pedido no pasa a `PAGADO`

### Requirement: Consulta de cobros sin respuesta
Un proceso periódico SHALL consultar a la pasarela los cobros `CREADO` o `PENDIENTE` sin cambios por más de 5 minutos, y aplicar su estado. Al vencer el tiempo para pagar sin un pago aprobado, MUST marcar el cobro `EXPIRADO`.

#### Scenario: Notificación perdida
- **WHEN** la pasarela aprobó un pago pero su notificación nunca llegó
- **THEN** el proceso periódico consulta el cobro y lo marca `APROBADO`

### Requirement: Reembolsos
Un usuario con `PAGOS_EN_LINEA:REEMBOLSAR` SHALL reembolsar un cobro aprobado, total o parcialmente, con un motivo. La suma de reembolsos MUST NOT superar el monto cobrado. Si la pasarela admite reembolsos, el sistema MUST pedirlo a la pasarela y registrar su resultado. Si no los admite, se registra como reembolso manual, con la referencia de la devolución.

#### Scenario: Reembolso parcial
- **WHEN** se reembolsan 20.00 de un cobro aprobado de 69.20 por una talla faltante
- **THEN** el cobro queda `REEMBOLSADO_PARCIAL` con 49.20 neto

#### Scenario: Reembolso excesivo
- **WHEN** se intenta reembolsar 80.00 de un cobro de 69.20
- **THEN** el sistema responde 422 `REEMBOLSO_EXCEDIDO`

### Requirement: Conciliación de pagos en línea
Un usuario con `PAGOS_EN_LINEA:VER` SHALL listar los cobros por período, estado, pasarela y modo, con el pedido, el monto, la comisión y el neto que informa la pasarela, y los reembolsos. El listado MUST incluir los totales cobrados, reembolsados, de comisión y neto del período.

#### Scenario: Totales del mes
- **WHEN** en el mes hubo 3 cobros aprobados por 300.00 con 12.00 de comisión y un reembolso de 20.00
- **THEN** la conciliación muestra cobrado 300.00, reembolsado 20.00, comisión 12.00 y neto 268.00

### Requirement: Resultado de la pasarela siempre guardado
El tiempo máximo de espera entre operaciones MUST NOT cancelar el registro de un reembolso hecho por la pasarela ni de un pago aprobado que llegó por notificación. Ese registro SHALL esperar lo necesario. Las consultas programadas SHALL cortarse al cumplirse la espera y repetirse en la siguiente vuelta.

#### Scenario: Reembolso con el cobro ocupado
- **WHEN** la pasarela devuelve el dinero y el cobro está ocupado por otra operación más de 10 segundos
- **THEN** el reembolso queda registrado al liberarse y la pasarela recibe una sola solicitud

#### Scenario: Pago aprobado con el cobro ocupado
- **WHEN** la pasarela notifica un pago aprobado y el cobro está ocupado más de 10 segundos
- **THEN** el cobro queda aprobado al liberarse

#### Scenario: Consulta programada con el cobro ocupado
- **WHEN** el proceso programado encuentra aprobado un cobro ocupado más de 10 segundos
- **THEN** sigue con los demás y lo aprueba en una vuelta posterior
