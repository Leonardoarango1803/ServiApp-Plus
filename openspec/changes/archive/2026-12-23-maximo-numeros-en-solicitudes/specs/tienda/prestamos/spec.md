## ADDED Requirements

### Requirement: Tasa máxima de un préstamo
La tasa de un préstamo CUOTA_FIJA, sea TEA o TEM, SHALL estar entre 0 y 1000 por ciento. Una tasa mayor MUST rechazarse con 400 `VALIDACION` en el campo `tasa`, tanto al registrar como al simular.

#### Scenario: Tasa fuera de rango
- **WHEN** un usuario simula un préstamo CUOTA_FIJA con una TEA de 2000
- **THEN** el sistema responde 400 `VALIDACION` en el campo `tasa`

#### Scenario: Tasa alta aceptada
- **WHEN** un usuario simula un préstamo CUOTA_FIJA con una TEM de 1000
- **THEN** el sistema muestra el cronograma
