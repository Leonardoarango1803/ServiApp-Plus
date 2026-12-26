## ADDED Requirements

### Requirement: Parámetros de plantilla limpios en la mesa de ayuda
Antes de enviar una plantilla de WhatsApp desde la mesa de ayuda, cada parámetro SHALL limpiarse: los saltos de línea, las tabulaciones y los caracteres de control pasan a espacio, y los espacios seguidos se juntan en uno.

#### Scenario: Parámetro con tabulación
- **WHEN** un usuario envía una plantilla con el parámetro "Pedido\t123"
- **THEN** la plantilla sale con el parámetro "Pedido 123"
