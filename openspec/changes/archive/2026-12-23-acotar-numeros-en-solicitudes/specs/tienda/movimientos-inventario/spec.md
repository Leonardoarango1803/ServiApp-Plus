## ADDED Requirements

### Requirement: Números acotados en el ingreso masivo por archivo
La cantidad y el costo de cada línea del archivo de ingreso masivo SHALL respetar el límite común de los números: hasta 30 dígitos significativos, escala entre −30 y 30 y hasta 100 caracteres. Una línea con un número fuera del límite MUST reportarse como error de esa línea, con su número y el campo, y el ingreso no se confirma.

#### Scenario: Cantidad con exponente enorme
- **WHEN** se carga un CSV cuya línea 2 tiene la cantidad `1E+999999999`
- **THEN** el sistema responde en menos de un segundo con el error de la línea 2 en `cantidad` y no confirma el ingreso

#### Scenario: Costo con exponente negativo enorme
- **WHEN** se carga un CSV cuya línea 3 tiene el costo `1E-999999999`
- **THEN** el sistema devuelve el error de la línea 3 y no confirma el ingreso
