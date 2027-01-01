## ADDED Requirements

### Requirement: Lista de ventas
Un usuario con VENTAS:VER SHALL listar, por páginas y de la más reciente a la más antigua, las ventas detalladas de una sede a la que tiene acceso. Cada fila MUST traer el número, la hora, el cliente o el empleado que compró, cuántos productos lleva, los medios de pago con su monto, el total, el estado, si tuvo devoluciones, el canal y el número de comprobante si lo tiene. La lista SHALL filtrarse por medio de pago y por estado. MUST NOT traer el total vendido ni otros importes acumulados.

#### Scenario: Ventas de hoy
- **WHEN** el cajero de "CENTRO" lista las ventas después de registrar la 1395 por 50.00 y la 1396 por 80.00
- **THEN** recibe la 1396 y luego la 1395, cada una con su total, y ningún importe que las sume

#### Scenario: Filtro por medio de pago
- **WHEN** lista las ventas pagadas con Yape y una se pagó con 30.00 en efectivo y 20.00 por Yape
- **THEN** esa venta aparece, con sus dos pagos

#### Scenario: Ventas anuladas o devueltas
- **WHEN** lista las anuladas o devueltas
- **THEN** recibe las ventas anuladas, las devueltas por completo y las que tienen alguna devolución

#### Scenario: Otra sede
- **WHEN** un usuario asignado solo a "NORTE" pide la lista de "CENTRO"
- **THEN** el sistema responde 403 SEDE_NO_PERMITIDA

### Requirement: Fechas de la lista de ventas
Sin fechas, la lista SHALL traer las ventas de hoy, según la hora de Perú. Pedir cualquier otra fecha MUST exigir además VENTAS:REPORTE, con un rango de hasta 92 días.

#### Scenario: Cajero pide ayer
- **WHEN** un usuario con VENTAS:VER, sin VENTAS:REPORTE, lista las ventas de ayer
- **THEN** el sistema responde 403 ACCESO_DENEGADO

#### Scenario: Encargada revisa la semana
- **WHEN** un usuario con VENTAS:VER y VENTAS:REPORTE lista los últimos 7 días
- **THEN** recibe las ventas de esos días, por páginas

#### Scenario: Rango muy largo
- **WHEN** ese usuario pide 93 días
- **THEN** el sistema responde con un error de validación en las fechas

### Requirement: Venta por su número
Un usuario con VENTAS:VER SHALL encontrar una venta de una de sus sedes, de cualquier fecha, por su número o por el número de su comprobante, sin distinguir mayúsculas ni espacios. El número de una nota de crédito SHALL llevar a la venta que corrige. Si no hay ninguna, el sistema MUST responder 404, sin decir si existe en otra sede.

#### Scenario: Número de venta de otro día
- **WHEN** el cajero busca "1352", una venta de la semana pasada en su sede
- **THEN** recibe esa venta

#### Scenario: Número de comprobante
- **WHEN** busca "b001-84", la boleta de la venta 1379
- **THEN** recibe la venta 1379

#### Scenario: Venta de otra sede
- **WHEN** un usuario asignado solo a "NORTE" busca en su sede el número de una boleta de "CENTRO"
- **THEN** el sistema responde 404

### Requirement: Búsqueda de productos para vender
Un usuario con VENTAS:CREAR SHALL buscar, por páginas, los productos activos que se pueden ofrecer en una sede, por palabras del código o del nombre, por código de barras y por categoría, aunque no tenga INVENTARIO:VER. Cada producto MUST traer su código, nombre, unidad, atributos, foto principal, precio vigente en la sede y stock en el almacén de la venta. MUST NOT traer costos, margen ni movimientos. El precio y el almacén MUST ser los que usaría la venta.

#### Scenario: Precio de la sede
- **WHEN** el cajero de "NORTE" busca "martillo", con precio base 25.00 y precio 27.00 en "NORTE"
- **THEN** recibe el martillo a 27.00, con el stock de la tienda de "NORTE" y sin costo

#### Scenario: Lector de código de barras
- **WHEN** busca un texto igual al código de barras de un producto
- **THEN** recibe solo ese producto, marcado como coincidencia exacta

#### Scenario: Producto sin precio
- **WHEN** un producto activo todavía no tiene precio en la sede
- **THEN** aparece marcado como sin precio, y sin un precio 0

#### Scenario: Sin permiso para vender
- **WHEN** un usuario sin VENTAS:CREAR usa esta búsqueda
- **THEN** el sistema responde 403 PERMISO_DENEGADO

### Requirement: Modelos en la búsqueda para vender
Un modelo con variantes SHALL aparecer una sola vez, con el precio más bajo de sus variantes, su stock sumado y cuántas variantes coinciden con lo buscado. Si coinciden solo algunas y son 6 o menos, MUST traerlas listadas. Una palabra de un solo carácter MUST coincidir con una palabra completa del nombre. Al indicar un modelo, SHALL traer todas sus variantes activas con su precio y stock.

#### Scenario: Buscar el modelo
- **WHEN** el cajero busca "polo", con el modelo "Polo básico" de 12 variantes desde 39.00
- **THEN** recibe una sola tarjeta "Polo básico", desde 39.00 y con 12 variantes

#### Scenario: Buscar talla y color
- **WHEN** busca "polo m azul"
- **THEN** la tarjeta trae listada la variante azul en talla M, y no la azul en talla L

#### Scenario: Abrir la tabla de tallas
- **WHEN** pide los productos del modelo "Polo básico"
- **THEN** recibe sus 12 variantes con talla, color, precio y stock

#### Scenario: Páginas completas
- **WHEN** hay 30 tarjetas y se piden páginas de 20
- **THEN** la primera trae 20 y la segunda las otras 10, sin repetir ninguna

### Requirement: Dónde hay cuando no queda
Si un producto no tiene stock en el almacén de la venta, la búsqueda para vender SHALL decir dónde hay: las ubicaciones de ese almacén, los otros almacenes de la sede por su nombre y las demás sedes con su total. El stock MUST ser el que la venta puede sacar, sin contar lo que está en una ubicación.

#### Scenario: Queda en un estante
- **WHEN** en la tienda hay 0 sin ubicación y 5 en "Góndola A"
- **THEN** recibe stock 0 y 5 en "Góndola A"

#### Scenario: Queda en el almacén principal
- **WHEN** el cajero busca un producto con 0 en la tienda, 8 en el almacén principal de su sede y 3 en "NORTE"
- **THEN** recibe stock 0, 8 en el almacén principal y 3 en la sede "NORTE"

#### Scenario: Hay en la tienda
- **WHEN** el producto tiene 5 en la tienda
- **THEN** recibe stock 5, sin otros lugares
