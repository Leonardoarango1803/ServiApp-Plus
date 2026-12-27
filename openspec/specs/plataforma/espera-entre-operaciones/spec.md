# plataforma/espera-entre-operaciones Specification

## Purpose
Evita que una operación detenida frene a todos los que trabajan en la misma empresa: cada una espera a las demás un tiempo limitado y avisa cuando conviene volver a intentarlo.

## Requirements

### Requirement: Tiempo máximo de espera entre operaciones
Una operación de una empresa que espera datos ocupados por otra SHALL esperar como máximo el tiempo configurado, 10 segundos por defecto. Al cumplirse MUST deshacerse por completo y responder 409 `OPERACION_OCUPADA`, con un mensaje que invite a volver a intentarlo. La misma respuesta SHALL darse cuando la base cancela una de dos operaciones que se esperan entre sí.

#### Scenario: Cobro con la cuenta ocupada
- **WHEN** un cobro espera más de 10 segundos una cuenta de dinero que usa otra operación
- **THEN** responde 409 `OPERACION_OCUPADA` y no queda registrado ningún cobro

#### Scenario: Reintento con la misma clave
- **WHEN** se repite ese cobro con la misma Idempotency-Key cuando la cuenta ya está libre
- **THEN** se registra una sola vez

#### Scenario: El resto de la empresa sigue trabajando
- **WHEN** cinco operaciones esperan la misma cuenta y otra persona de la empresa consulta los productos
- **THEN** la consulta responde sin que la cuenta tenga que liberarse

### Requirement: Empresa sin conexiones libres
Si no hay una conexión libre a la base de la empresa dentro del tiempo de espera, la solicitud SHALL responder 503 `EMPRESA_OCUPADA`, con un mensaje que invite a volver a intentarlo, y MUST NOT mostrar detalles internos.

#### Scenario: Todas las conexiones ocupadas
- **WHEN** todas las conexiones de la empresa siguen ocupadas al cumplirse la espera
- **THEN** la solicitud responde 503 `EMPRESA_OCUPADA`
