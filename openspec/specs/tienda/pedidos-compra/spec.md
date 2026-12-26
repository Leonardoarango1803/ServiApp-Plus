# tienda/pedidos-compra Specification

## Purpose

Reemplaza la lista de faltantes escrita a mano: se anota durante la semana lo que falta en la tienda, se envía como pedido al dueño o a un proveedor por WhatsApp, se sigue línea por línea qué se compró y qué no, y lo que no se compró pasa al siguiente pedido o se desiste con motivo, sin perder el rastro.

## Requirements

### Requirement: Lista de faltantes abierta por sede
Cada sede SHALL tener una sola lista de faltantes abierta, que se crea sola cuando no existe. Un usuario con COMPRAS:ANOTAR SHALL agregar, editar y quitar líneas de la lista abierta en cualquier momento de la semana. Quitar una línea de la lista abierta MUST borrarla solo si nunca formó parte de un pedido; si viene trasladada de un pedido anterior, MUST desistirse con motivo.

#### Scenario: Anotar durante la semana
- **WHEN** el lunes la cajera anota "Polo varón cuello redondo" y el jueves el encargado anota "Short chalis dama"
- **THEN** ambas líneas quedan en la misma lista abierta de la sede, con quién y cuándo las anotó

#### Scenario: Quitar una línea anotada por error
- **WHEN** se quita de la lista abierta una línea recién anotada que nunca se envió
- **THEN** la línea se elimina

#### Scenario: Quitar una línea trasladada
- **WHEN** se quita de la lista abierta una línea que vino del pedido anterior
- **THEN** el sistema pide el motivo y la línea queda desistida, sin borrarse

### Requirement: Líneas de faltante en texto libre
Cada línea SHALL tener una descripción libre obligatoria y, opcionalmente: cantidad positiva, tallas y colores tomados de las listas TALLA y COLOR de la empresa, precio de referencia, producto del catálogo, proveedor sugerido y nota. Si se vincula un producto y no se escribe descripción, la descripción MUST tomarse del nombre del producto. Una talla o un color que no existe en la lista MUST rechazarse.

#### Scenario: Faltan tallas de un modelo
- **WHEN** se anota "Pantalón jean varón clásico" con tallas 28 y 30, sin cantidad
- **THEN** la línea queda con sus dos tallas y sin cantidad

#### Scenario: Faltan colores con precio de referencia
- **WHEN** se anota "Polo varón" con colores rojo, verde y negro, cantidad 12 y precio de referencia 45.00
- **THEN** la línea queda con sus tres colores, la cantidad y el precio de referencia

#### Scenario: Talla que no existe
- **WHEN** se anota una línea con la talla "XXXL" y la lista TALLA de la empresa no la tiene
- **THEN** el sistema rechaza la línea con un error de validación de la talla

#### Scenario: Línea vinculada al catálogo
- **WHEN** se anota una línea solo con el producto "POL-001 Polo básico blanco" y cantidad 24
- **THEN** la línea toma la descripción "Polo básico blanco" y queda vinculada al producto

### Requirement: Sugerencias por stock mínimo
El sistema SHALL listar, para la sede, los productos activos cuyo stock en sus almacenes está por debajo de su stock mínimo y que no tienen ya una línea en la lista abierta, con la cantidad que falta para llegar al mínimo. Un usuario con COMPRAS:ANOTAR SHALL agregar a la lista abierta una, varias o todas las sugerencias como líneas vinculadas al producto.

#### Scenario: Producto bajo el mínimo
- **WHEN** el polo básico blanco tiene stock mínimo 20 y stock 6 en los almacenes de la sede
- **THEN** la sugerencia lo muestra con 14 por comprar

#### Scenario: Ya anotado
- **WHEN** el polo básico blanco ya tiene una línea en la lista abierta
- **THEN** no aparece entre las sugerencias

#### Scenario: Agregar todas
- **WHEN** se agregan todas las sugerencias a la lista abierta
- **THEN** cada producto sugerido queda como una línea vinculada con la cantidad que falta

### Requirement: Envío del pedido
Un usuario con COMPRAS:ANOTAR SHALL enviar la lista abierta como pedido, dirigido al dueño o a un proveedor activo. El pedido MUST recibir un número correlativo por sede, guardar la fecha, quién lo envió, su destino y sus líneas, y quedar ENVIADO. Al enviarlo, la sede MUST quedar con una nueva lista abierta vacía. Una lista sin líneas MUST NOT enviarse.

