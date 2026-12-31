# Delta: aplicacion/acceso

## ADDED Requirements

### Requirement: Aceptar una invitación
Al abrir el enlace de una invitación, la aplicación SHALL mostrar a qué empresa entra la persona y con qué rol antes de que acepte. Si no tiene cuenta, o el correo de su cuenta nunca se verificó, SHALL pedirle crear su contraseña y avisar que reemplaza a la anterior, si la había, y cierra sus sesiones. MUST NOT dejar cambiar el correo. Aceptar MUST NOT abrir una sesión. MUST quitar el token de la dirección antes de llamar al sistema y MUST NOT guardarlo en el navegador.

#### Scenario: Persona sin cuenta
- **WHEN** Brenda abre su invitación, crea su contraseña y acepta
- **THEN** ve que ya es parte de Mercado Don Julio, inicia sesión con esa contraseña y llega al inicio

#### Scenario: Persona con cuenta
- **WHEN** abre la invitación alguien que ya usa ServiApp Plus en otra empresa con su correo verificado
- **THEN** solo acepta, sigue con su contraseña y al entrar puede elegir la empresa nueva

#### Scenario: Dos invitaciones abiertas a la vez
- **WHEN** Brenda, sin cuenta, abre dos invitaciones, acepta una creando su contraseña y después acepta la otra escribiendo una distinta
- **THEN** la segunda le dice que entre con la contraseña que ya tenía, porque la distinta no se guardó

#### Scenario: Invitación que ya no sirve
- **WHEN** abre una invitación vencida, usada o cancelada
- **THEN** ve que ya no sirve y que pida otra a quien la invitó, sin saber cuál de las tres fue

#### Scenario: Cancelada mientras la lee
- **WHEN** quien administra cancela la invitación después de que Brenda abrió la página y antes de que acepte
- **THEN** al aceptar ve que ya no sirve

#### Scenario: Corte al aceptar
- **WHEN** se corta la conexión justo al aceptar
- **THEN** al recuperarla puede repetir si la invitación sigue vigente, o se le dice que pruebe a iniciar sesión si ya no

#### Scenario: Otra sesión abierta
- **WHEN** acepta en un navegador donde Luis tiene su sesión abierta
- **THEN** la sesión de Luis sigue, y la página ofrece cerrarla para entrar o seguir en ella
