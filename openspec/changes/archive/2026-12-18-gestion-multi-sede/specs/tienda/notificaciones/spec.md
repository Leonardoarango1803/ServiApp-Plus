# Spec Delta

## ADDED Requirements

### Requirement: Avisos por sede
Un aviso SHALL llevar la sede de su origen, si la tiene. Además de los permisos de su fuente, un usuario SHALL ver los avisos de sus sedes, y los avisos sin sede (de toda la empresa) solo si tiene acceso a todas las sedes. Los avisos de tickets de atención siguen solo los permisos de la mesa de ayuda, que es de toda la empresa. La bandeja, sus totales y los resúmenes MUST seguir esta regla.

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
