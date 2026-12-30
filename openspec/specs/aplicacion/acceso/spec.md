# aplicacion/acceso Specification

## Purpose
Permite entrar a la aplicación web, elegir la empresa, mantener la sesión sin exponerla y salir de verdad, también con varias pestañas.

## Requirements

### Requirement: Entrar a la aplicación
La aplicación SHALL permitir entrar con correo y contraseña. Si falla, MUST mostrar el mismo mensaje sea cual sea la causa y conservar el correo escrito. Después de cinco fallos seguidos SHALL sugerir esperar 15 minutos.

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
Quien pertenece a varias empresas SHALL elegir una antes de entrar, y SHALL poder cambiarla después sin volver a escribir su contraseña. Una empresa que todavía se prepara MUST NOT poder elegirse. Quien no pertenece a ninguna SHALL ver qué puede hacer.

#### Scenario: Dos empresas
- **WHEN** Ana pertenece a dos empresas y entra
- **THEN** ve las dos, elige una y llega a su inicio

#### Scenario: Empresa en preparación
- **WHEN** una de sus empresas todavía se está preparando
- **THEN** la ve con ese aviso y no puede elegirla

#### Scenario: Sin empresa
- **WHEN** una persona sin acceso a ninguna empresa entra
- **THEN** la pantalla le dice que pida acceso a quien administra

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
