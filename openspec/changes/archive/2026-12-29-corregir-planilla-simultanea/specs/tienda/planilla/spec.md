## ADDED Requirements

### Requirement: Un pago se anula una sola vez
Un pago de planilla SHALL anularse una sola vez, aunque se pida a la vez desde dos lugares. La segunda anulación MUST responder 409 sin registrar otra reversión en la caja ni en el fondo y sin cambiar el periodo.

#### Scenario: Dos anulaciones a la vez en la caja
- **WHEN** dos personas anulan a la vez el mismo pago de 179.00 hecho desde la caja
- **THEN** una recibe 200 y la otra 409, y la caja registra una sola reversión de 179.00

#### Scenario: Dos anulaciones a la vez en el fondo
- **WHEN** dos personas anulan a la vez el mismo pago de 500.00 hecho desde el fondo
- **THEN** una recibe 200 y la otra 409, y el saldo del fondo sube 500.00 una sola vez

### Requirement: Clave de idempotencia exacta en los pagos
Un pago de planilla SHALL tomarse por repetido solo si su clave de idempotencia es idéntica a la usada y pide lo mismo: el mismo origen y los periodos que se pagaron con ella. La misma clave con otros periodos u otro origen MUST responder 409 sin pagar nada. Una clave de más de 100 caracteres MUST responder 400. Un pago en el que todos los netos son 0.00 no mueve dinero y no guarda su clave.

#### Scenario: Claves parecidas
- **WHEN** se pagó un periodo con la clave "abc:def" y luego se paga otro con la clave "abc"
- **THEN** el segundo pago se registra y mueve su dinero

#### Scenario: Misma clave con otro periodo
- **WHEN** se paga el periodo de Showy con la clave que ya pagó el de Brígida
- **THEN** el sistema responde 409 CONFLICTO y el periodo de Showy sigue sin pagar

#### Scenario: Lote con un neto en cero
- **WHEN** se reenvía con la misma clave un pago de dos periodos, uno de ellos con neto 0.00
- **THEN** el sistema devuelve el pago ya registrado, sin mover dinero otra vez

#### Scenario: Mismo envío a la vez
- **WHEN** el mismo pago llega dos veces a la vez con la misma clave
- **THEN** los dos envíos reciben el mismo pago y el dinero sale una sola vez

### Requirement: Operaciones de planilla a la vez
Generar la planilla de una sede, proponer su asistencia y pagar varios periodos SHALL poder hacerse a la vez sobre los mismos empleados sin que la base de datos cancele ninguna por esperarse entre sí. Si una necesita lo que usa la otra, MUST esperar a que termine.

#### Scenario: Planilla y asistencia de la misma sede
- **WHEN** una persona genera la planilla de una sede mientras otra propone la asistencia de esa sede, con dos empleados del mismo nombre
- **THEN** las dos operaciones terminan bien, una después de la otra si hace falta

#### Scenario: Dos pagos con los mismos empleados
- **WHEN** se pagan a la vez dos grupos de periodos distintos de los mismos dos empleados, pedidos en orden contrario
- **THEN** los dos pagos se registran completos

#### Scenario: Dos pagos de varias sedes desde el fondo
- **WHEN** se pagan a la vez desde el fondo dos grupos de periodos de las mismas sedes, pedidos en orden contrario
- **THEN** los dos pagos se registran completos y cada fondo baja lo que le toca
