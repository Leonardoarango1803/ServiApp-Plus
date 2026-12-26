## ADDED Requirements

### Requirement: Ventas de otra sede en la ficha del contacto
Las últimas ventas y el saldo por cobrar del cliente vinculado SHALL mostrar solo los de las sedes del usuario.

#### Scenario: Cliente que compra en dos tiendas
- **WHEN** el cliente tiene ventas en CENTRO y NORTE, y un usuario de NORTE abre la ficha del contacto
- **THEN** ve solo las últimas ventas de NORTE y lo que el cliente debe en NORTE
