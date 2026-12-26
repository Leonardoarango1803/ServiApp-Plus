# tienda/pedidos-web Specification

## Purpose
Convierte el carrito de la tienda web en un pedido con número propio, que llega a la tienda por WhatsApp o se completa en la misma página, y que la tienda atiende hasta entregarlo como venta. El stock y la caja quedan al día, y el cliente puede seguir su pedido sin tener cuenta.

## Requirements

### Requirement: Cálculo del carrito
Cualquier visitante de una tienda publicada SHALL calcular su carrito sin guardarlo. El carrito tiene de 1 a 50 líneas de productos publicados con cantidad mayor que 0, una forma de entrega opcional y un cupón opcional. El cálculo MUST usar las mismas reglas de precio de la venta detallada: precio vigente, promoción del día y cupón. Un producto no publicado o inexistente MUST devolverse como línea no válida, sin rechazar el cálculo.

#### Scenario: Producto no publicado en el carrito
- **WHEN** un visitante calcula un carrito con un producto publicado y otro que no lo está
- **THEN** la respuesta calcula el primero y marca el segundo como línea no válida

### Requirement: Resultado del cálculo del carrito
El cálculo del carrito SHALL devolver:
- cada línea con su precio, descuento, promoción, subtotal y disponibilidad;
- el resultado del cupón, con su motivo si no aplica;
- el costo de envío de la forma de entrega;
- el total;
- si se cumple el pedido mínimo de la zona, y cuánto falta.

#### Scenario: Carrito con promoción, cupón y delivery
- **WHEN** un visitante calcula 2 polos de 40.00 durante "Fiestas Patrias" (15 %) con el cupón "BIENVENIDO10" y delivery a "Miraflores" (envío 8.00)
- **THEN** la respuesta muestra descuento de línea 12.00, cupón 6.80, envío 8.00 y total 69.20, sin guardar nada

#### Scenario: Pedido mínimo no alcanzado
- **WHEN** un visitante calcula 20.00 en productos con delivery a una zona de pedido mínimo 30.00
- **THEN** la respuesta indica que no se cumple el mínimo y que faltan 10.00

### Requirement: Registro del pedido web
Un visitante SHALL registrar un pedido en una tienda publicada. El pedido lleva:
- el canal, `WHATSAPP` o `WEB`, entre los habilitados en la tienda;
- las líneas del carrito;
- la forma de entrega;
- un medio de pago aceptado por la tienda;
- los datos del cliente y una nota opcional;
- el cupón opcional;
- el total que el cliente vio.

Registrar el pedido MUST NOT mover el stock. Solo reserva cuando la tienda usa el modo de reserva `AL_PEDIR`.

#### Scenario: Pedido aceptado
- **WHEN** un visitante registra por WhatsApp 3 gaseosas de 5.50, con recojo en la sede Principal, pago YAPE, nombre "Rosa Quispe", teléfono +51912345678 y total visto 16.50, en una tienda con reserva `AL_CONFIRMAR`
- **THEN** el sistema crea el pedido en estado `PENDIENTE` con canal `WHATSAPP` y total 16.50, y el stock no cambia ni se reserva

#### Scenario: Canal no habilitado
- **WHEN** un visitante registra un pedido por el canal `WHATSAPP` en una tienda que solo habilita `WEB`
- **THEN** el sistema responde 422 `CANAL_NO_HABILITADO`

### Requirement: Datos de entrega y del cliente
El pedido SHALL indicar como forma de entrega el recojo en una sede habilitada, o el delivery a una zona activa con dirección y referencia. Además MUST llevar el nombre del cliente, de 2 a 80 caracteres, y su teléfono, +51 de 9 dígitos que empieza con 9. La nota opcional admite hasta 300 caracteres. Un dato que no cumple MUST rechazarse con 400 en su campo.

#### Scenario: Delivery sin dirección
- **WHEN** se registra un pedido con delivery a "Miraflores" sin dirección
- **THEN** el sistema responde 400 en el campo `direccion`

### Requirement: Validación del pedido al registrarlo
Al registrar un pedido, el sistema SHALL recalcularlo y rechazarlo con:
- 409 `PRECIOS_CAMBIARON`, con el cálculo nuevo, si el total difiere del que vio el cliente;
- 422 `SIN_STOCK`, con las líneas afectadas, si alguna línea no tiene stock disponible en el almacén que atiende;
- 422 `PEDIDO_MINIMO`, con lo que falta, si no alcanza el mínimo de la zona;
- 422 `CUPON_NO_VALIDO` si el cupón no aplica.

