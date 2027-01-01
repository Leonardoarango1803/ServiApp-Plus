# tienda/recepcion-mercaderia Specification

## Purpose

Sigue la mercadería comprada desde que se despacha como encomienda hasta que entra al stock. Registra la agencia, la llegada al terminal o a la tienda, el flete y los pasajes pagados, el conteo del cuaderno de ingresos y su comparación con lo comprado, y el visto bueno del dueño.

## Requirements

### Requirement: Registro de la recepción
Un usuario con COMPRAS:GESTIONAR o COMPRAS:RECIBIR SHALL registrar una recepción para una sede y un almacén de esa sede. Su origen puede ser ENCOMIENDA o ENTREGA_DIRECTA, y lleva fecha y nota opcionales. Una ENCOMIENDA MUST indicar una agencia de la lista AGENCIA_ENCOMIENDA y el lugar de entrega (TIENDA o TERMINAL). Opcionalmente lleva el número de guía o recibo, los bultos y el flete por pagar. La recepción recibe un número correlativo por sede.

#### Scenario: Encomienda despachada por el dueño
- **WHEN** el dueño registra una encomienda por la agencia "Shalom" con guía 0045-778812, 3 sacos y entrega en TERMINAL, adjuntando la foto del recibo
- **THEN** se crea la recepción R-0012 EN_CAMINO con esos datos

#### Scenario: Encomienda sin agencia
- **WHEN** se registra una ENCOMIENDA sin agencia
- **THEN** el sistema rechaza la recepción con un error de validación de la agencia

#### Scenario: Proveedor que entrega en la tienda
- **WHEN** el encargado registra una ENTREGA_DIRECTA de "Confecciones Rosita"
- **THEN** la recepción se crea RECIBIDA, lista para contar

### Requirement: Contenido esperado de la recepción
La recepción SHALL indicar lo que se espera recibir de tres maneras: con las líneas de una o varias compras vigentes de la sede, con las líneas compradas de un pedido, o con líneas escritas a mano. Cada línea esperada tiene descripción, producto opcional, cantidad y costo cuando viene de una compra. Una compra MUST NOT estar en dos recepciones vigentes.

#### Scenario: Saco con dos compras
- **WHEN** la recepción R-0012 se arma con la compra al por menor del dueño y la compra a "Confecciones Rosita"
- **THEN** la recepción espera todas las líneas de ambas compras, con su cantidad y costo

#### Scenario: Compra ya incluida
- **WHEN** se intenta agregar a otra recepción una compra que ya está en la R-0012
- **THEN** el sistema rechaza la línea por conflicto

#### Scenario: Sin compras registradas
- **WHEN** el dueño no registró compras y escribe a mano "20 camisas varón" y "80 polos negros varón"
- **THEN** la recepción espera esas líneas sin costo

### Requirement: Llegada al terminal y a la tienda
Un usuario con COMPRAS:RECIBIR SHALL registrar la llegada de una encomienda. Si va a TERMINAL, primero registra su llegada al terminal, que la deja EN_TERMINAL, y después su llegada a la tienda. La llegada a la tienda MUST registrar fecha y hora, quién recibe y los bultos recibidos, y deja la recepción RECIBIDA. Si llegan menos bultos que los enviados, la recepción MUST quedar marcada con esa diferencia.

#### Scenario: Recogida del terminal
- **WHEN** la encomienda R-0012 llega al terminal el 2026-12-05 y Ángel la trae a la tienda esa tarde con los 3 sacos
- **THEN** la recepción pasa por EN_TERMINAL y queda RECIBIDA con la hora de llegada y quién la recibió

#### Scenario: Falta un saco
- **WHEN** se envían 3 sacos y llegan 2
- **THEN** la recepción queda RECIBIDA y marcada con 1 bulto faltante

### Requirement: Gastos de recepción
Un usuario con COMPRAS:RECIBIR SHALL registrar gastos de una recepción no anulada, como flete o pasajes. Cada gasto lleva una categoría de egreso con naturaleza GASTO, un monto positivo, su origen (CAJA o EXTERNO), el empleado opcional y una nota. Con origen CAJA, el gasto MUST salir de la sesión abierta de quien lo registra, como egreso del día con referencia a la recepción. Un gasto SHALL poder anularse con motivo, y su anulación se revierte en la caja.

#### Scenario: Flete pagado en la tienda
- **WHEN** la agencia entrega en la tienda y el cajero registra 25.00 en la categoría "Pago de encomienda" desde la caja
- **THEN** la sesión registra un egreso GASTO de 25.00 con referencia a la recepción, y la recepción lo suma a sus gastos

