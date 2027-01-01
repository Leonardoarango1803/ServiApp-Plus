# aplicacion/marco Specification

## Purpose
Da a todas las pantallas la misma cabecera, menú y avisos, según los módulos y permisos de cada persona, en escritorio y celular.

## Requirements

### Requirement: Menú según módulos y permisos
El menú SHALL mostrar solo los módulos contratados en los que la persona tiene algún permiso, agrupados por áreas. Un área sin módulos MUST NOT aparecer. Un módulo que aún no tiene pantalla SHALL decirlo al abrirlo.

#### Scenario: Cajero
- **WHEN** entra una persona que solo tiene permisos de ventas y de caja
- **THEN** su menú muestra Ventas y Caja, y no muestra Finanzas ni Personal

#### Scenario: Dirección escrita a mano
- **WHEN** esa persona escribe en el navegador la dirección de Finanzas
- **THEN** ve que no tiene acceso y un botón para volver al inicio

### Requirement: Tema según la hora
La aplicación SHALL mostrar el paisaje y los colores de mañana, mediodía, atardecer o noche según la hora del equipo. MUST quitar el movimiento o la transparencia si la persona lo pidió en su equipo.

#### Scenario: De noche
- **WHEN** se abre la aplicación a las 20:00
- **THEN** usa el tema de noche

#### Scenario: Menos movimiento
- **WHEN** el equipo pide menos movimiento
- **THEN** la entrada y los cambios de pantalla no se animan

### Requirement: Avisos de error comprensibles
La aplicación SHALL explicar en palabras simples lo que falló y qué hacer, sin códigos técnicos. MUST conservar lo escrito. MUST NOT repetir por su cuenta una operación que registra algo tras perder la conexión.

#### Scenario: Sin internet
- **WHEN** se pierde la conexión al enviar un formulario
- **THEN** la pantalla lo avisa, conserva lo escrito y no lo envía otra vez hasta que la persona lo pida

#### Scenario: Operación ocupada
- **WHEN** el backend responde `OPERACION_OCUPADA` o `EMPRESA_OCUPADA`
- **THEN** la pantalla dice que otra persona está usando esos datos y ofrece intentar otra vez

#### Scenario: Error inesperado
- **WHEN** el backend responde 500
- **THEN** la pantalla muestra un mensaje general con el número de solicitud, para poder pedir ayuda

### Requirement: Uso en celular y con teclado
Todas las pantallas SHALL poder usarse desde 360 px de ancho sin desplazarse a los lados, y por completo con el teclado. El foco MUST verse, y los campos y botones MUST tener nombre para los lectores de pantalla.

#### Scenario: Celular
- **WHEN** se abre el inicio en un teléfono de 360 px de ancho
- **THEN** el menú pasa a una barra inferior y nada queda cortado

#### Scenario: Solo teclado
- **WHEN** una persona entra y abre un módulo sin usar el ratón
- **THEN** lo logra, y siempre se ve qué elemento tiene el foco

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