#### Scenario: Precio cambiado mientras compraba
- **WHEN** el cliente vio un total de 16.50 y, antes de enviar, el precio de la gaseosa sube a 6.00
- **THEN** el sistema responde 409 `PRECIOS_CAMBIARON` con el total nuevo 18.00 y no crea el pedido

#### Scenario: Producto agotado al enviar
- **WHEN** el cliente registra 3 gaseosas y el almacén que atiende tiene 2 disponibles
- **THEN** el sistema responde 422 `SIN_STOCK` con esa línea y no crea el pedido

### Requirement: Número, código y precios del pedido
El pedido aceptado SHALL guardar:
- los precios, descuentos, promociones, cupón y costo de envío calculados, que ya no cambian aunque cambien los precios del catálogo;
- un número correlativo único y consecutivo por empresa con el formato `WEB-000001`;
- un código de seguimiento aleatorio de 8 caracteres;
- el estado `PENDIENTE`.

#### Scenario: Correlativo consecutivo
- **WHEN** dos visitantes registran pedidos al mismo tiempo en una tienda cuyo último pedido es `WEB-000041`
- **THEN** los pedidos reciben `WEB-000042` y `WEB-000043`, sin repetidos ni saltos

#### Scenario: Precio congelado
- **WHEN** se registra un pedido con la gaseosa a 5.50 y después su precio sube a 6.00
- **THEN** el pedido sigue mostrando 5.50

### Requirement: Envío del pedido por WhatsApp
Para un pedido del canal `WHATSAPP`, la respuesta del registro SHALL incluir:
- el número del pedido;
- el código de seguimiento;
- la dirección de seguimiento;
- un enlace `https://wa.me/<whatsapp de la tienda>` con un mensaje ya escrito, que el cliente abre para enviarlo.

El mensaje MUST incluir el número, el cliente, hasta 20 líneas con cantidad, producto y subtotal ("y N productos más" si hay más), el envío, el total, la forma de entrega y el medio de pago.

#### Scenario: Enlace con el pedido
- **WHEN** se registra el pedido `WEB-000001` en la tienda con WhatsApp +51987654321
- **THEN** la respuesta trae un enlace a `https://wa.me/51987654321` cuyo texto incluye "WEB-000001", las líneas, el total y la forma de entrega

### Requirement: Compra completada en la página
Para un pedido del canal `WEB`, la respuesta del registro SHALL incluir el número del pedido, el código y la dirección de seguimiento, y el resumen del pedido con sus líneas, envío, total, forma de entrega y medio de pago. No incluye el enlace con el mensaje del pedido. Si la tienda tiene WhatsApp configurado, MAY incluir un enlace para consultar a la tienda que solo menciona el número del pedido.

#### Scenario: Compra en la página
- **WHEN** un visitante completa por el canal `WEB` un pedido de 2 polos con delivery y pago EFECTIVO contra entrega
- **THEN** la respuesta trae el número, el código y el resumen del pedido, y el pedido queda `PENDIENTE` con canal `WEB`

### Requirement: Aviso del pedido a la tienda
Si la plataforma tiene configurado el canal de WhatsApp y la tienda tiene número de WhatsApp, el sistema SHALL avisar a ese número que entró un pedido, de cualquier canal. El aviso lleva el número, el cliente y el total. Un fallo del aviso MUST NOT impedir ni deshacer el pedido, y queda registrado en el pedido.

#### Scenario: Aviso que falla
- **WHEN** el canal de WhatsApp de la plataforma está configurado pero el envío del aviso falla
- **THEN** el pedido queda registrado igual, la respuesta trae el enlace y el pedido muestra el aviso como fallido

### Requirement: Seguimiento del pedido por el cliente
Cualquiera que tenga el número y el código de seguimiento SHALL consultar el pedido sin cuenta. La consulta muestra el estado, las fechas de cada cambio de estado, las líneas, el total, la forma de entrega, el medio de pago y el motivo si fue cancelado. Si el número o el código no coinciden, MUST responder 404 sin indicar si el número existe. La consulta MUST NOT mostrar el teléfono completo ni datos de otros pedidos.

