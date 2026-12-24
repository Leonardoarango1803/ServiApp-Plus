# Spec Delta

## MODIFIED Requirements

### Requirement: Planes
La plataforma SHALL permitir definir planes con código, nombre, precio mensual, precio anual opcional, duración, si es plan de prueba, los módulos incluidos y límites cuantitativos (usuarios, almacenes, productos y sedes).

#### Scenario: Plan con límites
- **WHEN** se define el plan "Básico" con INVENTARIO, VENTAS y un límite de 3 usuarios
- **THEN** el plan queda disponible para asignarse con esos módulos y límites

### Requirement: Límites del plan
El sistema SHALL impedir crear recursos que excedan los límites de las condiciones del período vigente de la empresa, para los recursos `USUARIOS`, `ALMACENES`, `PRODUCTOS` y `SEDES`. Un límite ausente SHALL significar sin límite. Bajar un límite MUST NOT eliminar ni desactivar recursos existentes: solo SHALL impedir crear nuevos mientras la empresa esté en o sobre el límite.

#### Scenario: Límite de usuarios alcanzado
- **WHEN** una empresa con límite de 3 usuarios intenta crear el cuarto
- **THEN** el sistema rechaza la creación indicando el límite del plan

#### Scenario: Límite de sedes
- **WHEN** una empresa con límite de 1 sede intenta crear una segunda sede
- **THEN** el sistema responde 422 LIMITE_PLAN con el recurso SEDES y el máximo 1

#### Scenario: Límite bajado por debajo del uso
- **WHEN** una empresa con 5 productos renueva a un período cuyo límite de productos es 3
- **THEN** conserva sus 5 productos y no puede crear otro hasta quedar por debajo del límite

## ADDED Requirements

### Requirement: Edición de planes
Un operador ADMIN SHALL poder editar el nombre, los precios, los módulos y los límites de un plan. La edición MUST NOT cambiar las condiciones del período vigente de las empresas que lo tienen: las nuevas condiciones SHALL aplicarse a cada empresa al empezar su siguiente período o al asignarle el plan.

#### Scenario: Editar el precio de un plan
- **WHEN** un ADMIN sube el precio mensual de BASICO de 49.90 a 59.90 y una empresa con BASICO tiene su período vigente hasta el 2027-04-30
- **THEN** la empresa conserva el precio de 49.90 en su período vigente y el pago que renueva desde el 2027-05-01 espera 59.90

#### Scenario: Agregar un módulo a un plan
- **WHEN** un ADMIN agrega COMPRAS al plan BASICO
- **THEN** las empresas con BASICO reciben COMPRAS al empezar su siguiente período y las nuevas asignaciones de BASICO lo incluyen de inmediato

### Requirement: Desactivación de planes
Un operador ADMIN SHALL poder desactivar y reactivar un plan. Un plan desactivado MUST NOT poder asignarse ni pagarse por empresas que no lo tienen; las que ya lo tienen SHALL poder renovarlo. MUST quedar siempre un plan de prueba activo para el registro público.

#### Scenario: Plan desactivado
- **WHEN** un ADMIN desactiva el plan BASICO y un operador intenta asignarlo a una empresa con PRO
- **THEN** el sistema responde un error de validación en `plan`, mientras que una empresa que ya tiene BASICO puede renovarlo

#### Scenario: Último plan de prueba
- **WHEN** un ADMIN intenta desactivar el único plan de prueba activo
- **THEN** el sistema responde 409 indicando que el registro necesita un plan de prueba
