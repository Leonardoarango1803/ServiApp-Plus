## ADDED Requirements

### Requirement: Números acotados en los filtros
El valor de un filtro sobre un campo decimal, de dinero o entero SHALL respetar el límite común de los números: hasta 30 dígitos significativos, escala entre −30 y 30 y hasta 100 caracteres, venga como número o como texto. Un valor fuera del límite MUST rechazarse con un error de validación en ese filtro, sin ejecutar la consulta.

#### Scenario: Monto mínimo con exponente enorme
- **WHEN** un reporte de `VENTAS_LINEAS` filtra la venta neta `MAYOR` `"1E+999999999"`
- **THEN** el sistema responde 400 `VALIDACION` en ese filtro y no ejecuta el reporte
