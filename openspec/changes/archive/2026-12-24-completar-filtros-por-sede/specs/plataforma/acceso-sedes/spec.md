## ADDED Requirements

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
