## ADDED Requirements

### Requirement: Lectura de cobros y ventas de clientes de otra sede
La consulta por id de un cobro SHALL responder 404 cuando el cobro es de una sede a la que el usuario no tiene acceso. El estado de cuenta de un cliente SHALL contar solo los documentos y cobros de las sedes del usuario, y la ficha de un contacto de mesa de ayuda SHALL mostrar solo las últimas ventas del cliente en esas sedes. Un usuario con acceso a todas las sedes y un proceso sin usuario MUST NOT notar cambios.

#### Scenario: Cobro de otra sede por id
- **WHEN** un usuario con VENTAS:VER asignado solo a "NORTE" consulta por su id un cobro registrado en "CENTRO"
- **THEN** recibe 404 y no ve el monto, el medio ni los documentos a los que se aplicó

#### Scenario: Estado de cuenta de un cliente que compra en dos sedes
- **WHEN** ese usuario pide el estado de cuenta de un cliente con una venta al crédito en "NORTE" y otra en "CENTRO"
- **THEN** ve solo el documento y los cobros de "NORTE", con sus totales

#### Scenario: Ficha del contacto en mesa de ayuda
- **WHEN** ese usuario abre la ficha de un contacto cuyo cliente compró en ambas sedes
- **THEN** las últimas ventas son solo las de "NORTE"

### Requirement: Resultados de campaña y simuladores por sede
Los resultados de una campaña (periodo y base), los simuladores de promoción, campaña y precio, y la comparación de un escenario con lo vendido SHALL calcularse solo con las ventas de las sedes del usuario.

#### Scenario: Resultados de una campaña
- **WHEN** un usuario asignado solo a "NORTE" pide los resultados de una campaña con ventas en ambas sedes
- **THEN** las unidades, la venta, el costo y el margen son solo los de "NORTE"

#### Scenario: Simulación de una promoción
- **WHEN** ese usuario simula una promoción para todos los productos
- **THEN** la base de la simulación son solo las ventas de "NORTE"

### Requirement: Cambios en ventas, cobros y precios de otra sede
Anular un consumo del personal o un cobro, corregir un reporte diario, cancelar un cambio de precio programado para una sede, y editar, pausar o reanudar una promoción SHALL exigir acceso a la sede del registro; en una promoción, a cada una de sus sedes. Sin acceso MUST responder 403 `SEDE_NO_PERMITIDA` antes de cualquier efecto. Una sede desactivada MUST NOT impedir estos cambios.

#### Scenario: Anular un cobro de otra sede
- **WHEN** un cajero asignado solo a "NORTE" anula un cobro registrado en "CENTRO"
- **THEN** recibe 403 `SEDE_NO_PERMITIDA`, el cobro sigue vigente, la deuda del cliente no cambia y la caja de "CENTRO" no registra un egreso

#### Scenario: Anular un consumo del personal de otra sede
- **WHEN** ese usuario anula un consumo del personal de "CENTRO"
- **THEN** recibe 403 `SEDE_NO_PERMITIDA` y el cargo al empleado y el reporte diario siguen igual

#### Scenario: Corregir el reporte diario de otra sede
- **WHEN** ese usuario corrige el reporte diario de "CENTRO"
- **THEN** recibe 403 `SEDE_NO_PERMITIDA` y el reporte conserva su total y sus pagos

#### Scenario: Cancelar el precio programado de otra sede
- **WHEN** ese usuario cancela un cambio de precio programado para "CENTRO"
- **THEN** recibe 403 `SEDE_NO_PERMITIDA` y el cambio sigue pendiente

#### Scenario: Pausar la promoción de otra sede
- **WHEN** ese usuario pausa una promoción solo de "CENTRO", o edita una de "NORTE" y "CENTRO"
- **THEN** recibe 403 `SEDE_NO_PERMITIDA` y la promoción sigue igual

#### Scenario: Registros de mi sede
- **WHEN** ese usuario anula un cobro o un consumo de "NORTE", corrige su reporte, cancela su precio programado o pausa una promoción solo de "NORTE"
- **THEN** funciona como hoy

### Requirement: Configuración de ventas y promociones de toda la empresa
Establecer el modo de ventas sin sede, y crear, editar, pausar o reanudar una promoción sin sedes, que valen para toda la empresa, SHALL exigir acceso a todas las sedes. Sin él MUST responder 403 `SEDE_NO_PERMITIDA` sin cambiar nada. Una promoción de toda la empresa SHALL seguir aplicándose en las ventas de todas las sedes.

#### Scenario: Modo de ventas de toda la empresa
- **WHEN** un usuario asignado solo a "NORTE" envía el modo REPORTE_DIARIO sin sede
- **THEN** recibe 403 `SEDE_NO_PERMITIDA` y "CENTRO" sigue registrando ventas detalladas

#### Scenario: Promoción para todas las sedes
- **WHEN** ese usuario crea una promoción sin sedes, o quita las sedes de una de "NORTE"
- **THEN** recibe 403 `SEDE_NO_PERMITIDA` y no se guarda nada

#### Scenario: Modo y promoción de mi sede
- **WHEN** ese usuario establece el modo de "NORTE" o crea una promoción solo para "NORTE"
- **THEN** se guarda como hoy

### Requirement: Repetición de una venta o un cobro de otra sede
La repetición de una venta o de un cobro con una `Idempotency-Key` ya usada SHALL responder 409 `CONFLICTO`, sin devolver el registro, cuando el registro anterior es de una sede a la que el usuario no tiene acceso.

#### Scenario: Clave de una venta de otra sede
- **WHEN** un usuario de "NORTE" registra una venta con la misma clave de una venta de "CENTRO"
- **THEN** recibe 409 `CONFLICTO` sin las líneas, los pagos ni el cliente de esa venta, y no se registra nada
