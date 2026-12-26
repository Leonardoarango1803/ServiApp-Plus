## ADDED Requirements

### Requirement: Datos del cliente en una sola línea
El nombre, la dirección y la referencia del pedido web SHALL ser texto de una sola línea. Un salto de línea, una tabulación u otro carácter de control MUST responder 400 en su campo.

#### Scenario: Nombre con salto de línea
- **WHEN** un visitante registra un pedido con el nombre "Rosa\nPedido pagado"
- **THEN** el sistema responde 400 en `nombre` y no crea el pedido