#### Scenario: Pasajes para recoger del terminal
- **WHEN** se registran 6.00 de pasajes de ida y vuelta de Ángel y 30.00 de flete en el terminal, ambos desde la caja
- **THEN** la recepción tiene 36.00 de gastos y la caja dos egresos GASTO ligados a ella

#### Scenario: Categoría que no es gasto
- **WHEN** se registra un gasto de recepción con una categoría de naturaleza RETIRO_DUENO
- **THEN** el sistema rechaza el gasto con un error de validación de la categoría

### Requirement: Conteo de la mercadería
Un usuario con COMPRAS:RECIBIR SHALL registrar el conteo de una recepción RECIBIDA. Por cada línea esperada indica la cantidad contada, que puede escribir por partes (por ejemplo "12+14" o "8+5+5"). El sistema guarda las partes y su suma. También SHALL agregar líneas que llegaron sin esperarse y adjuntar la foto del cuaderno. El conteo se guarda y se corrige hasta terminarlo, y al terminarlo la recepción queda POR_APROBAR.

#### Scenario: Cantidades por partes
- **WHEN** se cuenta "Polos deportivos dama" como "12+14" y "Shorts varón" como "8+5+5"
- **THEN** las líneas quedan con 26 y 18 contados, y conservan sus partes

#### Scenario: Llegó algo no esperado
- **WHEN** en el saco aparecen 4 "Short playero dama" que no estaban en las compras
- **THEN** el conteo agrega esa línea como no esperada con 4 contados

#### Scenario: Partes inválidas
- **WHEN** se escribe "12+-3" como cantidad contada
- **THEN** el sistema rechaza el conteo con un error de validación de la línea

### Requirement: Conteo a ciegas
Mientras la recepción no está POR_APROBAR, a un usuario sin COMPRAS:APROBAR ni COMPRAS:GESTIONAR el sistema SHALL mostrarle la descripción de cada línea esperada, pero MUST NOT mostrarle la cantidad esperada. Así quien cuenta anota lo que hay, no lo que debería haber.

#### Scenario: El cajero cuenta
- **WHEN** el cajero, que solo tiene COMPRAS:RECIBIR, abre el conteo de la R-0012
- **THEN** ve las líneas esperadas sin sus cantidades

#### Scenario: El dueño revisa
- **WHEN** el dueño, con COMPRAS:APROBAR, abre la misma recepción
- **THEN** ve las cantidades esperadas y contadas

### Requirement: Comparación con lo esperado
Para una recepción contada, el sistema SHALL mostrar por línea lo esperado, lo contado y la diferencia, marcándola como COMPLETA, FALTANTE o SOBRANTE. También SHALL mostrar las líneas no esperadas y los totales de unidades esperadas y contadas.

#### Scenario: Faltan polos
- **WHEN** se esperaban 120 polos blancos varón y se contaron 114
- **THEN** la línea aparece como FALTANTE de 6

#### Scenario: Todo cuadra
- **WHEN** todas las líneas contadas coinciden con lo esperado y no hay líneas no esperadas
- **THEN** la comparación muestra la recepción completa, sin diferencias

### Requirement: Visto bueno del dueño
Un usuario con COMPRAS:APROBAR SHALL aprobar u observar una recepción POR_APROBAR. Observar exige una nota y devuelve la recepción a RECIBIDA para corregir el conteo, con la observación en su historial. Aprobar MUST dejar la recepción APROBADA con quién y cuándo. Si el parámetro APROBACION_RECEPCION de la sede es falso, terminar el conteo MUST aprobar la recepción sin otro paso.

#### Scenario: Dueño observa
- **WHEN** el dueño observa la R-0012 con la nota "Vuelvan a contar los polos blancos, mandé 120"
- **THEN** la recepción vuelve a RECIBIDA y la nota queda en su historial

#### Scenario: Dueño aprueba
- **WHEN** tras el recuento el dueño aprueba la R-0012
- **THEN** la recepción queda APROBADA con su aprobación registrada

#### Scenario: Sin aprobación
- **WHEN** APROBACION_RECEPCION es falso y el encargado termina el conteo
- **THEN** la recepción queda APROBADA de inmediato

### Requirement: Ingreso al stock al aprobar
Al aprobar una recepción, el sistema SHALL ingresar al almacén de la recepción las líneas vinculadas a un producto, con la cantidad contada y motivo COMPRA. El costo es el de la línea de compra o, si no lo hay, el costo vigente del producto, y la referencia es el número de la recepción. Antes de aprobar, un usuario con COMPRAS:APROBAR MAY vincular productos a las líneas. Las líneas sin producto MUST quedar solo como registro.

#### Scenario: Ingreso con el costo de la compra
- **WHEN** se aprueba la R-0012 con 114 polos blancos varón contados, vinculados al producto POL-BL y comprados a 9.00
- **THEN** el almacén recibe un ingreso COMPRA de 114 POL-BL a 9.00 con referencia R-0012, y el costo promedio se recalcula

