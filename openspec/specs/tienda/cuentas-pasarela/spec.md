# tienda/cuentas-pasarela Specification

## Purpose
Permite que el negocio conecte su propia cuenta de una pasarela de pago, sin exponer sus credenciales, para cobrar en línea en su tienda web.

## Requirements

### Requirement: Conexión de la cuenta de pasarela
Un usuario con `PAGOS_EN_LINEA:CONFIGURAR` SHALL conectar una cuenta de una pasarela activa con el modelo `CUENTA_PROPIA`. Indica el modo (`PRUEBA` o `PRODUCCION`), las credenciales que pide la pasarela y los medios que habilita, entre los que la pasarela soporta. La empresa MUST tener a lo sumo una cuenta activa por modo.

#### Scenario: Conectar una cuenta de prueba
- **WHEN** se conecta la pasarela `SIMULADA` en modo `PRUEBA` con sus credenciales y el medio TARJETA
- **THEN** la cuenta queda conectada e inactiva hasta verificarla

### Requirement: Credenciales protegidas
Las credenciales de la cuenta SHALL guardarse cifradas y MUST NOT devolverse en ninguna respuesta, registro ni exportación. Las consultas solo muestran los últimos 4 caracteres de cada credencial. Reemplazar una credencial MUST exigir el valor completo.

#### Scenario: Consulta de la cuenta
- **WHEN** se consulta una cuenta conectada con la clave secreta "sk_test_abcd1234"
- **THEN** la respuesta muestra solo "••••1234"

### Requirement: Verificación y activación
Antes de activar una cuenta, el sistema SHALL verificar sus credenciales con la pasarela. Si fallan, MUST responder 422 `CREDENCIALES_INVALIDAS` con el mensaje de la pasarela. Una cuenta de modo `PRODUCCION` MUST pasar antes por una verificación exitosa en `PRUEBA` de la misma pasarela. La tienda usa la cuenta activa de producción o, si no hay, la de prueba, e indica en la página pública cuando cobra en modo de prueba.

#### Scenario: Credenciales rechazadas
- **WHEN** se intenta activar una cuenta cuyas credenciales la pasarela rechaza
- **THEN** el sistema responde 422 `CREDENCIALES_INVALIDAS` y la cuenta sigue inactiva

#### Scenario: Tienda en modo de prueba
- **WHEN** la única cuenta activa es de modo `PRUEBA`
- **THEN** la tienda pública indica que los pagos son de prueba

### Requirement: Desconexión de la cuenta
Un usuario con `PAGOS_EN_LINEA:CONFIGURAR` SHALL desactivar o eliminar la cuenta. Desactivarla MUST impedir cobros nuevos y conservar los cobros en curso y sus notificaciones. Eliminarla MUST borrar las credenciales y está prohibido con cobros sin estado final (409 `COBROS_EN_CURSO`).

#### Scenario: Eliminar con cobros en curso
- **WHEN** se elimina una cuenta que tiene un cobro pendiente
- **THEN** el sistema responde 409 `COBROS_EN_CURSO`
