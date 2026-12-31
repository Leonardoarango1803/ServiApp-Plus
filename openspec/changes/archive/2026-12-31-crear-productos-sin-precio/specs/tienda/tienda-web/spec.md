## ADDED Requirements

### Requirement: Productos publicados sin precio
Un producto publicado que no tiene precio base MUST NOT mostrarse en la tienda pública ni poder pedirse. SHALL aparecer sin publicarlo de nuevo cuando lo tenga. De un modelo se muestran solo las variantes con precio.

#### Scenario: Se completa el precio
- **WHEN** un producto publicado sin precio recibe el precio 25.00
- **THEN** aparece en la tienda pública a 25.00

#### Scenario: Producto sin precio en un carrito
- **WHEN** un visitante envía un carrito con el id de un producto publicado sin precio
- **THEN** esa línea responde `NO_DISPONIBLE`

#### Scenario: Modelo con una variante sin precio
- **WHEN** un modelo publicado sin precio tiene 6 variantes y solo la XXL tiene precio propio
- **THEN** la tienda pública ofrece solo la XXL
