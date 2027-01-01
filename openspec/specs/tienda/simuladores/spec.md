# tienda/simuladores Specification

## Purpose

Permite probar una promoción o un cambio de precio antes de hacerlo, con las ventas reales de un período base, para ver cuánto margen se gana o se pierde y cuánto más habría que vender para no perder.

## Requirements

### Requirement: Configuración de la simulación
La empresa SHALL configurar cómo se estima el aumento de ventas de una promoción, `MANUAL` (por defecto) o `HISTORIAL`, y la cantidad de días del período base por defecto, de 7 a 365 (por defecto 28). Un usuario con SIMULADORES:SIMULAR SHALL consultarla y cambiarla. Un valor fuera de esos MUST rechazarse con un error de validación.

#### Scenario: Cambiar a historial
- **WHEN** un usuario con SIMULADORES:SIMULAR configura la estimación `HISTORIAL` y 56 días de período base
- **THEN** las siguientes simulaciones aprenden el aumento del historial y usan por defecto los 56 días anteriores a hoy

#### Scenario: Valor no válido
- **WHEN** se configura la estimación `MAGIA`
- **THEN** el sistema responde con un error de validación en estimación

### Requirement: Período base de una simulación
Toda simulación SHALL tomar las ventas detalladas no anuladas de un período base. Por defecto son los días configurados que terminan ayer. La simulación MAY indicar otro período, cuyo inicio no puede ser posterior a su fin. Las unidades por día de cada producto son sus unidades del período base divididas entre los días del período.

#### Scenario: Período por defecto
- **WHEN** hoy es 2027-07-20, el período base configurado es 28 días y se simula sin indicar período
- **THEN** el período base va del 2027-06-22 al 2027-07-19

#### Scenario: Período invertido
- **WHEN** se simula con un período base del 2027-07-10 al 2027-07-01
- **THEN** el sistema responde con un error de validación en el período base

### Requirement: Simulación de una promoción
Un usuario con SIMULADORES:SIMULAR SHALL simular una promoción con los mismos datos y validaciones que una promoción de PRECIOS. Las unidades sin promoción son las unidades por día por los días de vigencia en que la promoción rige. Las unidades con promoción son esas por (1 + aumento). La simulación no guarda nada.

#### Scenario: Polo al 15 %
- **WHEN** el polo cuesta 22.00, se vende a 40.00, vendió 2 unidades por día en el período base, y se simula 15 % durante 10 días con aumento de 60 %
- **THEN** sin promoción: 20 unidades y margen 360.00; con promoción: 32 unidades, venta bruta 1280.00, descuento 192.00, venta neta 1088.00, costo 704.00 y margen 384.00, con diferencia de margen +24.00

#### Scenario: Solo los martes
- **WHEN** se simula una promoción de 14 días que rige solo los martes y en ese rango hay 2 martes
- **THEN** las unidades sin promoción se calculan con 2 días

#### Scenario: Promoción no válida
- **WHEN** se simula un descuento de 120 %
- **THEN** el sistema responde con el mismo error de validación que al registrar la promoción

### Requirement: Descuento simulado por unidad
El descuento de cada producto SHALL calcularse aplicando la promoción, al precio actual, a cada línea vendida del producto en el período base. Así un NxM o un precio por cantidad respetan cuántas unidades llevaba cada cliente. El descuento por unidad es el descuento total de esas líneas entre sus unidades. Un producto sin ventas en el período base MUST aparecer con 0 unidades y marcado sin historial de ventas.

#### Scenario: 3x2 en jabón
- **WHEN** el jabón se vende a 4.50, cuesta 2.50, en el período base todas sus líneas fueron de 3 unidades, vendió 3 por día, y se simula un 3x2 de 14 días con aumento de 50 %
- **THEN** el descuento por unidad es 1.50; sin promoción: 42 unidades y margen 84.00; con promoción: 63 unidades, descuento 94.50 y margen 31.50

#### Scenario: Clientes que no llegan a la promoción
- **WHEN** en el período base las líneas de jabón fueron de 1 unidad y se simula un 3x2
- **THEN** el descuento por unidad es 0 y el margen con promoción solo cambia por el aumento

### Requirement: Aumento de equilibrio
Cada producto y el total de la simulación SHALL mostrar el aumento de ventas mínimo con el que el margen con promoción iguala al margen sin promoción. Si el margen por unidad con promoción es 0 o negativo, no hay aumento que lo compense y la simulación MUST indicarlo sin un valor.

#### Scenario: Equilibrio del polo
- **WHEN** el polo deja 18.00 por unidad sin promoción y 12.00 con el 15 %
- **THEN** el aumento de equilibrio es 50.00 %

#### Scenario: Promoción que no se compensa
- **WHEN** un producto que cuesta 4.00 y se vende a 4.50 se simula con un 3x2
- **THEN** la simulación indica que ningún aumento compensa la promoción

