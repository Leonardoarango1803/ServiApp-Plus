## ADDED Requirements

### Requirement: Sede de trabajo
La aplicación SHALL trabajar en la sede por defecto de la persona. Con acceso a más de una, MUST permitir elegirla y recordarla en ese navegador. Todo lo que se consulta o registra MUST ir a la sede que se ve en la pantalla.

#### Scenario: Una sola sede
- **WHEN** entra una persona con una sola sede
- **THEN** no ve un selector

#### Scenario: Cambiar de sede
- **WHEN** la administradora cambia de Centro a Norte en Ventas
- **THEN** ve las ventas de Norte, y al volver a entrar sigue en Norte

#### Scenario: Cambiar con una venta a medias
- **WHEN** cambia de sede con productos en la venta
- **THEN** la aplicación pide confirmar, y al volver a la primera sede la venta sigue ahí

#### Scenario: Ya no tiene esa sede
- **WHEN** le quitan el acceso a la sede que el navegador recordaba
- **THEN** la aplicación vuelve a su sede por defecto
