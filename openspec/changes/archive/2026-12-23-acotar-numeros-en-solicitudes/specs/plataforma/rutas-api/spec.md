## ADDED Requirements

### Requirement: Números decimales acotados en las solicitudes
Todo número decimal que llegue en el cuerpo JSON o en un parámetro de consulta o de ruta SHALL tener como máximo 30 dígitos significativos, una escala entre −30 y 30 y un texto de hasta 100 caracteres, en cualquier ruta y en cualquier nivel del cuerpo. Un número fuera de ese límite MUST rechazarse con 400 `VALIDACION` que nombre el campo, antes de ejecutar la operación, y sin incluir el valor recibido ni detalles del intérprete.

#### Scenario: Exponente positivo enorme en un monto
- **WHEN** un usuario registra una venta con el precio de una línea escrito como `1E+999999999`
- **THEN** el sistema responde en menos de un segundo 400 `VALIDACION` con `errores[0].campo` igual a `lineas[0].precio`
- **AND** no registra la venta

#### Scenario: Exponente negativo enorme
- **WHEN** un usuario registra un gasto con el monto `1E-999999999`
- **THEN** el sistema responde 400 `VALIDACION` en el campo `monto` sin registrar el gasto

#### Scenario: Número escrito como texto
- **WHEN** un cliente envía `"monto": "1E+999999999"` donde se espera un decimal
- **THEN** el sistema responde 400 `VALIDACION` en el campo `monto`, igual que si llegara como número

#### Scenario: Demasiados dígitos
- **WHEN** un cliente envía un monto de 31 dígitos significativos
- **THEN** el sistema responde 400 `VALIDACION` en ese campo

#### Scenario: Números válidos con otra notación
- **WHEN** un cliente envía `1E+3` como cantidad y `12.50` como precio
- **THEN** el sistema los acepta como 1000 y 12.50, y aplica las validaciones de negocio de siempre

#### Scenario: Parámetro de consulta decimal
- **WHEN** una ruta recibe un parámetro de consulta decimal con el valor `1E+999999999`
- **THEN** el sistema responde 400 `VALIDACION` y nombra el parámetro
