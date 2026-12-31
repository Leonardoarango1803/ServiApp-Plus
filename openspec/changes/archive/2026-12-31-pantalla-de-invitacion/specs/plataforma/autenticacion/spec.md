# Delta: plataforma/autenticacion

## ADDED Requirements

### Requirement: Ver una invitación antes de aceptarla
Con el enlace de una invitación vigente, el sistema SHALL decir sin iniciar sesión la empresa, el nombre que escribió quien invitó, el correo, los roles, hasta cuándo sirve y si hace falta crear una contraseña. Verla MUST NOT gastarla ni cambiar nada. Una invitación vencida, usada, reemplazada, cancelada o desconocida SHALL responder 410 `INVITACION_NO_VIGENTE`, igual que al aceptarla. La ruta SHALL compartir el límite de solicitudes por IP de las rutas de autenticación.

#### Scenario: Persona sin cuenta
- **WHEN** Brenda, que no tiene cuenta, consulta la invitación de Mercado Don Julio como Cajero
- **THEN** recibe la empresa, su nombre, su correo, el rol Cajero, el vencimiento y que debe crear una contraseña

#### Scenario: Persona con cuenta verificada
- **WHEN** consulta la invitación alguien con una cuenta verificada, que se llama distinto de como escribió quien invitó
- **THEN** recibe que no hace falta contraseña y el nombre que escribió quien invitó, no el de su cuenta

#### Scenario: Consultar y después aceptar
- **WHEN** consulta la invitación dos veces y luego la acepta
- **THEN** las dos consultas responden lo mismo y la invitación queda aceptada

#### Scenario: Invitación que no sirve
- **WHEN** consulta una invitación vencida, otra cancelada y otra que no existe
- **THEN** las tres responden 410 `INVITACION_NO_VIGENTE` sin ningún dato de la empresa

### Requirement: Hora de vencimiento en los correos
Los correos de invitación, primer acceso y recuperación SHALL decir hasta cuándo sirve el enlace en la hora de Lima, con el día de la semana, el día y el mes escritos.

#### Scenario: Invitación que vence de noche
- **WHEN** una invitación vence el 26 de diciembre a las 23:20 UTC
- **THEN** el correo dice "sábado 26 de diciembre a las 6:20 p. m."
