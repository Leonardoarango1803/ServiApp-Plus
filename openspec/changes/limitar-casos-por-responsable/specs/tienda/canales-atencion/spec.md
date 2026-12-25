## MODIFIED Requirements

### Requirement: Módulo y permisos de la mesa de ayuda
El sistema SHALL ofrecer el módulo contratable `MESA_AYUDA`, que depende de `VENTAS` y se incluye en los planes PRUEBA y PRO. Sus permisos son:
- `MESA_AYUDA:CONFIGURAR`: canales, horario, respuestas rápidas, etiquetas, categorías y SLA;
- `MESA_AYUDA:ATENDER`: bandeja, respuestas y tickets;
- `MESA_AYUDA:SUPERVISAR`: todas las conversaciones y tickets, reasignación de conversaciones y métricas.

Con el módulo inactivo, sus rutas MUST responder 403 y sus canales MUST dejar de recibir.

#### Scenario: Sin el módulo
- **WHEN** una empresa sin el módulo `MESA_AYUDA` consulta su bandeja de conversaciones
- **THEN** el sistema responde 403

#### Scenario: Módulo desactivado con un canal conectado
- **WHEN** la empresa desactiva `MESA_AYUDA` y llega un mensaje a su webhook de WhatsApp
- **THEN** el mensaje no se registra y el webhook responde 404