#### Scenario: Línea sin producto
- **WHEN** se aprueba una recepción con la línea "Chavo deporte dama" sin producto vinculado
- **THEN** esa línea no mueve el stock y queda en la recepción como registro

#### Scenario: Aprobación repetida
- **WHEN** la aprobación de la R-0012 se envía dos veces
- **THEN** el stock se ingresa una sola vez

### Requirement: Faltantes de la recepción a la lista
Al aprobar, un usuario con COMPRAS:APROBAR SHALL poder agregar a la lista abierta de la sede las líneas FALTANTE, con la cantidad que faltó y ligadas a la recepción.

#### Scenario: Reponer lo que no llegó
- **WHEN** se aprueba la R-0012 eligiendo agregar a la lista los 6 polos blancos varón que faltaron
- **THEN** la lista abierta recibe "Polo blanco varón" por 6 ligada a la R-0012

### Requirement: Costo de la recepción
Cada recepción SHALL mostrar el valor de la mercadería de sus compras, sus gastos de recepción vigentes y el costo total. También SHALL mostrar el gasto de recepción por unidad contada, solo como dato informativo, sin cambiar el costo de los productos.

#### Scenario: Costo con flete
- **WHEN** la R-0012 tiene 1840.00 de mercadería, 36.00 de gastos y 200 unidades contadas
- **THEN** la recepción muestra un costo total de 1876.00 y 0.18 de gasto por unidad

### Requirement: Anulación de recepciones
Un usuario con COMPRAS:GESTIONAR SHALL anular con motivo una recepción no aprobada. Sus compras MUST quedar libres para otra recepción. Sus gastos de recepción se mantienen, porque el dinero ya se gastó, salvo que se anulen uno por uno. Una recepción APROBADA MUST NOT anularse: sus diferencias se corrigen con ajustes de inventario.

#### Scenario: Encomienda registrada dos veces
- **WHEN** se anula la R-0013 con motivo "Duplicada"
- **THEN** la recepción queda ANULADA y sus compras pueden agregarse a otra recepción

#### Scenario: Recepción aprobada
- **WHEN** se intenta anular la R-0012 aprobada
- **THEN** el sistema rechaza la anulación con un error de regla de negocio

### Requirement: Consulta de recepciones
Un usuario con COMPRAS:VER SHALL listar las recepciones de una sede por estado y rango de fechas, incluidas las que están por llegar (EN_CAMINO y EN_TERMINAL). Cada una muestra su agencia, guía, bultos, gastos y diferencias. También SHALL ver el detalle con sus líneas, conteo, comparación, gastos, adjuntos e historial.

#### Scenario: Por llegar
- **WHEN** se listan las recepciones por llegar de la sede
- **THEN** el resultado muestra las encomiendas EN_CAMINO y EN_TERMINAL con su agencia, guía y fecha de envío

### Requirement: Recepciones solo de las sedes del usuario
Un usuario sin acceso a todas las sedes SHALL ver y cambiar solo las recepciones de sus sedes: contenido, llegadas, gastos, conteo, observación, vínculos, aprobación y anulación. Leer una de otra sede MUST responder 404; cambiarla MUST responder 403 `SEDE_NO_PERMITIDA` sin guardar nada y sin revelar su estado. Un gasto MUST NOT ir a nombre de un empleado de una sede sin acceso para el usuario, ni de uno cesado.

#### Scenario: Aprobar una recepción de otra sede
- **WHEN** un usuario de NORTE aprueba una recepción POR_APROBAR de CENTRO
- **THEN** recibe 403 y el stock de CENTRO no cambia

#### Scenario: Anular un gasto de otra sede
- **WHEN** un usuario de NORTE anula el flete de una recepción de CENTRO
- **THEN** recibe 403 y el gasto sigue vigente

### Requirement: Fecha esperada de llegada
Una recepción en camino SHALL poder llevar la fecha en que se espera su llegada a la tienda. Es opcional y MUST NOT ser anterior a la fecha de la recepción. Se SHALL poder cambiar o quitar mientras la recepción esté en camino o en el terminal, con los permisos que permiten registrarla y en una sede con acceso.

#### Scenario: Registrar con fecha esperada
- **WHEN** se registra una recepción en camino con llegada esperada para el jueves
- **THEN** queda guardada y se ve en su detalle

#### Scenario: Fecha anterior
- **WHEN** se indica una llegada esperada anterior a la fecha de la recepción
- **THEN** el sistema responde 400 indicando el campo llegadaEsperada

#### Scenario: Ya llegó
- **WHEN** se intenta cambiar la fecha esperada de una recepción ya recibida
- **THEN** el sistema responde 409 y no la cambia
