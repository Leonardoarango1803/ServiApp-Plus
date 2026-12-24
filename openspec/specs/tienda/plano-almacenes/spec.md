# tienda/plano-almacenes Specification

## Purpose
Entrega el plano de cada almacén (medidas, ubicaciones con su posición y giro, y el stock de cada una) para que un visor 3D lo dibuje y para que la empresa lo arme, de modo que encontrar mercadería no dependa de leer rutas en texto.

## Requirements

### Requirement: Medidas del almacén
Un usuario con `ALMACENES:EDITAR` SHALL registrar el ancho, el alto y la profundidad de un almacén en metros, mayores que cero, hasta 1000 y con hasta 3 decimales. Las tres medidas MUST indicarse juntas o quitarse juntas. Un valor fuera de rango responde 400 `VALIDACION` con el campo.

#### Scenario: Almacén de 20 por 12
- **WHEN** se registran en "ALM-01" un ancho de 20, un alto de 4.5 y una profundidad de 12
- **THEN** el plano de "ALM-01" devuelve esas medidas

#### Scenario: Medidas incompletas
- **WHEN** se registra solo el ancho de un almacén
- **THEN** el sistema responde 400 `VALIDACION` y el almacén queda como estaba

### Requirement: Sistema de coordenadas del plano
Las medidas y posiciones del plano SHALL estar en metros, con el eje x a lo ancho, el eje y hacia arriba y el eje z a lo profundo. La posición de una ubicación se mide desde el origen de su ubicación padre, en los ejes de esa ubicación ya girada, o desde la esquina del almacén si es de primer nivel. El giro de una ubicación es en grados sobre el eje vertical que pasa por su posición, y se suma al giro de su padre.

#### Scenario: Repisa dentro de una góndola girada
- **WHEN** la góndola "G3" está en (4, 0, 2) con giro 90 y su repisa "R1" está en (1, 0.4, 0) con giro 0
- **THEN** el plano devuelve para "R1" la posición absoluta (4, 0.4, 1) y el giro absoluto 90

#### Scenario: Ubicación dentro de otra sin posición
- **WHEN** una repisa tiene posición y su góndola no
- **THEN** el plano devuelve la repisa con su posición relativa y sin posición absoluta

### Requirement: Edición del plano
Un usuario con `ALMACENES:EDITAR` SHALL guardar la posición, las medidas y el giro de hasta 500 ubicaciones de un almacén en una sola operación. La operación MUST aplicarse completa o no aplicarse: si una ubicación no existe en ese almacén o un valor no es válido, responde 400 `VALIDACION` con el campo de esa ubicación (por ejemplo `ubicaciones[3].espacio.giro`) y no guarda nada. En un almacén desactivado responde 422 `ALMACEN_INACTIVO`.

#### Scenario: Guardar lo que se movió en el editor
- **WHEN** se guardan juntas la nueva posición de "G3" y el giro 90 de "G4"
- **THEN** las dos ubicaciones quedan con esos valores y el plano los devuelve

#### Scenario: Un valor inválido no guarda nada
- **WHEN** se guardan tres ubicaciones y la tercera tiene giro 400
- **THEN** el sistema responde 400 `VALIDACION` en `ubicaciones[2].espacio.giro` y ninguna de las tres cambia

#### Scenario: Ubicación de otro almacén
- **WHEN** la lista incluye una ubicación que pertenece a otro almacén
- **THEN** el sistema responde 400 `VALIDACION` y no guarda nada

### Requirement: Valores válidos del plano
Las posiciones del plano SHALL ir de −1000 a 1000 y las medidas MUST ser mayores que cero y de hasta 1000, ambas con hasta 3 decimales. El giro MUST ir de 0 a menos de 360, con hasta un decimal. La posición (x, y, z) y las medidas (ancho, alto, profundidad) se indican completas o se quitan completas.

#### Scenario: Posición fuera del plano
- **WHEN** se guarda una ubicación en x = 1500
- **THEN** el sistema responde 400 `VALIDACION` en ese campo y no guarda nada

### Requirement: Plano de un almacén con su stock
Un usuario con `ALMACENES:VER` e `INVENTARIO:VER` SHALL consultar el plano de un almacén: sus medidas, los niveles de la jerarquía y todas sus ubicaciones, activas e inactivas, cada una con su padre, nivel, código, nombre, ruta, posición y medidas relativas, giro, y su posición y giro absolutos cuando se pueden calcular. Las ubicaciones sin posición vienen en la misma lista, para que el visor las muestre fuera del dibujo.

#### Scenario: Usuario sin permiso de inventario
- **WHEN** un usuario con `ALMACENES:VER` y sin `INVENTARIO:VER` consulta el plano
- **THEN** el sistema responde 403

### Requirement: Stock por ubicación en el plano
Cada ubicación del plano SHALL traer su stock propio y el de ella con todas sus hijas: unidades y cantidad de productos distintos. El stock del almacén que no tiene ubicación MUST venir aparte.

#### Scenario: Plano con stock por góndola
- **WHEN** la góndola "G3" tiene la repisa "R1" con 10 polos y 4 gorras, y la repisa "R2" con 6 polos
- **THEN** el plano devuelve para "G3" 0 unidades propias y, con sus hijas, 20 unidades de 2 productos

#### Scenario: Stock sin ubicación
- **WHEN** el almacén tiene 15 unidades registradas sin ubicación
- **THEN** el plano las devuelve como stock sin ubicación y no dentro de ninguna ubicación

### Requirement: Productos de una ubicación
Un usuario con `ALMACENES:VER` e `INVENTARIO:VER` SHALL listar, paginados, los productos de una ubicación y de sus hijas, cada uno con su código, nombre, cantidad y la ubicación exacta donde está, ordenados por la ruta de la ubicación y luego por el nombre del producto. Una ubicación que no pertenece al almacén responde 404.

#### Scenario: Qué hay en la góndola G3
- **WHEN** se piden los productos de "G3"
- **THEN** la respuesta lista 10 polos en "R1", 4 gorras en "R1" y 6 polos en "R2"

### Requirement: Producto resaltado en el plano
La consulta del plano SHALL aceptar un producto y devolver dónde está dentro de ese almacén: el total, lo que hay sin ubicación y la cantidad en cada ubicación que lo tiene. Un producto que no existe responde 400 `VALIDACION` en `productoId`. Un producto sin stock en el almacén devuelve total 0 y ninguna ubicación.

#### Scenario: Dónde están los polos
- **WHEN** se consulta el plano de "ALM-01" con el producto "Polo básico M"
- **THEN** la respuesta indica 16 unidades: 10 en "R1" y 6 en "R2"

### Requirement: Plano y sedes
El plano, los productos de una ubicación y la búsqueda de un producto MUST responder 404 cuando el almacén es de una sede a la que el usuario no tiene acceso, igual que cuando no existe. Guardar el plano o las medidas de un almacén MUST exigir acceso de escritura a su sede (403 `SEDE_NO_PERMITIDA` sin acceso).

#### Scenario: Almacén de otra sede
- **WHEN** un usuario con acceso solo a la sede "NORTE" consulta el plano de un almacén de "CENTRO"
- **THEN** el sistema responde 404

#### Scenario: Editar el plano de otra sede
- **WHEN** un usuario con `ALMACENES:EDITAR` y acceso solo a "NORTE" guarda el plano de un almacén de "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y no guarda nada
