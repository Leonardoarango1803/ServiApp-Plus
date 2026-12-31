# aplicacion/acceso Specification

## Purpose
Permite entrar a la aplicación web, crear o recuperar la contraseña, elegir la empresa, mantener la sesión sin exponerla y salir de verdad, también con varias pestañas.

## Requirements

### Requirement: Entrar a la aplicación
La aplicación SHALL permitir entrar con correo y contraseña. Si falla, MUST mostrar el mismo mensaje sea cual sea la causa y conservar el correo escrito. Después de cinco fallos seguidos SHALL sugerir esperar 15 minutos o crear otra contraseña.

#### Scenario: Entrada correcta
- **WHEN** Ana, que pertenece a una sola empresa, escribe bien su correo y su contraseña
- **THEN** llega al inicio de su empresa

#### Scenario: Contraseña equivocada
- **WHEN** escribe mal su contraseña
- **THEN** ve "El correo o la contraseña no son correctos", su correo sigue escrito y puede intentar otra vez

#### Scenario: Demasiados intentos
- **WHEN** el sistema responde 429
- **THEN** la pantalla pide esperar un momento y no borra lo escrito

### Requirement: Elegir empresa
Quien pertenece a varias empresas, o a una y además al equipo de ServiApp Plus, SHALL elegir a dónde entrar, y SHALL poder cambiar después sin volver a escribir su contraseña. Cada empresa SHALL mostrarse con su nombre comercial y su logo o, si no los tiene, con su razón social y sus iniciales. Si dos comparten el nombre, SHALL verse también la razón social. La lista SHALL poder usarse aunque no se consiga la marca de alguna. Una empresa que todavía se prepara MUST NOT poder elegirse. Quien no es del equipo y todavía no puede entrar a ninguna SHALL ver qué puede hacer y poder revisar otra vez sin volver a escribir su contraseña.

#### Scenario: Dos empresas
- **WHEN** Ana pertenece a dos empresas y entra
- **THEN** ve las dos, elige una y llega a su inicio

#### Scenario: Empresa en preparación
- **WHEN** una de sus empresas todavía se está preparando
- **THEN** la ve con ese aviso y no puede elegirla

#### Scenario: Sin empresa
- **WHEN** una persona sin acceso a ninguna empresa entra
- **THEN** la pantalla le dice que, si su tienda es nueva, se está preparando, y que si trabaja en una pida acceso a quien administra

#### Scenario: Tienda recién registrada
- **WHEN** Ana entra mientras se prepara su única empresa y toca "Ver si ya está lista" cuando termina
- **THEN** llega al inicio de su empresa

#### Scenario: Nombre comercial y logo
- **WHEN** Ana elige entre "INVERSIONES DON JULIO SAC", con nombre comercial y logo, y "Boutique Alma", sin ellos
- **THEN** ve el logo y "Mercado Don Julio" en la primera, y las iniciales y "Boutique Alma" en la segunda

#### Scenario: Dos empresas con el mismo nombre comercial
- **WHEN** dos de sus empresas se llaman "Mercado Don Julio"
- **THEN** debajo de cada una ve su razón social

#### Scenario: Marca que no llega
- **WHEN** no se consigue la marca de una de sus empresas
- **THEN** la ve con su razón social y puede elegirla igual

#### Scenario: Cambiar de empresa
- **WHEN** abre "Tu cuenta" para cambiar de empresa
- **THEN** ve los mismos nombres y logos

### Requirement: Mantener la sesión
La aplicación SHALL mantener la sesión al recargar y renovarla sola antes de que venza. MUST NOT guardar tokens donde un script pueda leerlos después de recargar. Si la sesión termina, SHALL volver a la entrada diciendo por qué, y al entrar otra vez SHALL regresar a la pantalla donde estaba.

#### Scenario: Recargar la página
- **WHEN** Ana recarga la página en el inicio
- **THEN** sigue dentro, sin escribir su contraseña

#### Scenario: Dos pestañas
- **WHEN** tiene dos pestañas abiertas y a las dos les toca renovar
- **THEN** las dos siguen funcionando

#### Scenario: Cambio de empresa en otra pestaña
- **WHEN** cambia de empresa en una pestaña y vuelve a la otra
- **THEN** la otra pasa a la nueva empresa antes de enviar nada

#### Scenario: Acceso retirado
- **WHEN** quien administra desactiva a Ana mientras trabaja
- **THEN** su siguiente acción la lleva a la entrada con el aviso de que su sesión terminó

### Requirement: Salir
Salir SHALL cerrar la sesión en el sistema y en todas las pestañas, y MUST NOT dejar datos de la empresa a la vista al usar el botón de retroceder.

#### Scenario: Salir con dos pestañas
- **WHEN** Ana sale desde una de sus dos pestañas
- **THEN** las dos muestran la entrada y retroceder no muestra datos de la empresa

### Requirement: Pedir un enlace para recuperar la contraseña
La entrada SHALL ofrecer "Olvidé mi contraseña". La persona escribe su correo y la pantalla MUST mostrar el mismo aviso tenga o no una cuenta. Pedir otro enlace SHALL estar disponible a los 60 segundos.