### Requirement: Aumento manual
Con la estimación `MANUAL`, el aumento de ventas SHALL ser el que indica el usuario en la simulación, entre −100 % y 1000 %. Si no lo indica, es 0. La respuesta MUST decir que el aumento es manual.

#### Scenario: Sin indicar aumento
- **WHEN** la estimación es `MANUAL` y se simula sin aumento
- **THEN** la simulación usa 0 % y muestra el origen MANUAL

### Requirement: Aumento aprendido del historial
Con la estimación `HISTORIAL`, el aumento SHALL salir de promociones pasadas que ya terminaron o llevan al menos 7 días. Por cada promoción y producto con al menos 5 unidades en los días del período base previos a su inicio, el aumento es unidades por día durante la promoción entre unidades por día antes, menos 1. Se promedian ponderados por las unidades previas. Se usan primero los productos simulados y, si no hay ninguno, los de sus categorías.

#### Scenario: Aprendido de los mismos productos
- **WHEN** la estimación es `HISTORIAL` y una promoción pasada de polos vendió 3 por día durante 10 días, contra 2 por día en los 28 días previos
- **THEN** una simulación de polos usa un aumento de 50.00 %, con origen HISTORIAL y esa promoción en la lista de promociones usadas

#### Scenario: Aprendido de la categoría
- **WHEN** la estimación es `HISTORIAL`, los productos simulados nunca tuvieron promoción y otro producto de su categoría sí
- **THEN** la simulación usa el aumento de ese producto y lo indica como aprendido de la categoría

### Requirement: Respaldo manual del historial
Con la estimación `HISTORIAL` y sin promociones pasadas que cumplan las condiciones, la simulación SHALL usar el aumento que indicó el usuario, o 0 si no indicó ninguno. La respuesta MUST decir que no hubo historial suficiente y que el origen es MANUAL.

#### Scenario: Sin historial
- **WHEN** la estimación es `HISTORIAL`, no hay promociones pasadas aplicables y el usuario indica 20 %
- **THEN** la simulación usa 20 % con origen MANUAL y avisa que no hubo historial suficiente

### Requirement: Simulación de un cambio de precio
Un usuario con SIMULADORES:SIMULAR SHALL simular un precio nuevo o un porcentaje para productos o una categoría, con una variación de unidades esperada (por defecto 0 %). Por producto MUST mostrar los precios y márgenes por unidad actuales y nuevos, el margen del período base con cada precio, las unidades para igualar el margen actual y el valor del stock a cada precio.

#### Scenario: Subir el polo
- **WHEN** el polo cuesta 22.00, se vende a 40.00, vendió 60 unidades en el período base, tiene 20 en stock, y se simula 44.00 con variación de −10 %
- **THEN** el margen por unidad pasa de 18.00 a 22.00, el margen del período de 1080.00 a 1188.00 con 54 unidades, las unidades para igualar son 49.09 (−18.18 %) y el stock vale 800.00 y 880.00

#### Scenario: Precio por debajo del costo
- **WHEN** se simula para el polo un precio de 20.00
- **THEN** la simulación marca el producto por debajo del costo y no muestra unidades para igualar

### Requirement: Costo usado en la simulación
Las simulaciones SHALL usar como costo de cada producto su costo base de PRECIOS: el costo promedio o el último costo de compra, según la configuración de la empresa. Un producto sin costo MUST aparecer marcado sin costo y sin margen.

#### Scenario: Último costo de compra
- **WHEN** la empresa usa el último costo de compra, el polo tiene costo promedio 22.00 y último costo 26.00
- **THEN** la simulación usa 26.00

### Requirement: Acceso a los simuladores
Las simulaciones SHALL requerir el módulo SIMULADORES activo. SIMULADORES:SIMULAR permite simular y configurar. Sin el permiso o sin el módulo MUST responder 403.

#### Scenario: Usuario solo con VER
- **WHEN** un usuario con SIMULADORES:VER y sin SIMULADORES:SIMULAR simula una promoción
- **THEN** el sistema responde 403

### Requirement: Simulación por canal
La simulación de una promoción SHALL aceptar los canales de la promoción. El período base y el aumento aprendido del historial MUST usar solo las ventas de esos canales. El resultado se muestra por canal.

#### Scenario: Polo al 20 % solo por WhatsApp
- **WHEN** se simula 20 % en el polo solo en `WHATSAPP` y en el período base se vendieron 1 polo por día por WhatsApp y 3 en el mostrador
- **THEN** la simulación parte de 1 unidad por día y no cuenta las del mostrador

### Requirement: Cupo en la simulación
Si la promoción simulada tiene cupo o máximo por pedido, las unidades con promoción SHALL limitarse al cupo. El resultado MUST indicar si el cupo se agotaría y en qué día de la vigencia.

