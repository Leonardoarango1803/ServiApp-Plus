# Spec Delta

## Purpose

Define qué módulos funcionales existen, cómo se agrupan en planes y cómo se decide si una empresa puede ver y usar cada módulo, combinando la contratación registrada en la base de control con el estado activo configurado en la base de cada empresa.

## ADDED Requirements

### Requirement: Catálogo de módulos
La plataforma SHALL mantener un catálogo de módulos con código único (por ejemplo INVENTARIO, ALMACENES, VENTAS, PERSONAL), nombre, descripción, módulos de los que depende y si es módulo base obligatorio.

#### Scenario: Alta de módulo con dependencia
- **WHEN** un operador registra el módulo VENTAS con dependencia de INVENTARIO
- **THEN** el catálogo guarda la dependencia y la devuelve al consultar el módulo

### Requirement: Planes
La plataforma SHALL permitir definir planes con nombre, precio, duración, si es plan de prueba, los módulos incluidos y límites cuantitativos (por ejemplo usuarios, almacenes, productos).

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
El sistema SHALL impedir crear recursos que excedan los límites del plan de la empresa.

#### Scenario: Límite de usuarios alcanzado
- **WHEN** una empresa con límite de 3 usuarios intenta crear el cuarto
- **THEN** el sistema rechaza la creación indicando el límite del plan
