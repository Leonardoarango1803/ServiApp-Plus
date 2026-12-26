## ADDED Requirements

### Requirement: Pedidos solo de las sedes del usuario
Un usuario sin acceso a todas las sedes SHALL ver y cambiar solo los pedidos y las líneas de faltantes de sus sedes, incluidos el mensaje, el resumen y la trazabilidad. Leer uno de otra sede MUST responder 404; cambiarlo MUST responder 403 `SEDE_NO_PERMITIDA` sin guardar nada y sin revelar su estado.

#### Scenario: Pedido de otra sede
- **WHEN** un usuario de NORTE pide el mensaje de un pedido de CENTRO y luego marca una de sus líneas
- **THEN** recibe 404 y 403, y la línea sigue PENDIENTE

#### Scenario: Pedido ya cerrado de otra sede
- **WHEN** un usuario de NORTE intenta cerrar un pedido CERRADO de CENTRO
- **THEN** recibe 403, no el aviso de que ya está cerrado