#### Scenario: Seguimiento de un pedido confirmado
- **WHEN** el cliente consulta `WEB-000001` con su código después de que la tienda lo confirmó
- **THEN** ve el estado `CONFIRMADO` con la fecha de registro y la de confirmación

#### Scenario: Código equivocado
- **WHEN** alguien consulta `WEB-000001` con un código incorrecto
- **THEN** el sistema responde 404, igual que para un número inexistente

### Requirement: Cancelación por el cliente
El cliente SHALL cancelar su pedido con el número y el código mientras esté `PENDIENTE`. En otro estado, el sistema MUST responder 409 `PEDIDO_NO_CANCELABLE`.

#### Scenario: Cancelación por el cliente
- **WHEN** el cliente cancela su pedido `PENDIENTE`
- **THEN** el pedido queda `CANCELADO` con el motivo "Cancelado por el cliente"

#### Scenario: Cancelación tardía
- **WHEN** el cliente intenta cancelar un pedido `CONFIRMADO`
- **THEN** el sistema responde 409 `PEDIDO_NO_CANCELABLE`

### Requirement: Bandeja de pedidos web
Un usuario con `TIENDA_WEB:PEDIDOS` SHALL ver los pedidos web en orden de llegada. Puede:
- filtrarlos por estado, canal, rango de fechas, forma de entrega y sede;
- buscarlos por número, nombre o teléfono;
- ver la cantidad de pedidos pendientes;
- abrir el detalle de cada pedido, con sus líneas, la disponibilidad actual, el historial de estados con quién los cambió y el resultado del aviso por WhatsApp.

#### Scenario: Pendientes por atender
- **WHEN** hay 3 pedidos `PENDIENTE` y 1 `ENTREGADO`, y se filtra por `PENDIENTE`
- **THEN** la bandeja muestra los 3 pedidos del más antiguo al más reciente

### Requirement: Pedidos web en la bandeja de pendientes
Los pedidos `PENDIENTE`, los `CONFIRMADO` con la reserva vencida y los `CONFIRMADO` con más de 2 días sin entregar SHALL aparecer en la bandeja de pendientes de la empresa como fuente `PEDIDO_WEB`.

#### Scenario: Pedido confirmado olvidado
- **WHEN** un pedido lleva 3 días `CONFIRMADO` sin entregar
- **THEN** aparece en la bandeja de pendientes con la fuente `PEDIDO_WEB`

### Requirement: Ajuste del pedido antes de confirmar
Mientras el pedido está `PENDIENTE`, un usuario con `TIENDA_WEB:PEDIDOS` SHALL bajar cantidades o quitar líneas, con un motivo. No puede subir cantidades, agregar productos ni cambiar precios. El total MUST recalcularse con los precios del pedido. Si el pedido deja de alcanzar el mínimo del cupón, el cupón MUST dejar de aplicarse. El pedido MUST conservar al menos una línea. El ajuste queda en el historial y el cliente lo ve en el seguimiento.

#### Scenario: Producto que no hay
- **WHEN** la tienda quita del pedido una línea de 2 panetones, con el motivo "Sin stock"
- **THEN** el total baja en el subtotal de esa línea y el seguimiento muestra el ajuste con su motivo

### Requirement: Modo de reserva de la tienda
La tienda SHALL elegir cuándo se aparta el stock de un pedido:
- **`SIN_RESERVA`:** nunca; el stock se valida al registrar y se descuenta al entregar;
- **`AL_CONFIRMAR`** (por defecto): cuando la tienda confirma el pedido;
- **`AL_PEDIR`:** al registrar el pedido.

La reserva aparta las cantidades en el almacén que atiende la entrega. No mueve el stock, pero se descuenta del disponible que muestra la tienda web.

#### Scenario: Reserva al pedir
- **WHEN** la tienda usa `AL_PEDIR`, el almacén tiene 5 gaseosas y se registra un pedido de 3
- **THEN** el pedido queda `PENDIENTE` con la reserva de 3, y la tienda web muestra 2 disponibles

#### Scenario: Sin reserva
- **WHEN** la tienda usa `SIN_RESERVA` y confirma un pedido de 3 gaseosas
- **THEN** el pedido queda `CONFIRMADO` y la tienda web sigue mostrando las 5 gaseosas disponibles

