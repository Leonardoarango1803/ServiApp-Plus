## ADDED Requirements

### Requirement: Captcha en el registro público
El registro público de empresas SHALL exigir un token de captcha de Cloudflare Turnstile, verificado en el servidor antes de crear nada. Sin token, con uno inválido o ya usado, MUST responder 400 `CAPTCHA_INVALIDO`. Si el verificador no responde, 503 `CAPTCHA_NO_DISPONIBLE`. Si falta la clave del captcha, 503 `CAPTCHA_NO_CONFIGURADO`, salvo que el parámetro global `CAPTCHA_OBLIGATORIO` sea falso. La clave pública SHALL poder consultarse sin autenticación.

#### Scenario: Registro sin captcha
- **WHEN** se envía un registro válido sin token de captcha
- **THEN** el sistema responde 400 `CAPTCHA_INVALIDO` y no crea la cuenta, la empresa ni el trabajo de aprovisionamiento

#### Scenario: Verificador caído
- **WHEN** el servicio de Turnstile no responde al verificar el token de un registro
- **THEN** el sistema responde 503 `CAPTCHA_NO_DISPONIBLE` y no crea nada

#### Scenario: Entorno de desarrollo sin captcha
- **WHEN** la plataforma no tiene la clave de Turnstile, `CAPTCHA_OBLIGATORIO` es falso y se envía un registro válido sin token
- **THEN** el registro se acepta y la empresa queda PENDIENTE

#### Scenario: Clave pública para el formulario
- **WHEN** un visitante sin sesión consulta la configuración del registro
- **THEN** recibe la clave pública de Turnstile, o un valor vacío si no está configurada

### Requirement: Tope diario de registros públicos
El registro público SHALL respetar un tope global de empresas registradas por esa vía en las últimas 24 horas, configurable con el parámetro global `REGISTROS_PUBLICOS_POR_DIA` (por defecto 50). Al alcanzarlo, MUST responder 429 `DEMASIADOS_REGISTROS` con `Retry-After` y no crear nada. El tope MUST respetarse con registros en paralelo. Las empresas que registran los operadores desde la plataforma no exigen captcha ni cuentan para el tope.

#### Scenario: Tope diario alcanzado
- **WHEN** `REGISTROS_PUBLICOS_POR_DIA` es 50, ya hubo 50 registros públicos en las últimas 24 horas y llega otro con un captcha válido
- **THEN** el sistema responde 429 `DEMASIADOS_REGISTROS` con `Retry-After` y no crea nada

#### Scenario: Registros en paralelo cerca del tope
- **WHEN** faltan 2 registros para el tope y llegan 10 registros válidos a la vez
- **THEN** se crean exactamente 2 empresas y los otros 8 reciben 429 `DEMASIADOS_REGISTROS`

#### Scenario: Registro desde la plataforma
- **WHEN** el tope diario está alcanzado y un operador VENTAS registra una empresa desde la plataforma
- **THEN** la empresa se crea sin captcha y no cuenta para el tope
