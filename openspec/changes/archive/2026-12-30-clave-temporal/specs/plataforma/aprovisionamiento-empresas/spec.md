# Delta: plataforma/aprovisionamiento-empresas

## ADDED Requirements

### Requirement: Acceso del administrador en el registro desde la plataforma
Al registrar una empresa desde la plataforma con un correo de administrador sin cuenta, el operador SHALL elegir la entrega del primer acceso: `CORREO` (por defecto), que envía un enlace, o `PANTALLA`, que devuelve una clave temporal en la respuesta. El operador MUST NOT fijar la clave: si la solicitud trae una, el sistema la ignora. El registro público SHALL seguir recibiendo la clave que elige la persona.

#### Scenario: Empresa nueva con administrador nuevo
- **WHEN** un operador VENTAS registra una empresa con entrega `PANTALLA` y el administrador "ana@ejemplo.pe", que no tiene cuenta
- **THEN** la empresa queda PENDIENTE y la respuesta incluye la clave temporal de Ana y su vencimiento

#### Scenario: Entrega por correo
- **WHEN** un operador VENTAS registra una empresa sin indicar la entrega y el administrador no tiene cuenta
- **THEN** el administrador recibe el enlace en su correo y la respuesta indica que se envió, sin la clave ni el enlace

#### Scenario: Plataforma sin correo
- **WHEN** se pide la entrega `CORREO` y la plataforma no tiene correo saliente configurado
- **THEN** el sistema responde 422 `CORREO_NO_CONFIGURADO` y no crea la empresa ni la cuenta

#### Scenario: Correo que no se pudo enviar
- **WHEN** el servidor de correo falla al enviar el enlace
- **THEN** la empresa queda registrada, la respuesta indica que el correo no se envió y un ADMIN puede generar otro acceso

#### Scenario: Clave enviada por el operador
- **WHEN** la solicitud del operador incluye una clave para el administrador y la entrega `PANTALLA`
- **THEN** el sistema la ignora, genera una clave temporal y la clave enviada no sirve para entrar

#### Scenario: Registro público sin cambios
- **WHEN** una persona registra su empresa desde el formulario público con su contraseña
- **THEN** entra con esa contraseña, sin clave temporal

### Requirement: Administrador que ya tiene cuenta
Si el correo del administrador ya tiene una cuenta activa, con el correo verificado o creada por la plataforma, el registro desde la plataforma SHALL dejarla como administradora sin pedir ni generar una clave. Si es una cuenta del registro público sin verificar, MUST responder 409 `CORREO_NO_VERIFICADO`; si está desactivada, 409 `CUENTA_INACTIVA`. En esos dos casos no se crea nada.

#### Scenario: Segunda empresa del mismo cliente
- **WHEN** un operador registra otra empresa para una administradora que el equipo registró antes y que ya creó su contraseña
- **THEN** la empresa se registra sin clave temporal en la respuesta y ella ve ambas empresas al entrar con su contraseña

#### Scenario: Cuenta del registro público sin verificar
- **WHEN** un operador registra una empresa con el correo de una cuenta creada en el formulario público que nunca verificó su correo
- **THEN** el sistema responde 409 `CORREO_NO_VERIFICADO` y no crea la empresa

#### Scenario: Segunda empresa con la clave todavía pendiente
- **WHEN** un operador registra otra empresa para una administradora que aún no creó su contraseña
- **THEN** la empresa se registra, la respuesta no trae otra clave y la clave temporal anterior sigue sirviendo hasta su vencimiento
