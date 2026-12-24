## ADDED Requirements

### Requirement: Fuentes limitadas a las sedes del usuario
La ejecución, la vista previa y la descarga de un reporte SHALL traer solo las filas de las sedes a las que el usuario tiene acceso. Los subtotales, totales, conteo de filas y gráfico MUST calcularse sobre esas filas. La sede de una fila SHALL ser la que muestra su campo `sede`; en `KARDEX`, la del almacén. Un usuario con acceso a todas las sedes o un acceso de soporte SHALL ver todas las filas.

#### Scenario: Ventas de mi sede
- **WHEN** un usuario con acceso solo a "NORTE", con REPORTES:VER y VENTAS:VER, ejecuta un reporte de `VENTAS_LINEAS` agrupado por sede, con ventas en "CENTRO" y en "NORTE"
- **THEN** el resultado solo tiene el grupo de "NORTE" y el total es la venta de "NORTE"

#### Scenario: Acceso a todas las sedes
- **WHEN** el administrador, con CONFIGURACION:TODAS_LAS_SEDES, ejecuta el mismo reporte
- **THEN** el resultado tiene los grupos de "CENTRO" y "NORTE" y el total de la empresa

#### Scenario: Kárdex por el almacén
- **WHEN** el usuario de "NORTE" previsualiza un diseño de `KARDEX`, con ingresos en un almacén de "CENTRO" y en uno de "NORTE"
- **THEN** solo ve las filas del almacén de "NORTE"

#### Scenario: Descarga de mi sede
- **WHEN** el usuario de "NORTE" descarga en CSV un reporte de `STOCK` sin agrupar, con total en la cantidad
- **THEN** el archivo solo tiene las filas de los almacenes de "NORTE" y la fila "Total" suma solo esas filas

### Requirement: Filtro por una sede ajena
Un filtro del reporte o un filtro adicional sobre el campo `sede` SHALL sumarse al límite de sedes del usuario y MUST NOT ampliarlo. Si el filtro solo deja filas de sedes sin acceso, el reporte SHALL salir sin filas, sin responder 403: los reportes no reciben `sedeId` y el campo `sede` es un texto de la fuente.

#### Scenario: Reporte guardado de otra sede
- **WHEN** el usuario de "NORTE" ejecuta un reporte de `VENTAS` guardado por el administrador con el filtro sede `IGUAL` al nombre de "CENTRO"
- **THEN** recibe 200 con cero filas

#### Scenario: Filtro que excluye mi sede
- **WHEN** ese usuario ejecuta un reporte de `VENTAS` con el filtro adicional sede `DISTINTO` del nombre de "NORTE"
- **THEN** recibe 200 con cero filas y no ve las ventas de "CENTRO"

### Requirement: Registros de toda la empresa en las fuentes
Las filas sin sede de una fuente, como los gastos fijos de toda la empresa en `GASTOS`, SHALL ser visibles para todo usuario que pueda usar la fuente, igual que en las demás consultas por sede. Este requisito es un supuesto que confirma el dueño.

#### Scenario: Gasto de toda la empresa
- **WHEN** existen el gasto "Contador" sin sede y el gasto "Luz Centro" de "CENTRO", y el usuario de "NORTE", con FINANZAS:VER, ejecuta un reporte de `GASTOS`
- **THEN** ve las obligaciones de "Contador" y no las de "Luz Centro"

### Requirement: Sede declarada en cada fuente
Cada fuente publicada SHALL declarar la columna de sede de su vista o declararse de toda la empresa. Una fuente de toda la empresa SHALL mostrar todas sus filas a quien la pueda usar, como en el requisito anterior. Una columna de sede que no es un identificador simple MUST impedir que la aplicación arranque. La columna de sede MUST NOT aparecer como campo de la fuente.

#### Scenario: Fuentes actuales
- **WHEN** se revisan las fuentes publicadas por ventas, inventario, compras, caja y finanzas
- **THEN** todas declaran su columna de sede y ninguna es de toda la empresa

#### Scenario: Columna de sede no válida
- **WHEN** un módulo declara una fuente con la columna de sede `sede_id; drop table venta`
- **THEN** la verificación de fuentes al arrancar la rechaza

#### Scenario: Catálogo sin la columna de sede
- **WHEN** un usuario consulta el catálogo de fuentes
- **THEN** ninguna fuente muestra un campo con la columna de sede, y un reporte que usa `sedeId` como campo responde con un error de validación
