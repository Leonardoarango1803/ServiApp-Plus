# plataforma/planes-modulos Specification

## Purpose
Define qué módulos funcionales existen, cómo se agrupan en planes y cómo se decide si una empresa puede ver y usar cada módulo, combinando la contratación registrada en la base de control con el estado activo configurado en la base de cada empresa.

## Requirements

### Requirement: Catálogo de módulos
La plataforma SHALL mantener un catálogo de módulos con código único (por ejemplo INVENTARIO, ALMACENES, VENTAS, PERSONAL), nombre, descripción, módulos de los que depende y si es módulo base obligatorio.

#### Scenario: Alta de módulo con dependencia
- **WHEN** un operador registra el módulo VENTAS con dependencia de INVENTARIO
- **THEN** el catálogo guarda la dependencia y la devuelve al consultar el módulo

### Requirement: Planes
La plataforma SHALL permitir definir planes con código, nombre, precio mensual, precio anual opcional, duración, si es plan de prueba, los módulos incluidos y límites cuantitativos (usuarios, almacenes, productos y sedes).

#### Scenario: Plan con límites
- **WHEN** se define el plan "Básico" con INVENTARIO, VENTAS y un límite de 3 usuarios
- **THEN** el plan queda disponible para asignarse con esos módulos y límites

### Requirement: Contratación de módulos por empresa
La base de control SHALL registrar para cada empresa los módulos contratados, con fecha de inicio, fecha de fin opcional y origen (plan o módulo adicional). Un operador SHALL poder agregar o retirar módulos a una empresa individual además de los de su plan.

#### Scenario: Módulo adicional fuera del plan
- **WHEN** un operador agrega el módulo PERSONAL a una empresa con plan "Básico"
- **THEN** la empresa tiene contratado PERSONAL aunque su plan no lo incluya

#### Scenario: Dependencias incluidas
- **WHEN** un operador intenta contratar VENTAS para una empresa sin INVENTARIO contratado
- **THEN** el sistema rechaza la operación indicando la dependencia faltante

### Requirement: Estado de módulos en la base de la empresa
Cada base de empresa SHALL tener su registro de módulos con estado ACTIVO o INACTIVO. Al cambiar la contratación en la base de control, el sistema SHALL sincronizar ese registro: un módulo nuevo contratado se agrega como ACTIVO y uno retirado queda INACTIVO y marcado como no contratado.

#### Scenario: Sincronización al contratar
- **WHEN** se contrata el módulo ALMACENES para una empresa
- **THEN** la base de esa empresa muestra ALMACENES como ACTIVO sin intervención manual

#### Scenario: Sincronización al retirar
- **WHEN** se retira el módulo ALMACENES de la contratación de una empresa
- **THEN** la base de la empresa muestra ALMACENES como INACTIVO y sus datos se conservan

### Requirement: La empresa solo administra módulos contratados
El administrador de una empresa SHALL poder activar o desactivar módulos que estén contratados. Activar un módulo no contratado MUST rechazarse aunque se modifique el registro de módulos de la base de la empresa.

#### Scenario: Desactivar módulo contratado
- **WHEN** el administrador de la empresa desactiva el módulo PERSONAL contratado
- **THEN** el módulo queda INACTIVO y deja de aparecer en el menú de la empresa

#### Scenario: Activar módulo no contratado
- **WHEN** el registro de la base de la empresa marca ACTIVO un módulo que la base de control no tiene contratado
- **THEN** el módulo sigue sin acceso y el sistema registra la inconsistencia

### Requirement: Acceso efectivo a módulos
Una operación de un módulo SHALL permitirse solo si el módulo está contratado y vigente en la base de control, está ACTIVO en la base de la empresa y la empresa está ACTIVA. En otro caso MUST responder acceso denegado indicando el módulo.

#### Scenario: Módulo inactivo
- **WHEN** un usuario llama a una operación de VENTAS y VENTAS está INACTIVO en su empresa
- **THEN** el sistema responde acceso denegado con el código del módulo VENTAS

#### Scenario: Contratación vencida
- **WHEN** la fecha de fin del módulo contratado ya pasó
- **THEN** las operaciones de ese módulo responden acceso denegado

### Requirement: Menú de módulos disponibles
El sistema SHALL ofrecer una consulta que devuelva al usuario autenticado los módulos con acceso efectivo en su empresa, filtrados además por sus permisos.

#### Scenario: Menú filtrado
- **WHEN** una empresa tiene INVENTARIO y VENTAS con acceso efectivo y el usuario solo tiene permisos de VENTAS
- **THEN** la consulta devuelve únicamente VENTAS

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
