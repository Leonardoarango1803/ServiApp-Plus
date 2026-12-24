# Spec Delta

## ADDED Requirements

### Requirement: Escenarios de campaña
La simulación de una campaña SHALL guardarse como escenario de tipo `CAMPANA` vinculado a la campaña. La comparación con lo real de un escenario de campaña MUST mostrar estimado, real y desviación por promoción, por canal y en total, con las mismas reglas que la comparación de una promoción.

#### Scenario: Campaña contra su simulación
- **WHEN** el escenario de la campaña estimó 100 unidades y, ya finalizada, se vendieron 120
- **THEN** la comparación muestra desviación +20 % en total y el detalle por canal
