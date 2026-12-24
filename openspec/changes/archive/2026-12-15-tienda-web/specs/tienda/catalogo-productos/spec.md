# Spec Delta

## ADDED Requirements

### Requirement: Fotos de productos
Un usuario con `INVENTARIO:EDITAR` SHALL subir fotos a un producto. Cada producto puede tener hasta 5 fotos, en JPEG, PNG o WebP, de hasta 2 MB y con lados de 200 a 4000 píxeles.

El tipo MUST verificarse por el contenido del archivo y no por su nombre o extensión. Un archivo que no cumple MUST rechazarse con 400 en el campo `archivo`. Una sexta foto MUST rechazarse con 422 `LIMITE_FOTOS`.

El usuario puede ordenar las fotos y eliminarlas. La primera es la principal.

#### Scenario: Subir una foto
- **WHEN** se sube una foto JPEG de 800×800 y 300 KB al producto "MART-01", que no tenía fotos
- **THEN** la foto queda como principal del producto

#### Scenario: Archivo disfrazado
- **WHEN** se sube un archivo "foto.jpg" cuyo contenido es un PDF
- **THEN** el sistema responde 400 en el campo `archivo`

#### Scenario: Sexta foto
- **WHEN** un producto ya tiene 5 fotos y se sube otra
- **THEN** el sistema responde 422 `LIMITE_FOTOS`

### Requirement: Acceso a las fotos de productos
Un usuario con `INVENTARIO:VER` SHALL ver las fotos de cualquier producto de su empresa. La tienda web pública solo muestra las fotos de los productos publicados. Las fotos de una empresa MUST NOT ser accesibles desde otra.

#### Scenario: Foto de un producto no publicado
- **WHEN** un visitante pide en la tienda pública la foto de un producto que no está publicado
- **THEN** el sistema responde 404
