# plataforma/acceso-sedes Specification

## Purpose

Define en qué sedes puede operar y consultar cada usuario de una empresa, cuál es su sede por defecto y cómo se decide la sede de cada operación y de cada consulta.

## Requirements

### Requirement: Sedes asignadas a un usuario
Cada usuario de una empresa SHALL tener una o más sedes activas asignadas y una de ellas como sede por defecto. Un usuario con CONFIGURACION:USUARIOS SHALL consultar y cambiar las sedes de otro usuario con `GET|PUT /api/v1/usuarios/{usuarioId}/sedes`. La sede por defecto MUST estar entre las asignadas; una asignación vacía o con sedes inactivas MUST rechazarse con 400.

#### Scenario: Supervisor de dos sedes
- **WHEN** el administrador asigna a un supervisor las sedes "CENTRO" y "MIRAFLORES", con "MIRAFLORES" por defecto
- **THEN** la consulta de sus sedes devuelve ambas y marca "MIRAFLORES" como sede por defecto

#### Scenario: Sede por defecto no asignada
- **WHEN** se asigna "CENTRO" como única sede y "MIRAFLORES" como sede por defecto
- **THEN** recibe 400 y la asignación no cambia

### Requirement: Asignación inicial
Un usuario que se une a una empresa SHALL quedar asignado a la sede principal como sede por defecto hasta que se cambie su asignación. Al instalar este cambio, cada usuario que ya pertenecía a la empresa MUST quedar asignado a todas sus sedes activas, con la principal por defecto, para que nadie pierda acceso.

#### Scenario: Usuario invitado
- **WHEN** se invita a un usuario a una empresa con dos sedes
- **THEN** queda asignado solo a la sede principal, que es su sede por defecto

#### Scenario: Usuarios existentes
- **WHEN** se migra una empresa con tres usuarios y dos sedes activas
- **THEN** los tres quedan asignados a ambas sedes con la principal por defecto

### Requirement: Acceso a todas las sedes
Un usuario cuyo rol tiene el permiso CONFIGURACION:TODAS_LAS_SEDES SHALL operar y consultar en todas las sedes activas de la empresa, aunque no las tenga asignadas, y consultar las inactivas. El rol Administrador MUST tener este permiso por defecto. Un acceso de soporte de la plataforma SHALL tener acceso a todas las sedes.

#### Scenario: Dueño de la empresa
- **WHEN** el administrador, asignado solo a la sede principal, registra una venta en "MIRAFLORES"
- **THEN** la venta se registra en "MIRAFLORES"

### Requirement: Sede de una operación
Una operación que registra datos de una sede (venta, sesión de caja, movimiento, compra, recepción, asistencia, parámetro de sede, entre otras) SHALL usar la sede que indique la solicitud o, si no indica ninguna, la sede por defecto del usuario. Si indica una sede a la que el usuario no tiene acceso, MUST rechazarse con 403 `SEDE_NO_PERMITIDA`. Los procesos automáticos de la plataforma no tienen usuario y no se restringen por sede.

#### Scenario: Cajera sin indicar sede
- **WHEN** una cajera con sede por defecto "MIRAFLORES" registra una venta sin indicar sede
- **THEN** la venta queda en "MIRAFLORES" y no en la sede principal

#### Scenario: Sede ajena
- **WHEN** esa cajera registra una venta indicando la sede "CENTRO", que no tiene asignada
- **THEN** recibe 403 `SEDE_NO_PERMITIDA` y la venta no se registra

### Requirement: Consultas limitadas a las sedes del usuario
Las consultas de datos que tienen sede SHALL aceptar `sedeId` para filtrar por una sede y, sin él, devolver solo los datos de las sedes a las que el usuario tiene acceso. Indicar una sede sin acceso MUST rechazarse con 403 `SEDE_NO_PERMITIDA`. Los registros de toda la empresa (sin sede) SHALL seguir visibles para quien tenga el permiso de su módulo.

#### Scenario: Ventas de mis sedes
- **WHEN** un supervisor de "CENTRO" y "MIRAFLORES" lista las ventas del día sin filtrar por sede, en una empresa con tres sedes
- **THEN** obtiene solo las ventas de "CENTRO" y "MIRAFLORES"

#### Scenario: Cuenta bancaria de la empresa
- **WHEN** ese supervisor lista las cuentas de dinero
- **THEN** ve las cuentas de sus sedes y las cuentas de toda la empresa, y no las de la tercera sede

### Requirement: Consultas que filtran por sede
Las consultas de reportes diarios de ventas, cuentas por cobrar, gastos fijos y sus vencimientos, alquileres, cuentas de dinero, stock bajo mínimo y rentabilidad SHALL aplicar las reglas de consultas limitadas a las sedes del usuario, igual que ventas, cajas, compras, recepciones, personal, asistencia y planilla.

