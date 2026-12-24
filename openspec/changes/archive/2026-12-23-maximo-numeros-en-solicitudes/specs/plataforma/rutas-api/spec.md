## ADDED Requirements

### Requirement: Valor máximo de los decimales en las solicitudes
Todo número decimal que llegue en el cuerpo JSON, en un parámetro de consulta o de ruta, en un parámetro `DECIMAL`, en el CSV de ingreso masivo o en un filtro de reporte SHALL tener un valor absoluto menor que 10 000 000 000. Un número fuera de ese tope MUST rechazarse con 400 `VALIDACION` que nombre el campo, antes de ejecutar la operación. Los servicios MAY fijar máximos menores para sus campos.

#### Scenario: Precio enorme dentro del límite de dígitos
- **WHEN** un usuario registra una venta con el precio de una línea igual a `1E+20`
- **THEN** el sistema responde 400 `VALIDACION` con `errores[0].campo` igual a `lineas[0].precio`
- **AND** no registra la venta

#### Scenario: Monto en el borde
- **WHEN** un usuario registra un gasto con el monto `9999999999.99`
- **THEN** el tope común lo acepta y aplica las validaciones de negocio de siempre

#### Scenario: Monto negativo enorme
- **WHEN** un usuario registra un ajuste con la cantidad `-1E+12`
- **THEN** el sistema responde 400 `VALIDACION` en el campo de la cantidad

#### Scenario: Parámetro de configuración
- **WHEN** un administrador guarda un parámetro `DECIMAL` con el valor `1E+15`
- **THEN** el sistema responde 400 `VALIDACION` en el campo `valor`

### Requirement: Número que no cabe en su columna
Si al guardar un valor numérico la base lo rechaza porque no cabe en su columna, la API SHALL responder 400 `VALIDACION` con un mensaje general, sin nombre de campo, en vez de 409 `CONFLICTO`. Las demás violaciones de integridad MUST seguir respondiendo 409 `CONFLICTO`.

#### Scenario: Total calculado demasiado grande
- **WHEN** un usuario registra una compra a crédito de 9 000 000 000 unidades a un costo unitario de 9 000 000 000, valores que el tope común admite, y el total calculado no cabe en su columna
- **THEN** el sistema responde 400 `VALIDACION` y no registra la compra

#### Scenario: Registro duplicado
- **WHEN** dos solicitudes crean a la vez un registro con el mismo código único
- **THEN** la que pierde sigue recibiendo 409 `CONFLICTO`