#### Scenario: Lista enviada al dueño
- **WHEN** la lista abierta tiene 15 líneas y el encargado la envía al dueño
- **THEN** se crea el pedido P-0007 ENVIADO con esas 15 líneas en PENDIENTE y la sede queda con una lista abierta vacía

#### Scenario: Pedido directo al proveedor
- **WHEN** se envía la lista abierta al proveedor "Confecciones Rosita"
- **THEN** el pedido queda dirigido a ese proveedor

#### Scenario: Lista vacía
- **WHEN** se intenta enviar una lista abierta sin líneas
- **THEN** el sistema rechaza el envío con un error de regla de negocio

### Requirement: Mensaje del pedido para WhatsApp
Para cada pedido el sistema SHALL armar el texto del mensaje y un enlace de WhatsApp listo para abrir. El texto empieza con el parámetro ENCABEZADO_PEDIDO y sigue con la sede, el número y la fecha del pedido. Después va una línea por faltante con cantidad, descripción, tallas, colores y precio de referencia, si los tiene. El enlace MUST ir al número del proveedor o al parámetro WHATSAPP_PEDIDOS de la sede. Sin número, MUST ser un enlace para compartir sin destinatario.

#### Scenario: Mensaje al dueño
- **WHEN** WHATSAPP_PEDIDOS es 51987111222 y se pide el mensaje del pedido P-0007
- **THEN** el sistema devuelve el texto con el encabezado y las 15 líneas, y un enlace a wa.me/51987111222 con ese texto

#### Scenario: Línea con tallas y colores
- **WHEN** el pedido tiene la línea de 12 polos varón, colores rojo, verde y negro, referencia 45.00
- **THEN** el texto la muestra como "12 Polo varón · colores: rojo, verde, negro · ref. S/ 45.00"

#### Scenario: Sin número configurado
- **WHEN** la sede no tiene WHATSAPP_PEDIDOS y el pedido va al dueño
- **THEN** el enlace abre WhatsApp para elegir el contacto, con el texto ya escrito

### Requirement: Seguimiento por línea
Un usuario con COMPRAS:GESTIONAR SHALL marcar cada línea de un pedido no cerrado como COMPRADO, con cantidad y costo unitario opcionales, o NO_COMPRADO, con un motivo de la lista MOTIVO_NO_COMPRA. También SHALL devolverla a PENDIENTE. Una cantidad comprada menor que la pedida MUST dejar la línea COMPRADO_PARCIAL con el saldo pendiente. El pedido MUST pasar a EN_COMPRA con la primera marca.

#### Scenario: Comprado
- **WHEN** el dueño marca como comprada la línea de 24 polos básicos blancos
- **THEN** la línea queda COMPRADO y el pedido pasa a EN_COMPRA

#### Scenario: Ya no lo venden
- **WHEN** el dueño marca "Short chalis dama" como NO_COMPRADO con el motivo "Ya no lo fabrican"
- **THEN** la línea queda NO_COMPRADO con su motivo y quién lo marcó

#### Scenario: Comprado en parte
- **WHEN** de 12 polos varón pedidos el dueño marca 8 comprados
- **THEN** la línea queda COMPRADO_PARCIAL con 4 por resolver

#### Scenario: No comprado sin motivo
- **WHEN** se marca una línea NO_COMPRADO sin motivo
- **THEN** el sistema rechaza la marca con un error de validación del motivo

### Requirement: Resumen del seguimiento
El sistema SHALL armar un mensaje de WhatsApp con el estado del pedido, para que el dueño lo envíe a la tienda. El mensaje agrupa las líneas en compradas (con su cantidad), compradas en parte (con lo que falta), no compradas (con su motivo) y pendientes.

#### Scenario: Avance del dueño
- **WHEN** el pedido tiene 10 líneas compradas, 1 en parte, 2 no compradas y 2 pendientes
- **THEN** el mensaje lista los cuatro grupos con sus líneas, y el motivo de cada no comprada

