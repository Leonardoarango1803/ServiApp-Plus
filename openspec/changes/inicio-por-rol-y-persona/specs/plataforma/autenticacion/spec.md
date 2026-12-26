## ADDED Requirements

### Requirement: Orden de los roles de una persona
El sistema SHALL guardar el orden en que se dieron los roles a cada persona. El primero es su rol principal. Al cambiar los roles, los que conserva MUST mantener su orden y los nuevos MUST ir al final, en el orden enviado. Al quitar el principal, SHALL pasar a serlo el siguiente. La lista de usuarios MUST mostrar los roles en ese orden. Los permisos MUST seguir siendo la suma de todos los roles.

#### Scenario: Un segundo rol
- **WHEN** a una persona con el rol Cajero se le agrega Almacenero
- **THEN** su rol principal sigue siendo Cajero

#### Scenario: Mismos roles en otro orden
- **WHEN** se guardan los roles Almacenero y Cajero de una persona que ya los tenía como Cajero y Almacenero
- **THEN** su rol principal sigue siendo Cajero

#### Scenario: Se quita el principal
- **WHEN** se le quita Cajero a una persona con Cajero y Almacenero, en ese orden
- **THEN** su rol principal pasa a ser Almacenero

### Requirement: Orden de los roles ya asignados
Para quienes ya tenían varios roles antes de guardar el orden, el sistema SHALL poner primero el rol Administrador y después los demás, del rol más antiguo de la empresa al más nuevo.

#### Scenario: Administrador y cajero
- **WHEN** se actualiza una empresa donde una persona tiene los roles Cajero y Administrador
- **THEN** su rol principal es Administrador y conserva los permisos de los dos