### Requirement: Plazo de las reservas
Toda reserva SHALL vencer. Antes de confirmar, vence con el plazo para confirmar el pedido. Después de confirmar, dura el plazo de reserva de la tienda, de 1 a 168 horas, 48 por defecto. Al vencer la reserva de un pedido confirmado, el sistema MUST liberarla y marcar el pedido con la reserva vencida, sin cambiar su estado. La tienda SHALL poder renovarla con el stock disponible en ese momento.

#### Scenario: Reserva vencida
- **WHEN** un pedido lleva 49 horas `CONFIRMADO` en una tienda con plazo de reserva de 48 horas
- **THEN** la reserva se libera, el pedido sigue `CONFIRMADO` con la marca de reserva vencida y aparece en la bandeja de pendientes

### Requirement: Confirmación del pedido
Un usuario con `TIENDA_WEB:PEDIDOS` SHALL confirmar un pedido `PENDIENTE`. Según el modo de reserva:
- **`AL_CONFIRMAR`:** se aparta el stock al confirmar. Si el stock disponible no alcanza, el sistema MUST responder 422 `SIN_STOCK` con las líneas afectadas, y el pedido sigue `PENDIENTE`.
- **`AL_PEDIR`:** la reserva que ya tiene pasa al plazo de reserva de la tienda.
- **`SIN_RESERVA`:** la confirmación informa las líneas sin stock suficiente, sin rechazarse.

#### Scenario: Confirmación que reserva
- **WHEN** la tienda usa `AL_CONFIRMAR`, el almacén TIENDA tiene 5 gaseosas y se confirma un pedido de 3
- **THEN** el pedido queda `CONFIRMADO`, el stock sigue en 5 y la tienda web muestra 2 disponibles para otros pedidos

#### Scenario: Stock agotado al confirmar
- **WHEN** la tienda usa `AL_CONFIRMAR`, se confirma un pedido de 3 gaseosas y solo quedan 2 disponibles
- **THEN** el sistema responde 422 `SIN_STOCK` con la línea afectada y el pedido sigue `PENDIENTE`

### Requirement: Cupón al confirmar
Al confirmar un pedido con cupón, el sistema SHALL volver a validar el cupón y contar su uso desde ese momento. Si el cupón ya no es válido, MUST responder 422 `CUPON_NO_VALIDO`. La tienda puede entonces quitar el cupón y confirmar, y el total se recalcula.

#### Scenario: Cupón agotado al confirmar
- **WHEN** se confirma un pedido con un cupón que agotó sus usos después de registrado el pedido
- **THEN** el sistema responde 422 `CUPON_NO_VALIDO`, y al quitar el cupón el pedido se confirma con el total sin descuento de cupón

### Requirement: Pedido listo
Un usuario con `TIENDA_WEB:PEDIDOS` SHALL marcar un pedido `CONFIRMADO` como `LISTO`, que significa listo para recoger o en camino. El cliente lo ve en el seguimiento.

#### Scenario: Listo para recoger
- **WHEN** la tienda marca como listo un pedido confirmado con recojo
- **THEN** el pedido queda `LISTO` y el seguimiento lo muestra

### Requirement: Entrega con registro de la venta
Un usuario con `TIENDA_WEB:PEDIDOS` y `VENTAS:CREAR` SHALL entregar un pedido `CONFIRMADO` o `LISTO`. La entrega MUST registrar, en una sola operación, una venta detallada en la sede y el almacén de la forma de entrega, con los precios, descuentos, promociones, cupón y costo de envío del pedido. Esa venta descuenta el stock y entra a la caja como cualquier venta. El pedido queda `ENTREGADO`, con la venta enlazada, y su reserva, si tiene, se libera.

#### Scenario: Entrega con venta
- **WHEN** se entrega un pedido confirmado de 3 gaseosas de 5.50 con delivery de 8.00 pagado por YAPE
- **THEN** se registra una venta de 24.50 con cargo de envío 8.00, el stock baja en 3, la reserva se libera y el pedido queda `ENTREGADO` con la venta enlazada