#### Scenario: Contraseña olvidada
- **WHEN** Ana toca "Olvidé mi contraseña", escribe su correo y envía
- **THEN** ve que, si ese correo tiene una cuenta, recibirá un enlace que vence en 1 hora

#### Scenario: Correo sin cuenta
- **WHEN** alguien pide el enlace con un correo que no tiene cuenta
- **THEN** ve exactamente lo mismo que Ana

#### Scenario: Pedir otro muy pronto
- **WHEN** pasaron 20 segundos desde el pedido
- **THEN** el botón para pedir otro dice cuánto falta y no se puede tocar

#### Scenario: Sin correo saliente
- **WHEN** la plataforma no tiene correo saliente configurado
- **THEN** la pantalla dice que por ahora no se pueden enviar enlaces y que escriba a ServiApp Plus

### Requirement: Crear la contraseña desde un enlace
Al abrir el enlace del correo, la aplicación SHALL permitir crear la contraseña, sea del primer acceso o de una recuperación. MUST quitar el token de la dirección antes de llamar al sistema y MUST NOT guardarlo en el navegador. Al terminar SHALL volver a la entrada con un aviso, sin abrir una sesión.

#### Scenario: Enlace vigente
- **WHEN** Ana abre su enlace, escribe dos veces una contraseña de 10 caracteres y guarda
- **THEN** vuelve a la entrada con el aviso "Contraseña guardada" y entra con ella

#### Scenario: Enlace que ya no sirve
- **WHEN** guarda con un enlace vencido, usado o reemplazado
- **THEN** ve que el enlace ya no sirve y un botón para pedir otro

#### Scenario: Contraseñas que no valen
- **WHEN** escribe una de 5 caracteres, o dos que no son iguales
- **THEN** la pantalla lo dice junto al campo y no envía nada

#### Scenario: Token fuera de la vista
- **WHEN** termina de abrirse la página del enlace
- **THEN** la dirección y el historial del navegador ya no tienen el token

#### Scenario: Página recargada
- **WHEN** recarga la página antes de guardar
- **THEN** la pantalla le pide abrir otra vez el enlace de su correo

#### Scenario: Otra persona trabajando en ese navegador
- **WHEN** abre su enlace donde Luis tiene su sesión abierta
- **THEN** la página avisa que esa sesión se cerrará, y se cierra solo después de guardar la contraseña

#### Scenario: Corte al guardar
- **WHEN** se corta la conexión mientras guarda
- **THEN** la pantalla le pide probar primero la contraseña nueva y, si hay otra sesión abierta, le ofrece cerrarla para hacerlo

### Requirement: Primer ingreso con una clave temporal
Si una persona entra con una clave temporal vigente, la aplicación SHALL pedirle su propia contraseña antes de mostrar nada más, y al guardarla SHALL entrar sin pedirle los datos otra vez. MUST NOT guardar la clave temporal en el navegador.

#### Scenario: Clave temporal vigente
- **WHEN** Ana entra con la clave que le dictó el equipo y crea su contraseña
- **THEN** llega al inicio de su empresa, o ve que se está preparando

#### Scenario: Misma clave
- **WHEN** elige como contraseña la misma clave temporal
- **THEN** la pantalla le pide una distinta

#### Scenario: Clave temporal vencida
- **WHEN** entra con una clave temporal vencida
- **THEN** ve que venció y puede pedir un enlace a su correo desde ahí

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

### Requirement: Entrar a Gestión de empresas
Quien es del equipo de ServiApp Plus SHALL poder entrar a Gestión de empresas con su misma cuenta, y pasar de ahí a sus empresas y al revés sin volver a escribir su contraseña. El menú SHALL mostrar solo las secciones de su rol. Quien no es del equipo MUST ver esa dirección como una página que no existe. Pasar a Gestión de empresas MUST NOT cambiar la empresa en las otras pestañas.

#### Scenario: Solo del equipo
- **WHEN** Luis, del equipo y sin empresas, inicia sesión
- **THEN** llega a Gestión de empresas

#### Scenario: Del equipo y con su tienda
- **WHEN** Ana, del equipo y con una tienda, inicia sesión
- **THEN** elige entre Gestión de empresas y su tienda, y desde "Tu cuenta" puede pasar de una a otra

#### Scenario: Menú de Ventas
- **WHEN** entra una persona del equipo con rol Ventas
- **THEN** ve Hoy, Empresas, Pagos y Planes, y no ve Ajustes ni Respaldos

#### Scenario: Sección de otro rol
- **WHEN** esa persona escribe la dirección de Ajustes
- **THEN** ve que no tiene acceso y un botón para volver al inicio de Gestión de empresas

#### Scenario: Persona que no es del equipo
- **WHEN** Brenda, cajera de una tienda, escribe la dirección de Gestión de empresas
- **THEN** ve que la página no existe

#### Scenario: Cambio de empresa en otra pestaña
- **WHEN** Ana tiene una pestaña en Gestión de empresas y en otra cambia de empresa
- **THEN** la primera sigue en Gestión de empresas

#### Scenario: Retirada del equipo
- **WHEN** un administrador desactiva a Luis en el equipo mientras trabaja
- **THEN** su siguiente solicitud al sistema lo lleva a la entrada con el aviso de que su sesión terminó
