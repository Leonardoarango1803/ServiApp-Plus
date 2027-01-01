# tienda/campanas Specification

## Purpose
Organiza las fechas especiales del negocio como campañas, con sus promociones, sus productos y su página en la tienda web. Así el negocio prepara cada fecha a tiempo y después ve, canal por canal, qué le dejó.

## Requirements

### Requirement: Campañas
Un usuario con PRECIOS:PROMOCIONES SHALL crear una campaña con:
- código único y nombre;
- descripción;
- fecha de inicio y de fin;
- canales;
- productos o modelos destacados;
- promociones y cupones vinculados.

Una promoción o un cupón MUST pertenecer a lo sumo a una campaña. El estado de la campaña se deriva de sus fechas: `PROGRAMADA`, `ACTIVA` o `FINALIZADA`, salvo que esté en `BORRADOR` o `CANCELADA`.

#### Scenario: Campaña del Día de la Madre
- **WHEN** se crea la campaña "DIA-MADRE-2027" del 1 al 11 de mayo en los canales WHATSAPP y WEB, con 12 productos destacados y la promoción "Regalos 15 %"
- **THEN** la campaña queda `PROGRAMADA` hasta el 1 de mayo

#### Scenario: Promoción en dos campañas
- **WHEN** se vincula a una campaña una promoción que ya pertenece a otra
- **THEN** el sistema responde 409 `PROMOCION_EN_OTRA_CAMPANA`

### Requirement: Cancelación de una campaña
Cancelar una campaña SHALL pausar sus promociones y desactivar sus cupones. Las ventas ya hechas no cambian. Una campaña `FINALIZADA` MUST NOT cancelarse.

#### Scenario: Cancelar a mitad
- **WHEN** se cancela una campaña activa
- **THEN** sus promociones quedan pausadas y dejan de aplicarse desde ese momento

### Requirement: Calendario de fechas especiales
La empresa SHALL ver un calendario de fechas especiales con las fechas de Perú que sugiere la plataforma, como Día de la Madre, Día del Padre, Fiestas Patrias, Navidad o inicio de clases, y con sus propias fechas, con nombre y fecha, anuales o únicas. La empresa puede ocultar fechas sugeridas. Cada fecha indica si tiene una campaña que la cubra.

#### Scenario: Aniversario propio
- **WHEN** la empresa agrega la fecha anual "Aniversario Bodega Ángel" el 15 de setiembre
- **THEN** la fecha aparece en el calendario cada año, sin campaña

### Requirement: Aviso de fecha especial sin campaña
Una fecha especial visible que empieza dentro de los días de anticipación configurados, 21 por defecto, y que no tiene campaña SHALL aparecer en la bandeja de pendientes como fuente `FECHA_ESPECIAL`.

#### Scenario: Navidad sin preparar
- **WHEN** faltan 20 días para Navidad y no hay campaña que la cubra
- **THEN** la bandeja de pendientes muestra el aviso de Navidad

### Requirement: Resultados de una campaña
Un usuario con PRECIOS:VER SHALL consultar los resultados de una campaña desde su inicio hasta hoy o su fin. Para las ventas no anuladas de sus productos, promociones y cupones, muestra unidades, venta bruta, descuento, venta neta y margen, en total y por canal. Los compara con un período base de igual duración antes de la campaña.

#### Scenario: Balance por canal
- **WHEN** la campaña vendió 120 unidades, 70 por WhatsApp y 50 en la página, y el período base vendió 80
- **THEN** los resultados muestran 120 unidades con su desglose por canal y +50 % frente al período base

### Requirement: Campaña con promociones y ventas de varias sedes
Los resultados de una campaña y su período base SHALL contar solo las ventas de las sedes del usuario. La campaña SHALL mostrar solo las promociones que el usuario puede ver, y editarla MUST conservar las demás. Cancelar una campaña, o vincularle o quitarle una promoción, SHALL exigir acceso a las sedes de las promociones que cambian; sin él MUST responder 403 `SEDE_NO_PERMITIDA` sin guardar nada.

#### Scenario: Resultados desde una tienda
- **WHEN** la campaña vendió 70 unidades en CENTRO y 50 en NORTE, y un usuario de NORTE consulta sus resultados
- **THEN** ve 50 unidades, comparadas con el período base de NORTE

#### Scenario: Cancelar una campaña con una promoción de otra tienda
- **WHEN** un usuario de NORTE cancela una campaña que incluye una promoción de CENTRO
- **THEN** recibe 403, y la campaña y sus promociones siguen activas

### Requirement: Duración máxima de una campaña
Una campaña SHALL durar hasta 366 días. Crearla o editarla con un período más largo MUST responder 400 en `hasta`.

#### Scenario: Campaña de dos años
- **WHEN** un usuario crea la campaña "Aniversario" del 2027-01-01 al 2028-12-31
- **THEN** el sistema responde 400 en `hasta` y no guarda la campaña

### Requirement: Ventas sin costo en los resultados de una campaña
El margen de los resultados de una campaña SHALL sumar solo las líneas vendidas con costo, en total, por canal y en el período base. Una línea que salió del inventario con costo 0, o sin movimiento, no tiene costo. Unidades, descuento y venta MUST sumar todas. Si nada de lo vendido tiene costo, `costo` y `margen` MUST quedar vacíos. La respuesta MUST traer las unidades y la venta neta sin costo, y los productos vendidos así en la campaña.

#### Scenario: Un producto sin costo
- **WHEN** una campaña vendió 10 polos de 40.00 con costo 22.00 y 10 bolsas de 5.00 sin costo
- **THEN** la venta neta es 450.00, el margen 180.00 y la venta neta sin costo 50.00, y las bolsas aparecen entre los productos sin costo con 10 unidades

#### Scenario: Canal sin ningún costo
- **WHEN** en esa campaña los polos se vendieron por WhatsApp y las bolsas en la página
- **THEN** WhatsApp muestra un margen de 180.00 y la página lo muestra vacío

#### Scenario: Producto que recibió su costo a mitad de la campaña
- **WHEN** se vendieron 5 bolsas de 5.00 sin costo y otras 5 cuando ya costaban 3.00
- **THEN** la venta neta es 50.00, el margen 10.00 y la venta neta sin costo 25.00

#### Scenario: Campaña sin ventas
- **WHEN** se consulta una campaña que todavía no vendió nada
- **THEN** el costo y el margen son 0 y no hay productos sin costo
