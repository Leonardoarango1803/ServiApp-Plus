## ADDED Requirements

### Requirement: Tope de celdas de la matriz de stock
Antes de armar la matriz de stock de un modelo, el sistema SHALL calcular su número de celdas: los valores usados del primer atributo, por los del segundo, por los del tercero, sin desborde. Si pasa de 5000, MUST responder 422 `MATRIZ_DEMASIADO_GRANDE` con la cantidad de celdas, sin armar la matriz.

#### Scenario: Matriz demasiado grande
- **WHEN** se consulta la matriz de un modelo cuyas variantes usan 20 tallas, 20 colores y 20 valores de un tercer atributo
- **THEN** el sistema responde 422 `MATRIZ_DEMASIADO_GRANDE` con 8000 celdas

#### Scenario: Matriz dentro del tope
- **WHEN** se consulta la matriz del "Polo básico", con 3 tallas y 2 colores
- **THEN** la matriz se arma como hoy
