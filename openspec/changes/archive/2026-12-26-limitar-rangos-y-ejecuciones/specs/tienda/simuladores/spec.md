## ADDED Requirements

### Requirement: Días máximos de lo simulado
El simulador SHALL simular promociones y campañas de hasta 366 días. Una promoción o campaña más larga MUST responder 400 antes de armar las cifras por día, en `promocion.hasta` o en `campanaId`.

#### Scenario: Promoción de tres años
- **WHEN** un usuario simula una promoción del 2027-01-01 al 2029-12-31
- **THEN** el sistema responde 400 en `promocion.hasta` sin calcular nada

#### Scenario: Promoción de un año
- **WHEN** un usuario simula una promoción de 366 días
- **THEN** el sistema la simula como hoy

### Requirement: Promociones pasadas que se aprenden
Al estimar el aumento con el historial, el simulador SHALL aprender solo de las promociones pasadas que empezaron en los últimos 366 días. Una promoción que empezó antes MUST quedar fuera del aprendizaje, sin recorrer sus días ni cargar sus ventas.

#### Scenario: Promoción desde el año 1
- **WHEN** hay una promoción pasada del 0001-01-01 a hace 11 días y un usuario simula con la estimación por historial
- **THEN** el simulador no la usa: el aumento sale del valor manual y la respuesta llega sin recorrer esos días

#### Scenario: Promoción de hace 20 días
- **WHEN** hay una promoción pasada que empezó hace 20 días
- **THEN** el simulador aprende de ella como hoy
