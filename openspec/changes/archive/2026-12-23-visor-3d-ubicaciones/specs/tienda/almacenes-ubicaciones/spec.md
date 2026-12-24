# Spec Delta

## MODIFIED Requirements

### Requirement: Ubicaciones
El sistema SHALL permitir crear ubicaciones dentro de un almacén con código, nombre, nivel, ubicación padre y, de forma opcional, posición (x, y, z), dimensiones (ancho, alto, profundidad) y giro, para su representación en el plano del almacén. El código completo de la ubicación MUST ser único dentro del almacén.

#### Scenario: Ubicación con coordenadas
- **WHEN** se crea la góndola "G3" con posición (4, 0, 2) y dimensiones 1.2 × 1.8 × 0.5
- **THEN** la ubicación guarda esos valores y los devuelve al consultarla

#### Scenario: Ubicación sin coordenadas
- **WHEN** se crea una ubicación sin datos espaciales
- **THEN** la ubicación se crea correctamente y puede usarse para stock

## ADDED Requirements

### Requirement: Datos espaciales de una ubicación
La posición de una ubicación SHALL medirse en metros desde su ubicación padre, o desde la esquina del almacén si es de primer nivel, y su giro en grados sobre el eje vertical. La posición (x, y, z) y las dimensiones (ancho, alto, profundidad) MUST indicarse completas u omitirse completas, con los límites del plano del almacén.

#### Scenario: Posición incompleta
- **WHEN** se crea una ubicación con x y z pero sin y
- **THEN** el sistema responde 400 `VALIDACION` en `espacio.y`

### Requirement: Edición de una ubicación
Un usuario con `ALMACENES:EDITAR` SHALL cambiar el nombre, la posición, las dimensiones y el giro de una ubicación, con los mismos límites que el plano del almacén. El código, el nivel y la ubicación padre MUST NOT cambiar, porque el stock y el kardex dependen de ellos: para reubicar la mercadería se crea otra ubicación y se transfiere.

#### Scenario: Girar una góndola
- **WHEN** se cambia el giro de "G3" a 90
- **THEN** la ubicación guarda el giro y sus repisas conservan su posición relativa

#### Scenario: Cambiar el padre
- **WHEN** se envía otra ubicación padre al editar "R1"
- **THEN** el sistema responde 400 `VALIDACION` en `padreId` y la ubicación queda como estaba

### Requirement: Ubicaciones y sedes
Crear, editar, activar o desactivar una ubicación MUST exigir acceso de escritura a la sede de su almacén, como editar el almacén. Sin acceso, el sistema responde 403 `SEDE_NO_PERMITIDA` y no cambia nada.

#### Scenario: Ubicación en un almacén de otra sede
- **WHEN** un usuario con `ALMACENES:EDITAR` y acceso solo a "NORTE" crea una ubicación en un almacén de "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y no crea la ubicación
