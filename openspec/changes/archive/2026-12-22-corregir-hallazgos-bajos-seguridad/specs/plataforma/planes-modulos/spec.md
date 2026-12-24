## MODIFIED Requirements

### Requirement: Límites del plan
El sistema SHALL impedir crear recursos que excedan los límites de las condiciones del período vigente de la empresa, para los recursos `USUARIOS`, `ALMACENES`, `PRODUCTOS` y `SEDES`. Un límite ausente SHALL significar sin límite. Bajar un límite MUST NOT eliminar ni desactivar recursos existentes: solo SHALL impedir crear nuevos mientras la empresa esté en o sobre el límite. El límite MUST cumplirse también con solicitudes en paralelo.

#### Scenario: Límite de usuarios alcanzado
- **WHEN** una empresa con límite de 3 usuarios intenta crear el cuarto
- **THEN** el sistema rechaza la creación indicando el límite del plan

#### Scenario: Límite de sedes
- **WHEN** una empresa con límite de 1 sede intenta crear una segunda sede
- **THEN** el sistema responde 422 LIMITE_PLAN con el recurso SEDES y el máximo 1

#### Scenario: Límite bajado por debajo del uso
- **WHEN** una empresa con 5 productos renueva a un período cuyo límite de productos es 3
- **THEN** conserva sus 5 productos y no puede crear otro hasta quedar por debajo del límite

#### Scenario: Creaciones en paralelo
- **WHEN** una empresa con límite de 3 sedes y 2 sedes activas envía a la vez 5 solicitudes para crear una sede
- **THEN** solo una se crea, las otras 4 responden 422 LIMITE_PLAN y la empresa queda con 3 sedes activas

#### Scenario: Invitaciones en paralelo
- **WHEN** una empresa con límite de 3 usuarios y 2 usuarios activos envía a la vez 4 invitaciones a correos distintos
- **THEN** solo una invitación se crea y las otras 3 responden el error de límite del plan
