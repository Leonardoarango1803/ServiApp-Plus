## ADDED Requirements

### Requirement: Días máximos de lo simulado
El simulador SHALL simular promociones y campañas de hasta 366 días. Una promoción o campaña más larga MUST responder 400 antes de armar las cifras por día, en `promocion.hasta` o en `campanaId`.

#### Scenario: Promoción de tres años
- **WHEN** un usuario simula una promoción del 2027-01-01 al 2029-12-31
- **THEN** el sistema responde 400 en `promocion.hasta` sin calcular nada

#### Scenario: Promoción de un año
- **WHEN** un usuario simula una promoción de 366 días
- **THEN** el sistema la simula como hoy
