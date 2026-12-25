## ADDED Requirements

### Requirement: Avisos con responsable
Un aviso SHALL poder llevar un responsable. En ese caso, MUST verlo solo esa persona y quien tiene el permiso de supervisar su fuente. La bandeja, sus totales, el contador y los resúmenes MUST seguir esta regla. Descartar un aviso que el usuario no puede ver MUST responder 404. Un aviso sin responsable sigue solo los permisos de su fuente.

#### Scenario: Contador de no leídos
- **WHEN** el único aviso pendiente es de un ticket de Carmen y Luis consulta su contador
- **THEN** el contador de Luis es 0 y el de Carmen es 1

#### Scenario: Descartar el aviso de otra persona
- **WHEN** Luis descarta por su id el aviso de un ticket de Carmen
- **THEN** el sistema responde 404 y Carmen lo sigue viendo

#### Scenario: Cambio de responsable
- **WHEN** Carmen pasa su ticket vencido a Luis
- **THEN** el aviso deja de verse en la bandeja de Carmen y aparece en la de Luis

## MODIFIED Requirements

### Requirement: Avisos por sede
Un aviso SHALL llevar la sede de su origen, si la tiene. Además de los permisos de su fuente, un usuario SHALL ver los avisos de sus sedes, y los avisos sin sede (de toda la empresa) solo si tiene acceso a todas las sedes. Los avisos de tickets de atención siguen los permisos de la mesa de ayuda y su responsable, no la sede, porque es de toda la empresa. La bandeja, sus totales y los resúmenes MUST seguir esta regla.

#### Scenario: Cobros de otra sede
- **WHEN** un cajero de "MIRAFLORES" con VENTAS:COBRAR abre su bandeja y hay cuentas por cobrar vencidas en "CENTRO" y en "MIRAFLORES"
- **THEN** ve solo las de "MIRAFLORES"

#### Scenario: Tributos de la empresa
- **WHEN** un usuario con NOTIFICACIONES:TRIBUTOS pero sin acceso a todas las sedes abre su bandeja
- **THEN** no ve los avisos de tributos, que son de toda la empresa, y el administrador sí los ve

#### Scenario: Agente de la mesa de ayuda
- **WHEN** un agente con MESA_AYUDA:ATENDER asignado solo a "MIRAFLORES" tiene un ticket vencido
- **THEN** ve el aviso del ticket aunque no tenga acceso a todas las sedes

#### Scenario: Resumen del supervisor
- **WHEN** se envía el resumen diario a un supervisor de "CENTRO"
- **THEN** el resumen incluye solo los avisos de "CENTRO"