### Requirement: Pagos y fallos en la entrega
Por defecto, el pago de la entrega SHALL ser el medio del pedido por el total. Al entregar se pueden indicar otros pagos, que deben sumar el total, y la caja. Si la venta se rechaza (por ejemplo, por stock insuficiente o caja cerrada), el pedido MUST seguir en su estado con su reserva intacta, y el sistema devuelve el error de la venta.

#### Scenario: Entrega con pago distinto
- **WHEN** el pedido decía YAPE pero el cliente paga 24.50 en efectivo al recibir
- **THEN** la venta se registra con un pago EFECTIVO de 24.50

#### Scenario: Venta rechazada
- **WHEN** se entrega un pedido y la venta se rechaza porque la caja está cerrada
- **THEN** el pedido sigue `CONFIRMADO` con su reserva y el sistema devuelve el error de la venta

### Requirement: Cancelación y vencimiento de pedidos
Un usuario con `TIENDA_WEB:PEDIDOS` SHALL cancelar un pedido `PENDIENTE`, `CONFIRMADO` o `LISTO`, con un motivo obligatorio. Cancelar MUST liberar la reserva, si tiene, y el uso del cupón. Un pedido `ENTREGADO` MUST NOT cancelarse: para revertirlo se anula su venta.

Un pedido `PENDIENTE` que no se confirma dentro de las horas que configura la tienda (de 1 a 72, 24 por defecto) MUST pasar a `VENCIDO` en un proceso periódico, que libera su reserva si tiene, y el cliente lo ve en el seguimiento.

#### Scenario: Cancelación de un pedido confirmado
- **WHEN** la tienda cancela un pedido confirmado de 3 gaseosas con el motivo "Cliente no contesta"
- **THEN** el pedido queda `CANCELADO` con ese motivo y las 3 gaseosas vuelven a estar disponibles en la tienda web

#### Scenario: Pedido no atendido
- **WHEN** un pedido lleva 25 horas `PENDIENTE` y la tienda tiene 24 horas configuradas
- **THEN** el proceso periódico lo pasa a `VENCIDO`

#### Scenario: Pedido entregado
- **WHEN** se intenta cancelar un pedido `ENTREGADO`
- **THEN** el sistema responde 409 `PEDIDO_NO_CANCELABLE`

### Requirement: Pago en línea en el canal WEB
Con el módulo `PAGOS_EN_LINEA` activo y una cuenta de pasarela activa, la tienda SHALL ofrecer el pago en línea en el canal `WEB`, solo o junto a los medios contra entrega. Un pedido con pago en línea MUST quedar `ESPERANDO_PAGO` con una reserva de stock que vence con el cobro, sea cual sea el modo de reserva de la tienda. Un pedido `ESPERANDO_PAGO` MUST NOT confirmarse ni ajustarse.

#### Scenario: Pedido esperando el pago
- **WHEN** un visitante registra un pedido de 3 gaseosas con pago en línea en una tienda con modo `SIN_RESERVA`
- **THEN** el pedido queda `ESPERANDO_PAGO` con una reserva de 3 gaseosas que vence con el cobro

### Requirement: Pedido pagado
Al aprobarse su cobro, el pedido SHALL pasar a `PAGADO`. Su reserva pasa al plazo de reserva de la tienda, y la tienda recibe el aviso. Un pedido `PAGADO` sigue el mismo ciclo que uno confirmado: listo, entrega y cancelación. Si el cobro expira o el cliente lo abandona, el pedido MUST pasar a `EXPIRADO` y liberar la reserva.

#### Scenario: Pago aprobado
- **WHEN** se aprueba el cobro de un pedido `ESPERANDO_PAGO`
- **THEN** el pedido queda `PAGADO`, su reserva se extiende y el seguimiento lo muestra

#### Scenario: Pago no completado
- **WHEN** vencen los 30 minutos sin pago aprobado
- **THEN** el pedido queda `EXPIRADO` y su reserva se libera

### Requirement: Pago aprobado tarde
Si un cobro se aprueba cuando su pedido ya está `EXPIRADO`, el sistema SHALL intentar reservar de nuevo el stock. Si alcanza, el pedido pasa a `PAGADO`. Si no alcanza, el pedido pasa a `PAGADO_SIN_STOCK`, aparece en la bandeja de pendientes y la tienda decide si lo entrega cuando tenga stock o si lo cancela con reembolso.

