# plataforma/inicio-personalizado Specification

## Purpose
Arma el inicio de cada persona en tres capas, la suya, la de su rol principal y la original, con un catálogo de tarjetas y accesos que solo muestra lo que sus módulos y permisos dejan usar.

## Requirements

### Requirement: Inicio de una persona
El sistema SHALL entregar a cada usuario de una empresa su inicio: los accesos rápidos y las tarjetas en orden, con el ancho de cada tarjeta. MUST usar el que la persona guardó; si no hay, el de su rol principal; y si tampoco hay, el original. La respuesta MUST indicar de cuál salió.

#### Scenario: Sin personalizar
- **WHEN** consulta su inicio un cajero que no lo cambió, y su rol tiene uno armado
- **THEN** recibe el de su rol, con origen ROL

#### Scenario: Varios roles
- **WHEN** consulta su inicio una persona con Cajero como rol principal y Almacenero después
- **THEN** recibe el inicio de Cajero y puede agregar tarjetas de los dos roles

### Requirement: Inicio original
El original del rol Administrador SHALL tener el resumen, las tareas, la agenda, las sedes y lo que espera visto bueno, con los accesos nueva venta, recibir pedido y registrar gasto. El de los demás roles SHALL tener el resumen, las tareas y la agenda, con los tres primeros accesos del catálogo que sus permisos permitan.

#### Scenario: Rol creado por la empresa
- **WHEN** la empresa crea el rol "Apoyo de campaña" con VENTAS:CREAR y se lo da a una persona
- **THEN** su inicio tiene resumen, tareas y agenda, y el acceso de nueva venta

### Requirement: Catálogo según módulos y permisos
Cada tarjeta y cada acceso SHALL declarar los permisos y el módulo que piden. El sistema MUST omitir del inicio y del catálogo los que la persona no puede usar. Un elemento guardado que deja de estar disponible MUST ocultarse sin borrarse. El catálogo MUST NOT dar acceso a los datos de un módulo.

#### Scenario: Se apaga un módulo
- **WHEN** la empresa pierde el módulo CAJA y luego lo recupera, sin que la persona guarde su inicio entretanto
- **THEN** la tarjeta de su caja desaparece y después vuelve en su lugar

#### Scenario: Se quita un permiso
- **WHEN** a un rol se le quita COMPRAS:RECIBIR
- **THEN** quienes lo tienen dejan de ver el acceso de recibir pedido

### Requirement: Personalizar el inicio propio
Cada persona SHALL poder guardar su inicio y volver al de su rol. Se aceptan hasta seis accesos y al menos una tarjeta, sin repetir, con un ancho entre el mínimo de la tarjeta y 12. El primer acceso es el principal. Un código inexistente o no disponible para la persona MUST responder 400 indicando el campo, sin guardar nada.

#### Scenario: Siete accesos
- **WHEN** una persona guarda su inicio con siete accesos
- **THEN** el sistema responde 400 indicando el campo accesos y conserva el inicio anterior

#### Scenario: Tarjeta sin permiso
- **WHEN** un cajero sin PERSONAL:VER guarda su inicio con la tarjeta del equipo
- **THEN** el sistema responde 400 indicando el campo tarjetas

#### Scenario: Volver al de su rol
- **WHEN** una persona que personalizó su inicio pide volver al de su rol
- **THEN** su inicio guardado se borra y recibe el de su rol principal

### Requirement: Inicio de un rol
Quien tiene `CONFIGURACION:ROLES` SHALL poder ver y guardar el inicio de cualquier rol, también el de Administrador, y volver al original. MUST validarse con las mismas reglas y con los permisos de ese rol. El cambio MUST quedar en la auditoría y MUST NOT alterar el inicio de quien ya lo personalizó. Borrar el rol SHALL borrar su inicio.

#### Scenario: Cambio con una persona personalizada
- **WHEN** se cambia el inicio del rol Cajero, y de dos cajeros solo uno había personalizado el suyo
- **THEN** quien no lo había cambiado ve el nuevo y el otro conserva el suyo

#### Scenario: Tarjeta que el rol no puede usar
- **WHEN** quien administra agrega al rol Cajero una tarjeta que pide un permiso que ese rol no tiene
- **THEN** el sistema responde 400 indicando el campo tarjetas, aunque quien administra sí tenga el permiso

#### Scenario: Sin permiso
- **WHEN** un usuario sin CONFIGURACION:ROLES intenta guardar el inicio de un rol
- **THEN** el sistema responde 403

### Requirement: Inicio en un acceso de soporte
Un acceso de soporte SHALL recibir el inicio original según sus permisos y MUST NOT guardar ni borrar el inicio de una persona ni de un rol.

#### Scenario: Soporte intenta guardar
- **WHEN** un acceso de soporte en modo completo guarda un inicio
- **THEN** el sistema responde 403 y no guarda nada
