# Delta: plataforma/marca-empresas

## ADDED Requirements

### Requirement: Marca de las empresas de una persona
Una persona con sesión SHALL poder consultar el nombre y el logo de cada empresa en la que está activa, aunque no haya elegido ninguna. Con un plan pagado, el nombre SHALL ser el comercial o, si falta, la razón social. Con un plan de prueba SHALL ser la razón social, sin logo. Una empresa ajena, inexistente, con la invitación sin aceptar o en la que fue desactivada MUST responder el mismo 404. Un acceso de soporte MUST responder 404. Si la base de la empresa no está disponible, SHALL responder 409 sin afectar a las demás. La consulta MUST NOT gastar el límite por IP de las rutas de autenticación.

#### Scenario: Antes de elegir empresa
- **WHEN** Ana, que pertenece a dos empresas con plan pagado y todavía no elige, consulta la marca de cada una
- **THEN** recibe el nombre comercial y el logo de cada una

#### Scenario: Plan de prueba
- **WHEN** consulta la marca de una empresa suya con plan de prueba que tenía nombre comercial y logo
- **THEN** recibe la razón social, sin logo, y pedir la imagen responde 404

#### Scenario: Empresa ajena
- **WHEN** Ana consulta la marca de una empresa a la que no pertenece, de otra que no existe y de otra que la invitó y aún no acepta
- **THEN** las tres responden el mismo 404

#### Scenario: Le quitan el acceso
- **WHEN** a Ana la desactivan en una empresa y consulta su marca con la sesión que ya tenía
- **THEN** responde 404

#### Scenario: Una base que no está disponible
- **WHEN** una de sus dos empresas está en mantenimiento
- **THEN** esa responde 409 y la otra entrega su marca

## MODIFIED Requirements

### Requirement: Logo de la empresa
Un usuario autenticado SHALL poder descargar el logo de su empresa con `GET /api/v1/marca/logo`, con su tipo real, `nosniff` y caché privada. Si la empresa no tiene logo o su plan es de prueba, MUST responder 404. Un usuario MUST NOT poder obtener el logo de una empresa a la que no pertenece.

#### Scenario: Descargar el logo
- **WHEN** un usuario de una empresa con plan pagado y logo PNG pide el logo
- **THEN** recibe la imagen con tipo `image/png` y la cabecera `X-Content-Type-Options: nosniff`

#### Scenario: Logo en plan de prueba
- **WHEN** una empresa que ya tenía logo vuelve al plan PRUEBA y un usuario pide el logo
- **THEN** el sistema responde 404

#### Scenario: Empresas separadas
- **WHEN** la empresa A tiene logo, la empresa B no, y un usuario de B pide el logo
- **THEN** el sistema responde 404
