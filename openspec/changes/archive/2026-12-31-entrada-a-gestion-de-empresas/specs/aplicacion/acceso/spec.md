# aplicacion/acceso Specification Delta

## ADDED Requirements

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

## MODIFIED Requirements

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
