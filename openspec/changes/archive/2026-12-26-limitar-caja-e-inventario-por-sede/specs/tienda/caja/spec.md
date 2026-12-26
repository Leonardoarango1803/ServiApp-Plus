# tienda/caja (delta)

## ADDED Requirements

### Requirement: Cajas y sesiones de otra sede
Consultar una sesión de caja de una sede sin acceso para el usuario MUST responder 404, igual que una inexistente, aunque tenga CAJA:SUPERVISAR o sea su titular. Editar una caja, abrirla, registrar movimientos, separar dinero o cerrar una sesión de esa sede MUST responder 403 `SEDE_NO_PERMITIDA`, sin guardar nada y sin informar el estado de la caja o de la sesión.

#### Scenario: Supervisor de otra sede
- **WHEN** un supervisor con acceso solo a "NORTE" consulta una sesión de "CENTRO"
- **THEN** el sistema responde 404

#### Scenario: Cierre ajeno
- **WHEN** ese supervisor intenta cerrar esa sesión
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y la sesión sigue abierta

#### Scenario: Caja de otra sede
- **WHEN** un usuario con CAJA:CONFIGURAR y acceso solo a "NORTE" desactiva una caja de "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y la caja sigue activa

### Requirement: Cuentas y empleados de otra sede en la caja
Un depósito desde la caja a una cuenta de una sede sin acceso para el usuario, o un pago o adelanto a un empleado de esa sede, MUST responder 403 `SEDE_NO_PERMITIDA`, sin sacar dinero de la caja. Una cuenta de toda la empresa SHALL aceptarse.

#### Scenario: Depósito a otra sede
- **WHEN** un cajero de "NORTE" deposita S/ 100 en la cuenta de "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y no cambian la caja ni la cuenta

#### Scenario: Cuenta de la empresa
- **WHEN** ese cajero deposita S/ 100 en una cuenta sin sede
- **THEN** el depósito se registra

#### Scenario: Adelanto a otra sede
- **WHEN** ese cajero entrega un adelanto a un empleado de "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y no se crea el cargo

### Requirement: Configuración de caja de toda la empresa
Cambiar la configuración de caja sin indicar sede, también desde los parámetros generales, MUST exigir acceso a todas las sedes. Sin él, el sistema MUST responder 403 `SEDE_NO_PERMITIDA` y no cambiar nada. Configurar una sede con acceso SHALL seguir permitido.

#### Scenario: Configuración general
- **WHEN** un usuario con CAJA:CONFIGURAR y acceso solo a "NORTE" cambia el modo de caja sin indicar sede
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA`

#### Scenario: Su propia sede
- **WHEN** ese usuario cambia el modo de caja de "NORTE"
- **THEN** el cambio se guarda
