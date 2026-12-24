## MODIFIED Requirements

### Requirement: Parámetros protegidos
La plataforma SHALL poder marcar parámetros globales como no sobrescribibles; una empresa MUST NOT poder definir su propio valor para ellos. Si una empresa o una sede ya tenía un valor propio de un parámetro que pasa a protegido, el sistema MUST usar el valor global y no el propio.

#### Scenario: Intento de sobrescribir UIT
- **WHEN** una empresa intenta definir su propio valor del parámetro protegido UIT
- **THEN** el sistema rechaza el cambio

#### Scenario: Valor propio anterior a la protección
- **WHEN** una empresa había fijado `TIENDA_WEB_CONSULTAS_MINUTO` en 100000 y el parámetro pasa a protegido con valor global 120
- **THEN** la tienda web de esa empresa aplica 120 consultas por minuto

## ADDED Requirements

### Requirement: Límites de abuso de la plataforma protegidos
Los límites públicos de la tienda web y del chat web, el límite de imágenes por minuto y `CAPTCHA_OBLIGATORIO` SHALL ser parámetros globales protegidos. Solo un operador ADMIN SHALL poder cambiarlos, y su valor MUST aplicarse a todas las empresas por igual.

#### Scenario: Empresa intenta levantar el límite de seguimientos
- **WHEN** el administrador de una empresa intenta fijar `TIENDA_WEB_SEGUIMIENTO_HORA` en 10000
- **THEN** el sistema responde 422 `PARAMETRO_PROTEGIDO` y el límite sigue en el valor global

#### Scenario: Empresa intenta apagar el captcha
- **WHEN** el administrador de una empresa intenta fijar `CAPTCHA_OBLIGATORIO` en falso
- **THEN** el sistema responde 422 `PARAMETRO_PROTEGIDO`

#### Scenario: Empresa intenta crear un límite del chat
- **WHEN** el administrador de una empresa intenta crear un parámetro propio con el código `TIENDA_WEB_CHAT_MENSAJES_MINUTO`
- **THEN** el sistema responde conflicto porque el parámetro ya existe como global

### Requirement: Parámetros de sede limitados a las sedes del usuario
Consultar un parámetro indicando una sede MUST exigir que el usuario tenga acceso a esa sede, y responder 403 `SEDE_NO_PERMITIDA` si no lo tiene. El historial de un parámetro SHALL mostrar los cambios globales, los de la empresa y solo los de las sedes a las que el usuario tiene acceso.

#### Scenario: Consulta de una sede ajena
- **WHEN** un usuario con acceso solo a la sede CENTRO consulta un parámetro con el `sedeId` de la sede NORTE
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA`

#### Scenario: Historial con cambios de varias sedes
- **WHEN** un parámetro tiene cambios de empresa, de la sede CENTRO y de la sede NORTE, y lo consulta un usuario con acceso solo a CENTRO
- **THEN** el historial muestra los cambios de empresa y de CENTRO, y no los de NORTE

#### Scenario: Usuario con acceso a todas las sedes
- **WHEN** el administrador de la empresa consulta el mismo historial
- **THEN** el historial muestra todos los cambios
