# Delta: aplicacion/acceso

## MODIFIED Requirements

### Requirement: Elegir empresa
Quien pertenece a varias empresas SHALL elegir una antes de entrar, y SHALL poder cambiarla después sin volver a escribir su contraseña. Cada empresa SHALL mostrarse con su nombre comercial y su logo o, si no los tiene, con su razón social y sus iniciales. Si dos comparten el nombre, SHALL verse también la razón social. La lista SHALL poder usarse aunque no se consiga la marca de alguna. Una empresa que todavía se prepara MUST NOT poder elegirse. Quien todavía no puede entrar a ninguna SHALL ver qué puede hacer y poder revisar otra vez sin volver a escribir su contraseña.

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
