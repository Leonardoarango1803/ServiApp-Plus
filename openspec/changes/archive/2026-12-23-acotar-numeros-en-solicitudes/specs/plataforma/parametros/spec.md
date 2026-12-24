## ADDED Requirements

### Requirement: Valores decimales acotados
El valor de un parámetro de tipo decimal SHALL respetar el límite común de los números: hasta 30 dígitos significativos, escala entre −30 y 30 y hasta 100 caracteres. Un valor fuera del límite MUST rechazarse con un error de validación en el campo `valor`, en los parámetros de empresa, de sede y globales. Un valor guardado antes de este cambio que exceda el límite MUST fallar al leerlo sin calcular con él.

#### Scenario: Exponente enorme en un parámetro decimal
- **WHEN** un administrador guarda `1E-999999999` en un parámetro de tipo decimal
- **THEN** el sistema responde 400 `VALIDACION` en el campo `valor` y no cambia el parámetro

#### Scenario: Valor decimal normal
- **WHEN** un administrador guarda `0.18` en un parámetro de tipo decimal
- **THEN** el sistema guarda el valor y lo usa como hasta ahora
