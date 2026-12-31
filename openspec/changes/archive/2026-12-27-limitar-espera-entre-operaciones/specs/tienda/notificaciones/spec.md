## ADDED Requirements

### Requirement: Actualización de avisos sin frenar a la empresa
En cada instancia del servidor, las consultas del contador y de la bandeja de una empresa SHALL actualizar los avisos de una en una. Si otra consulta ya los está actualizando, SHALL responderse con los avisos guardados. Si una fuente no responde por estar ocupada, sus avisos MUST conservarse, y el resumen diario SHALL esperar a su siguiente vuelta en vez de enviarse incompleto.

#### Scenario: Contador mientras otra consulta actualiza
- **WHEN** una consulta del contador espera un alquiler ocupado y llegan otras cuatro
- **THEN** las cuatro responden enseguida con los avisos guardados

#### Scenario: Fuente ocupada
- **WHEN** los alquileres siguen ocupados al cumplirse la espera
- **THEN** el contador responde y los avisos de alquileres que ya existían siguen activos

#### Scenario: Resumen diario con una fuente ocupada
- **WHEN** llega la hora del resumen y los alquileres están ocupados
- **THEN** no se envía en esa vuelta y se envía completo en la siguiente
