## ADDED Requirements

### Requirement: Promociones de otra sede y de toda la empresa
Un usuario SHALL ver las promociones sin sede y las que incluyen alguna de sus sedes; las demás MUST responder 404. Crear, editar, pausar o reanudar una promoción SHALL exigir acceso a todas sus sedes, las actuales y las nuevas, y una promoción sin sede SHALL exigir acceso a todas las sedes de la empresa. Sin ese acceso MUST responder 403 `SEDE_NO_PERMITIDA` sin guardar nada.

#### Scenario: Promoción para todas las tiendas
- **WHEN** un usuario de NORTE crea una promoción sin indicar sede
- **THEN** recibe 403, y puede crearla si indica NORTE

#### Scenario: Pausar la promoción de otra tienda
- **WHEN** un usuario de NORTE pausa una promoción de CENTRO
- **THEN** recibe 403 y la promoción sigue activa
