# Delta: plataforma/autenticacion

## ADDED Requirements

### Requirement: Clave temporal
Una clave temporal SHALL generarla el sistema al azar, con 12 caracteres sin letras ni números que se confundan, y vencer a las 72 horas por defecto (configurable). El sistema MUST mostrarla solo en la respuesta que la crea, guardar únicamente su hash y no escribirla en el log, el historial ni la auditoría.

#### Scenario: Clave que se muestra una sola vez
- **WHEN** un operador registra una empresa, recibe la clave temporal del administrador y luego consulta la ficha y el historial de esa empresa
- **THEN** ninguna de esas consultas devuelve la clave

#### Scenario: Dos claves distintas
- **WHEN** se registran dos empresas con administradores distintos
- **THEN** cada administrador recibe una clave temporal diferente

### Requirement: Enlace para crear la contraseña
El primer acceso entregado por correo SHALL ser un enlace de un solo uso, enviado al correo de la cuenta, que vence con el mismo plazo que una clave temporal. `POST /api/v1/auth/contrasena` SHALL recibir su token y la contraseña nueva, guardarla, cerrar las sesiones de la cuenta y dejar el correo verificado, sin abrir una sesión. El sistema MUST guardar solo una huella del token y MUST NOT mostrarlo a ningún operador.

#### Scenario: Contraseña creada desde el enlace
- **WHEN** la administradora abre el enlace dentro de las 72 horas y envía una contraseña de 12 caracteres
- **THEN** su correo queda verificado e inicia sesión con esa contraseña

#### Scenario: Enlace que ya no sirve
- **WHEN** se envía el token de un enlace vencido, usado, reemplazado por otro o desconocido
- **THEN** el sistema responde 410 `ENLACE_NO_VIGENTE` y no cambia nada

#### Scenario: Contraseña corta con un enlace vigente
- **WHEN** se envía un token vigente con una contraseña de 5 caracteres
- **THEN** el sistema responde 400 indicando el campo y el enlace sigue sirviendo

### Requirement: Inicio de sesión con una clave temporal
Una clave temporal MUST NOT abrir una sesión. Con el correo y la clave temporal correctos, el inicio de sesión SHALL responder 403 `CLAVE_POR_CAMBIAR` si sigue vigente o 403 `CLAVE_TEMPORAL_VENCIDA` si ya venció, sin entregar ningún token. Con una clave equivocada, la respuesta MUST ser la misma 401 genérica de cualquier cuenta.

#### Scenario: Primer ingreso
- **WHEN** el administrador de una empresa nueva inicia sesión con su clave temporal vigente
- **THEN** el sistema responde 403 `CLAVE_POR_CAMBIAR` y no entrega tokens

#### Scenario: Clave temporal vencida
- **WHEN** el administrador inicia sesión con su clave temporal 73 horas después de generada, con el plazo por defecto
- **THEN** el sistema responde 403 `CLAVE_TEMPORAL_VENCIDA` y no entrega tokens

#### Scenario: Clave equivocada en una cuenta pendiente
- **WHEN** alguien inicia sesión con una clave equivocada en una cuenta que todavía tiene clave temporal
- **THEN** el sistema responde 401 con el mensaje "Credenciales inválidas", sin revelar que la cuenta está pendiente

### Requirement: Contraseña propia en el primer ingreso
Una persona con una clave temporal vigente SHALL poder crear su contraseña con `POST /api/v1/auth/clave-inicial`, enviando su correo, la clave temporal y la contraseña nueva, y recibir la misma sesión que en un inicio de sesión. La contraseña nueva MUST tener al menos 8 caracteres, no pasar de 72 bytes y ser distinta de la temporal. Desde ese momento la clave temporal MUST NOT servir.

#### Scenario: Contraseña creada
- **WHEN** el administrador envía su clave temporal vigente y una contraseña nueva de 12 caracteres
- **THEN** recibe un token de acceso, un token de renovación y sus empresas, y desde entonces inicia sesión con su contraseña

#### Scenario: Clave temporal ya usada
- **WHEN** después de crear su contraseña, alguien vuelve a enviar la clave temporal
- **THEN** el sistema responde 401 con el mensaje genérico y la contraseña no cambia

#### Scenario: Contraseña no válida
- **WHEN** el administrador envía una contraseña nueva de 5 caracteres, de 80 o igual a la clave temporal
- **THEN** el sistema responde 400 indicando el campo y la clave temporal sigue sirviendo

#### Scenario: Clave temporal vencida al crear la contraseña
- **WHEN** el administrador envía una clave temporal vencida y una contraseña nueva
- **THEN** el sistema responde 403 `CLAVE_TEMPORAL_VENCIDA` y la contraseña no se crea

#### Scenario: Dos solicitudes a la vez
- **WHEN** llegan dos solicitudes simultáneas con la misma clave temporal y contraseñas distintas
- **THEN** solo una crea la contraseña y la otra responde 401

### Requirement: Protección al crear la contraseña
Los intentos fallidos en `POST /api/v1/auth/clave-inicial` MUST contar para el mismo bloqueo temporal que el inicio de sesión. Una cuenta bloqueada, un correo sin cuenta, una clave equivocada y una cuenta con contraseña propia MUST responder el mismo 401 genérico. La ruta SHALL respetar el límite de solicitudes por IP.

#### Scenario: Bloqueo compartido
- **WHEN** alguien envía 5 claves temporales equivocadas para una cuenta, con el límite configurado en 5
- **THEN** la cuenta queda bloqueada y la clave temporal correcta también responde 401 mientras dure el bloqueo

#### Scenario: Cuenta con contraseña propia
- **WHEN** alguien usa la ruta con el correo y la contraseña vigente de una cuenta que no tiene clave temporal
- **THEN** el sistema responde 401 con el mensaje genérico y la contraseña no cambia

### Requirement: Otros usos de una clave temporal
Una clave temporal MUST NOT servir para registrar una empresa desde el formulario público, que SHALL responder 409 `CLAVE_POR_CAMBIAR`. Si la persona acepta una invitación y elige su contraseña desde el enlace, la clave temporal pendiente MUST dejar de servir.

#### Scenario: Registro público con una clave temporal
- **WHEN** alguien registra una empresa desde el formulario público con el correo de una cuenta pendiente y su clave temporal
- **THEN** el sistema responde 409 `CLAVE_POR_CAMBIAR` y no crea la empresa

#### Scenario: Invitación aceptada con una clave temporal pendiente
- **WHEN** una persona con clave temporal pendiente acepta la invitación de otra empresa y elige su contraseña
- **THEN** inicia sesión con esa contraseña y la clave temporal ya no sirve