#### Scenario: Cuentas por cobrar por sede
- **WHEN** un usuario con VENTAS:CUENTAS de la sede "CENTRO" lista las cuentas por cobrar
- **THEN** solo ve las cuentas por cobrar originadas en "CENTRO"

### Requirement: Mis sedes
`GET /api/v1/sedes` SHALL devolver las sedes activas a las que el usuario tiene acceso, marcando su sede por defecto. Con `?todas=true`, un usuario con CONFIGURACION:SEDES SHALL obtener todas las sedes de la empresa, activas e inactivas, con sus datos de administración.

#### Scenario: Selector de sede
- **WHEN** una cajera de "MIRAFLORES" consulta sus sedes
- **THEN** obtiene solo "MIRAFLORES", marcada como sede por defecto

### Requirement: Cambios de sedes vigentes al confirmarse
Un cambio en las sedes asignadas a un usuario o en el estado de una sede MUST regir en la siguiente solicitud una vez confirmado. Una solicitud que corre a la vez que el cambio MUST NOT dejar guardado el acceso anterior. Con varias instancias del servidor, el retraso máximo SHALL ser de 10 segundos.

#### Scenario: Sede quitada con una consulta en curso
- **WHEN** el administrador le quita la sede NORTE a un usuario mientras ese usuario lista ventas de NORTE, y el usuario vuelve a listarlas después de confirmado el cambio
- **THEN** la segunda consulta responde 403 `SEDE_NO_PERMITIDA`

#### Scenario: Sede desactivada
- **WHEN** el administrador desactiva la sede NORTE y un usuario asignado a ella registra una venta en NORTE en la siguiente solicitud
- **THEN** el sistema rechaza la venta por la sede inactiva

#### Scenario: Otra instancia del servidor
- **WHEN** el cambio de sedes se confirma en una instancia y el usuario consulta en otra instancia 11 segundos después
- **THEN** la otra instancia ya aplica la asignación nueva

### Requirement: Consultas de almacenes e inventario por sede
El listado y el detalle de almacenes y sus ubicaciones, el stock y la disponibilidad de un producto, el kárdex, la matriz de stock de un modelo y el detalle de un movimiento de inventario SHALL aplicar las reglas de consultas limitadas a las sedes del usuario.

#### Scenario: Almacenes por sede
- **WHEN** un usuario con ALMACENES:VER de la sede "CENTRO" lista los almacenes
- **THEN** solo ve los almacenes de "CENTRO"

### Requirement: Reportes personalizados por sede
La ejecución, la vista previa y la descarga de los reportes personalizados SHALL aplicar las reglas de consultas limitadas a las sedes del usuario. Como los reportes no reciben `sedeId`, un filtro por el nombre de una sede sin acceso MUST dar un reporte vacío y no 403.

#### Scenario: Reporte de caja por sede
- **WHEN** un usuario con REPORTES:VER y CAJA:VER de la sede "CENTRO" ejecuta un reporte de `CAJA_MOVIMIENTOS`
- **THEN** solo ve los movimientos de las cajas de "CENTRO"

### Requirement: Anulación de una venta de otra sede
La anulación de una venta SHALL exigir acceso a la sede de la venta, como su devolución. Sin acceso MUST responder 403 `SEDE_NO_PERMITIDA` antes de cualquier efecto: no se revierten stock, cobros, caja, finanzas ni promociones.

#### Scenario: Venta de otra sede
- **WHEN** un usuario con VENTAS:ANULAR asignado solo a "NORTE" anula una venta de "CENTRO"
- **THEN** recibe 403 `SEDE_NO_PERMITIDA` y la venta, su stock y su caja quedan sin cambios

#### Scenario: Venta de su sede
- **WHEN** ese usuario anula una venta de "NORTE"
- **THEN** la venta se anula como hoy

### Requirement: Detalle por id de registros de otra sede
El detalle por id de una venta o de un reporte diario de ventas de una sede a la que el usuario no tiene acceso SHALL responder 404, igual que un id inexistente, sin confirmar que el registro existe.

#### Scenario: Venta de otra sede por id
- **WHEN** un usuario con VENTAS:VER asignado solo a "NORTE" consulta por id una venta de "CENTRO"
- **THEN** recibe 404

#### Scenario: Reporte diario de otra sede por id
- **WHEN** ese usuario consulta por id un reporte diario de "CENTRO"
- **THEN** recibe 404

### Requirement: Reporte de uso de promociones por sede
El reporte de uso de promociones y cupones SHALL aplicar las reglas de consultas limitadas a las sedes del usuario: sin `sedeId`, suma solo los usos de sus sedes.

#### Scenario: Uso de promociones sin sede
- **WHEN** un usuario con PRECIOS:VER asignado solo a "NORTE" pide el uso de promociones sin `sedeId`, y hubo usos en "NORTE" y en "CENTRO"
- **THEN** solo ve los usos de "NORTE"
