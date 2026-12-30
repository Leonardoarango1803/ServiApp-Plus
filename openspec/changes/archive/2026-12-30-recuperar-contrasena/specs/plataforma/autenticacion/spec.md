# Delta: plataforma/autenticacion

## ADDED Requirements

### Requirement: Recuperación de la contraseña por correo
Cualquier persona SHALL poder pedir un enlace para restablecer su contraseña con `POST /api/v1/auth/recuperacion` y su correo. Si hay una cuenta activa con ese correo, el sistema SHALL enviarle un enlace de un solo uso que vence en 1 hora por defecto (configurable). La respuesta MUST ser el mismo 202 exista o no la cuenta. Pedir el enlace MUST NOT cambiar la contraseña ni cerrar sesiones. Sin correo saliente configurado, MUST responder 422 `CORREO_NO_CONFIGURADO` para cualquier correo.

#### Scenario: Contraseña olvidada
- **WHEN** una usuaria pide el enlace, lo abre a los 20 minutos y envía una contraseña nueva
- **THEN** inicia sesión con la contraseña nueva y la anterior ya no sirve

#### Scenario: Correo sin cuenta
- **WHEN** alguien pide el enlace con un correo que no tiene cuenta
- **THEN** recibe la misma respuesta 202 que con un correo registrado y no se envía ningún correo

#### Scenario: Enlace vencido
- **WHEN** la usuaria abre el enlace 2 horas después de pedirlo, con el plazo por defecto
- **THEN** el sistema responde 410 `ENLACE_NO_VIGENTE` y su contraseña anterior sigue sirviendo

#### Scenario: Pedido hecho por otra persona
- **WHEN** alguien pide el enlace con el correo de una usuaria que tiene una sesión abierta
- **THEN** su sesión y su contraseña siguen iguales

#### Scenario: Primer acceso vencido
- **WHEN** una administradora cuya clave temporal venció pide el enlace, lo abre y crea su contraseña
- **THEN** inicia sesión con esa contraseña y su acceso figura como `CREADO`

### Requirement: Límite de enlaces de recuperación
El sistema SHALL enviar como máximo 3 enlaces de recuperación por cuenta en una hora (configurable), sin importar quién los pida. En la ruta pública, un pedido que supera el máximo MUST responder el mismo 202 y no enviar nada. Un enlace que no se pudo enviar MUST NOT contar para el máximo ni anular los anteriores. Un enlace enviado MUST anular los de recuperación anteriores de la cuenta y MUST NOT anular su primer acceso pendiente. La ruta SHALL respetar el límite de solicitudes por IP.

#### Scenario: Cuarto pedido en una hora
- **WHEN** alguien pide 4 enlaces para la misma cuenta en una hora
- **THEN** los 4 pedidos responden 202, se envían 3 correos y solo sirve el último enlace enviado

#### Scenario: El correo falla
- **WHEN** una usuaria tiene un enlace sin usar, pide otro y el envío falla
- **THEN** su enlace anterior sigue sirviendo y el pedido fallido no cuenta para el máximo

#### Scenario: Pedido con un primer acceso pendiente
- **WHEN** alguien pide la recuperación con el correo de una administradora que tiene un enlace de primer acceso sin usar
- **THEN** los dos enlaces sirven hasta que ella use uno, y entonces el otro deja de servir

### Requirement: Efectos de restablecer la contraseña
Al restablecer una contraseña con un enlace, el sistema SHALL cerrar todas las sesiones de la cuenta y, si es de un operador, sus accesos de soporte abiertos, quitar su bloqueo por intentos fallidos, dejar su correo verificado, anular sus demás enlaces y enviar a ese correo un aviso del cambio. Un fallo del aviso MUST NOT deshacer el cambio.

#### Scenario: Sesiones abiertas en otros equipos
- **WHEN** una usuaria con sesión abierta en dos equipos restablece su contraseña
- **THEN** ninguna de esas sesiones puede renovarse y recibe un correo que avisa del cambio

#### Scenario: Operador con un acceso de soporte abierto
- **WHEN** un operador SOPORTE con un acceso abierto a una empresa restablece su contraseña
- **THEN** ese acceso deja de servir y la empresa ve que se cerró

#### Scenario: Cuenta bloqueada por intentos
- **WHEN** una cuenta bloqueada por intentos fallidos restablece su contraseña
- **THEN** puede iniciar sesión de inmediato con la contraseña nueva

#### Scenario: Cuenta del registro público
- **WHEN** una cuenta creada en el formulario público, sin verificar, restablece su contraseña
- **THEN** su correo queda verificado y el equipo puede registrarle otra empresa
