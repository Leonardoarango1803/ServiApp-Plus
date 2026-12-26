## ADDED Requirements

### Requirement: Cuentas solo de las sedes del usuario
Un usuario sin acceso a todas las sedes SHALL ver y operar solo las cuentas de sus sedes y las que no tienen sede, con sus movimientos, liquidaciones y medios de pago. Leer una cuenta de otra sede MUST responder 404; editarla, activarla, ajustarla, mover su dinero, anular sus movimientos o confirmar sus liquidaciones MUST responder 403 `SEDE_NO_PERMITIDA` sin guardar nada. Un traslado, un retiro, la cuenta de abono de una tarjeta y un medio de pago MUST NOT usar la cuenta de una sede sin acceso para el usuario.

#### Scenario: Movimientos de la cuenta de otra sede
- **WHEN** un usuario de NORTE pide los movimientos de "Banco Centro"
- **THEN** el sistema responde 404

#### Scenario: Traslado desde la cuenta de otra sede
- **WHEN** un usuario de NORTE traslada 100.00 de "Banco Centro" a "Banco Norte"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y los dos saldos no cambian

#### Scenario: Cuenta de toda la empresa
- **WHEN** un usuario de NORTE registra un egreso manual en una cuenta sin sede
- **THEN** el sistema lo registra

### Requirement: Configuración de cuentas de toda la empresa
Crear, editar, activar o desactivar una cuenta sin sede, quitarle o ponerle la sede a una cuenta, y asociar un medio de pago para toda la empresa SHALL exigir acceso a todas las sedes. Sin él MUST responder 403 `SEDE_NO_PERMITIDA` sin guardar nada. Desactivar una cuenta con un medio de pago asociado para toda la empresa, o para una sede sin acceso para el usuario, MUST responder lo mismo. Un medio de pago que va a la cuenta de una sede sin acceso para el usuario MUST mostrarse sin el nombre de la cuenta.

#### Scenario: Desactivar la cuenta que recibe los cobros de todos
- **WHEN** Yape de toda la empresa va a "Banco Norte" y un usuario de NORTE desactiva esa cuenta
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA`, la cuenta sigue activa y Yape sigue asociado

#### Scenario: Medio de pago de toda la empresa
- **WHEN** un usuario de NORTE asocia Yape a "Interbank Norte" sin indicar sede
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y los cobros de las otras sedes siguen yendo a su cuenta
