## ADDED Requirements

### Requirement: Porcentaje máximo de un cambio de precios en lote
En un cambio de precios en lote con modo PORCENTAJE, el porcentaje SHALL ser distinto de 0, mayor que −100 y de hasta 1000. Un porcentaje mayor MUST rechazarse con 400 `VALIDACION` en el campo `porcentaje`, sin simular ni aplicar nada.

#### Scenario: Porcentaje exagerado
- **WHEN** un usuario simula un cambio de precios en lote con porcentaje 5000
- **THEN** el sistema responde 400 `VALIDACION` en el campo `porcentaje`

#### Scenario: Porcentaje en el borde
- **WHEN** un usuario simula un cambio de precios en lote con porcentaje 1000
- **THEN** la simulación muestra cada precio multiplicado por 11, con el redondeo de la empresa