#### Scenario: Pago tardío sin stock
- **WHEN** un cobro se aprueba 5 minutos después de expirar su pedido y otro cliente ya compró el último producto
- **THEN** el pedido queda `PAGADO_SIN_STOCK` y aparece en la bandeja de pendientes

### Requirement: Cancelación de un pedido pagado
Cancelar un pedido `PAGADO` o `PAGADO_SIN_STOCK`, o uno `LISTO` que se pagó en línea, SHALL exigir `PAGOS_EN_LINEA:REEMBOLSAR` y reembolsar el cobro: por la pasarela, o como reembolso manual si la pasarela no los admite. Si la pasarela rechaza el reembolso, el pedido MUST NOT cancelarse y el sistema devuelve el error.

#### Scenario: Cancelar con reembolso
- **WHEN** la tienda cancela un pedido pagado de 69.20 con el motivo "Sin stock"
- **THEN** se reembolsan 69.20 por la pasarela, el cobro queda `REEMBOLSADO` y el pedido `CANCELADO`

#### Scenario: Cancelar un pedido pagado que ya estaba listo
- **WHEN** la tienda marca listo un pedido pagado de 68.00 y después lo cancela
- **THEN** se reembolsan 68.00 y el pedido queda `CANCELADO`

### Requirement: Pedidos web limitados a las sedes del usuario
La cantidad de pedidos pendientes SHALL contar solo los pedidos de las sedes a las que el usuario tiene acceso. Abrir el detalle de un pedido, o ajustarlo, confirmarlo, renovar su reserva, cambiar su estado o cancelarlo, MUST exigir acceso a la sede del pedido. Si el usuario no lo tiene, el sistema MUST responder 403 `SEDE_NO_PERMITIDA` sin mostrar los datos del pedido ni cambiarlo.

#### Scenario: Cantidad de pendientes de mis sedes
- **WHEN** hay 2 pedidos `PENDIENTE` en "CENTRO" y 3 en "NORTE", y un usuario que solo tiene "CENTRO" consulta la cantidad de pendientes
- **THEN** recibe 2

#### Scenario: Detalle de un pedido de otra sede
- **WHEN** ese usuario abre por su identificador un pedido de "NORTE"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y no muestra el nombre, el teléfono ni la dirección del cliente

#### Scenario: Cambiar un pedido de otra sede
- **WHEN** ese usuario intenta confirmar, ajustar, renovar la reserva, cambiar el estado o cancelar un pedido de "NORTE"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA`, el pedido no cambia y su reserva de stock queda igual

#### Scenario: Usuario con todas las sedes
- **WHEN** un usuario con `CONFIGURACION:TODAS_LAS_SEDES` consulta la cantidad de pendientes
- **THEN** recibe 5

### Requirement: Pedido con una devolución pendiente
Mientras el cobro de un pedido tenga un reembolso pendiente, entregar el pedido, cancelarlo o renovar su reserva MUST responder 409 `REEMBOLSO_PENDIENTE` y no cambiarlo. Cuando el reembolso se confirma por el total, cancelar el pedido SHALL hacerse sin pedir otra devolución.

#### Scenario: Cancelación sin respuesta de la pasarela
- **WHEN** se cancela un pedido pagado y la pasarela no responde
- **THEN** el pedido sigue `PAGADO`, el reembolso queda pendiente y el sistema responde 409 `REEMBOLSO_PENDIENTE`

#### Scenario: Entrega con la devolución pendiente
- **WHEN** se intenta entregar ese pedido
- **THEN** el sistema responde 409 `REEMBOLSO_PENDIENTE` y no registra la venta

#### Scenario: Cancelar después de la confirmación
- **WHEN** la pasarela confirmó la devolución total y se vuelve a cancelar el pedido
- **THEN** el pedido queda `CANCELADO` y la pasarela no recibe otra solicitud

### Requirement: Datos del cliente en una sola línea
El nombre, la dirección y la referencia del pedido web SHALL ser texto de una sola línea. Un salto de línea, una tabulación u otro carácter de control MUST responder 400 en su campo.

#### Scenario: Nombre con salto de línea
- **WHEN** un visitante registra un pedido con el nombre "Rosa\nPedido pagado"
- **THEN** el sistema responde 400 en `nombre` y no crea el pedido
