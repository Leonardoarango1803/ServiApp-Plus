## ADDED Requirements

### Requirement: Tope diario por fuente del registro público
El registro público SHALL limitar los registros de las últimas 24 horas desde una misma IP y para un mismo correo de administrador con el parámetro global `REGISTROS_PUBLICOS_POR_FUENTE_DIA` (por defecto 3). La IP MUST contar por su prefijo /64 si es IPv6. El correo MUST contar sin distinguir mayúsculas. Este tope MUST comprobarse antes del tope global y respetarse con registros en paralelo.

#### Scenario: Misma IP en el tope
- **WHEN** `REGISTROS_PUBLICOS_POR_FUENTE_DIA` es 3, ya hubo 3 registros públicos desde la IP 203.0.113.7 en las últimas 24 horas y llega otro desde esa IP con otro correo y un captcha válido
- **THEN** el sistema responde 429 `DEMASIADOS_REGISTROS` con `Retry-After` y no crea nada

#### Scenario: Mismo correo desde otra IP
- **WHEN** ya hubo 3 registros públicos para el correo `dueno@tienda.test` y llega otro para `Dueno@Tienda.test` desde otra IP
- **THEN** el sistema responde 429 `DEMASIADOS_REGISTROS` y no crea nada

#### Scenario: Otra fuente sigue registrando
- **WHEN** la IP 203.0.113.7 alcanzó su tope y llega un registro desde la IP 198.51.100.2 con otro correo, sin que se haya alcanzado el tope global
- **THEN** el sistema crea la empresa

#### Scenario: IPv6 de la misma red /64
- **WHEN** ya hubo 3 registros desde 2001:db8:1:2::10 y llega otro desde 2001:db8:1:2::99
- **THEN** el sistema responde 429 `DEMASIADOS_REGISTROS`

#### Scenario: Registros en paralelo de una misma fuente
- **WHEN** a una IP le falta 1 registro para su tope y llegan 5 registros válidos a la vez desde esa IP
- **THEN** se crea exactamente 1 empresa y los otros 4 reciben 429 `DEMASIADOS_REGISTROS`

### Requirement: Huellas de la fuente de un registro público
Una empresa registrada desde el formulario público SHALL guardar solo la huella SHA-256 de la clave de la IP y del correo normalizado, nunca la IP ni el correo en claro para este fin. Las huellas de registros de más de 24 horas MUST borrarse en el siguiente registro público. Las empresas que registra un operador MUST quedar sin huellas y no contar para este tope.

#### Scenario: Huellas antiguas
- **WHEN** una empresa se registró por el formulario público hace más de 24 horas y llega un nuevo registro público
- **THEN** las huellas de esa empresa quedan vacías

#### Scenario: Registro desde la plataforma
- **WHEN** la IP del operador alcanzó el tope por fuente y el operador registra una empresa desde la plataforma
- **THEN** la empresa se crea sin huellas y no cuenta para el tope por fuente
