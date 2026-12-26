## ADDED Requirements

### Requirement: Recepciones solo de las sedes del usuario
Un usuario sin acceso a todas las sedes SHALL ver y cambiar solo las recepciones de sus sedes: contenido, llegadas, gastos, conteo, observación, vínculos, aprobación y anulación. Leer una de otra sede MUST responder 404; cambiarla MUST responder 403 `SEDE_NO_PERMITIDA` sin guardar nada y sin revelar su estado. Un gasto MUST NOT ir a nombre de un empleado de una sede sin acceso para el usuario, ni de uno cesado.

#### Scenario: Aprobar una recepción de otra sede
- **WHEN** un usuario de NORTE aprueba una recepción POR_APROBAR de CENTRO
- **THEN** recibe 403 y el stock de CENTRO no cambia

#### Scenario: Anular un gasto de otra sede
- **WHEN** un usuario de NORTE anula el flete de una recepción de CENTRO
- **THEN** recibe 403 y el gasto sigue vigente