#### Scenario: Cupo agotado antes de tiempo
- **WHEN** se simula una oferta con cupo de 50 polos que estima 10 polos por día durante 7 días
- **THEN** la simulación cuenta 50 unidades con oferta y avisa que el cupo se agota el quinto día

### Requirement: Simulación de una campaña
Un usuario con SIMULADORES:SIMULAR SHALL simular una campaña completa: todas sus promociones a la vez, sobre sus productos y canales, con la regla del mayor descuento por línea. Muestra los totales de la campaña, por promoción y por canal.

#### Scenario: Campaña con dos promociones
- **WHEN** se simula una campaña con 15 % en "Regalos" y un 3x2 en "Tarjetas"
- **THEN** la simulación muestra unidades, descuento y margen de cada promoción y el total de la campaña

### Requirement: Productos sin costo en la simulación de una campaña
El margen de una campaña simulada, en total, por promoción y por canal, SHALL sumar solo los productos con costo, tanto sin promociones como con ellas. Las unidades, el descuento y la venta SHALL sumar todos los productos. Cada producto sin costo MUST aparecer marcado con `sinCosto` y sin margen. Un producto con costo y sin ventas en el período base SHALL salir con margen 0.00, y sumar cero en el total y en las promociones que lo alcanzan. Si ninguno tiene costo, el margen MUST quedar vacío.

#### Scenario: Un producto sin costo
- **WHEN** se simula una campaña de 10 % solo en polos, sin aumento, con 10 polos de 40.00 y costo 22.00, y 10 bolsas de 5.00 sin costo
- **THEN** la venta neta pasa de 450.00 a 410.00 y el margen de 180.00 a 140.00, y las bolsas salen con `sinCosto` y sin margen

#### Scenario: Margen por canal
- **WHEN** en esa campaña los polos se venden por WhatsApp y las bolsas en la tienda
- **THEN** el canal WhatsApp muestra un margen de 140.00 y el de la tienda lo muestra vacío

#### Scenario: Ningún producto con costo
- **WHEN** se simula una campaña solo con las bolsas
- **THEN** el margen y la diferencia de margen quedan vacíos

### Requirement: Ventas de las sedes del usuario en las simulaciones
Las simulaciones de una promoción, una campaña o un precio, y el aumento aprendido del historial, SHALL usar solo las ventas de las sedes del usuario. Simular una promoción para una sede sin acceso MUST responder 403 `SEDE_NO_PERMITIDA`.

#### Scenario: Simulación desde una tienda
- **WHEN** un producto vendió 80 unidades en CENTRO y 20 en NORTE en el período base, y un usuario de NORTE simula un precio nuevo
- **THEN** la simulación parte de 20 unidades

### Requirement: Días máximos de lo simulado
El simulador SHALL simular promociones y campañas de hasta 366 días. Una promoción o campaña más larga MUST responder 400 antes de armar las cifras por día, en `promocion.hasta` o en `campanaId`.

#### Scenario: Promoción de tres años
- **WHEN** un usuario simula una promoción del 2027-01-01 al 2029-12-31
- **THEN** el sistema responde 400 en `promocion.hasta` sin calcular nada

#### Scenario: Promoción de un año
- **WHEN** un usuario simula una promoción de 366 días
- **THEN** el sistema la simula como hoy

### Requirement: Promociones pasadas que se aprenden
Al estimar el aumento con el historial, el simulador SHALL aprender solo de las promociones pasadas que empezaron en los últimos 366 días. Una promoción que empezó antes MUST quedar fuera del aprendizaje, sin recorrer sus días ni cargar sus ventas.

#### Scenario: Promoción desde el año 1
- **WHEN** hay una promoción pasada del 0001-01-01 a hace 11 días y un usuario simula con la estimación por historial
- **THEN** el simulador no la usa: el aumento sale del valor manual y la respuesta llega sin recorrer esos días

#### Scenario: Promoción de hace 20 días
- **WHEN** hay una promoción pasada que empezó hace 20 días
- **THEN** el simulador aprende de ella como hoy

### Requirement: Margen por canal con el cupo agotado
Cuando una promoción simulada agota su cupo, el margen de cada canal SHALL sumar solo los productos con costo, igual que el total. El descuento MUST reducirse en la misma proporción en todos los productos y canales. Un canal donde ningún producto tiene costo MUST quedar sin margen. En una promoción que vende por un solo canal, ese canal MUST dar las mismas cifras que el total.

#### Scenario: Producto sin costo en el canal
- **WHEN** se simula 10 % con cupo de 10, sin aumento, sobre 10 polos de 40.00 con costo 22.00 y 10 bolsas de 5.00 sin costo, todos vendidos en el mostrador
- **THEN** el margen con promoción es 160.00 en el mostrador y en el total

#### Scenario: Todos los productos con costo
- **WHEN** en esa simulación las bolsas cuestan 3.00
- **THEN** el margen con promoción es 177.50 en el mostrador y en el total