### Requirement: Cierre del pedido con traslado o desistimiento
Un usuario con COMPRAS:GESTIONAR SHALL cerrar un pedido decidiendo, por cada línea no comprada, pendiente o con saldo, entre TRASLADAR al siguiente pedido o DESISTIR con motivo. Trasladar MUST crear en la lista abierta una línea con lo que falta, ligada a la original. Sin una decisión por cada línea, el pedido MUST NOT cerrarse. Ninguna línea MUST borrarse.

#### Scenario: Pasar al siguiente pedido
- **WHEN** al cerrar el pedido P-0007 se traslada la línea de 4 polos varón que faltaron
- **THEN** la lista abierta recibe "Polo varón" por 4 ligada a la línea del P-0007, y el P-0007 queda CERRADO

#### Scenario: Desistir
- **WHEN** al cerrar se desiste de "Short chalis dama" con el motivo "Ya no lo fabrican"
- **THEN** la línea queda DESISTIDO con su motivo y no pasa a la lista abierta

#### Scenario: Falta decidir
- **WHEN** se intenta cerrar un pedido con una línea NO_COMPRADO sin decisión
- **THEN** el sistema rechaza el cierre e indica las líneas sin decidir

#### Scenario: Todo comprado
- **WHEN** todas las líneas del pedido están COMPRADO
- **THEN** el pedido se cierra sin pedir decisiones

### Requirement: Anulación de un pedido sin seguimiento
Un usuario con COMPRAS:GESTIONAR SHALL anular, con motivo, un pedido ENVIADO que todavía no tiene ninguna línea marcada. Sus líneas MUST volver a la lista abierta de la sede, ligadas a la línea del pedido anulado.

#### Scenario: Pedido enviado por error
- **WHEN** se anula el pedido P-0008 recién enviado con motivo "Faltaba revisar el almacén"
- **THEN** el pedido queda ANULADO y sus líneas vuelven a la lista abierta

#### Scenario: Pedido con seguimiento
- **WHEN** se intenta anular un pedido EN_COMPRA
- **THEN** el sistema rechaza la anulación con un error de regla de negocio

### Requirement: Trazabilidad de faltantes
Cada línea SHALL mostrar su recorrido: dónde se anotó, en qué pedidos estuvo, qué estado tuvo en cada uno y cómo terminó, comprada o desistida. El sistema SHALL listar los faltantes trasladados dos o más veces y los desistidos en un rango de fechas, con su motivo.

#### Scenario: Faltante recurrente
- **WHEN** "Pantalón jean varón clásico talla 28" no se compró en los pedidos P-0005 y P-0006 y se trasladó las dos veces
- **THEN** la línea de la lista abierta muestra que estuvo en dos pedidos y aparece en los faltantes recurrentes

#### Scenario: Desistidos del mes
- **WHEN** se consultan los desistidos de diciembre de 2026
- **THEN** el resultado lista cada línea desistida con su pedido, fecha, motivo y quién decidió

### Requirement: Consulta de pedidos
Un usuario con COMPRAS:VER SHALL listar los pedidos de una sede por estado y rango de fechas, con su destino y el avance: líneas compradas, en parte, no compradas y pendientes. También SHALL ver el detalle de un pedido con sus líneas.

#### Scenario: Pedidos en curso
- **WHEN** se listan los pedidos EN_COMPRA de la sede
- **THEN** cada pedido muestra su número, destino, fecha de envío y avance por estado de línea

### Requirement: Pedidos solo de las sedes del usuario
Un usuario sin acceso a todas las sedes SHALL ver y cambiar solo los pedidos y las líneas de faltantes de sus sedes, incluidos el mensaje, el resumen y la trazabilidad. Leer uno de otra sede MUST responder 404; cambiarlo MUST responder 403 `SEDE_NO_PERMITIDA` sin guardar nada y sin revelar su estado.

#### Scenario: Pedido de otra sede
- **WHEN** un usuario de NORTE pide el mensaje de un pedido de CENTRO y luego marca una de sus líneas
- **THEN** recibe 404 y 403, y la línea sigue PENDIENTE

#### Scenario: Pedido ya cerrado de otra sede
- **WHEN** un usuario de NORTE intenta cerrar un pedido CERRADO de CENTRO
- **THEN** recibe 403, no el aviso de que ya está cerrado
