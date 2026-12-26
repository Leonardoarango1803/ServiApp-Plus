## ADDED Requirements

### Requirement: Ejecuciones a la vez
Cada usuario SHALL tener hasta 2 reportes corriendo a la vez, y cada empresa hasta 4, contando ejecuciones, vistas previas y exportaciones. Una exportación SHALL ocupar su lugar hasta terminar de generar el archivo. Una ejecución más MUST responder 429 `DEMASIADAS_SOLICITUDES` con `Retry-After`, sin consultar la base. Los dos topes se configuran por propiedades.

#### Scenario: Tercera ejecución del mismo usuario
- **WHEN** un usuario tiene 2 reportes corriendo y pide exportar un tercero
- **THEN** el sistema responde 429 `DEMASIADAS_SOLICITUDES` con `Retry-After`

#### Scenario: Ejecución al terminar otra
- **WHEN** uno de esos 2 reportes termina, también con error, y el usuario vuelve a pedir el tercero
- **THEN** el sistema lo ejecuta

#### Scenario: Exportación con la empresa en su tope
- **WHEN** la empresa tiene 4 reportes corriendo y un usuario pide una exportación
- **THEN** el sistema responde 429 `DEMASIADAS_SOLICITUDES`, y al soltarse un lugar la exportación se genera y lo suelta al terminar
