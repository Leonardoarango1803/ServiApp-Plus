## ADDED Requirements

### Requirement: Ventas de las sedes del usuario en las simulaciones
Las simulaciones de una promoción, una campaña o un precio, y el aumento aprendido del historial, SHALL usar solo las ventas de las sedes del usuario. Simular una promoción para una sede sin acceso MUST responder 403 `SEDE_NO_PERMITIDA`.

#### Scenario: Simulación desde una tienda
- **WHEN** un producto vendió 80 unidades en CENTRO y 20 en NORTE en el período base, y un usuario de NORTE simula un precio nuevo
- **THEN** la simulación parte de 20 unidades
