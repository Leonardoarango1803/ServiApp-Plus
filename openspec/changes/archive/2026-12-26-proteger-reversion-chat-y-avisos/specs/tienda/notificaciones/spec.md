## ADDED Requirements

### Requirement: Parámetros de plantilla limpios en los avisos
Antes de enviar un aviso por plantilla de WhatsApp, cada parámetro SHALL limpiarse: los saltos de línea, las tabulaciones y los caracteres de control pasan a espacio, y los espacios seguidos se juntan en uno.

#### Scenario: Nombre guardado con salto de línea
- **WHEN** se avisa a la tienda de un pedido cuyo cliente quedó guardado como "Rosa\n\nQuispe"
- **THEN** la plantilla se envía con el parámetro "Rosa Quispe"
