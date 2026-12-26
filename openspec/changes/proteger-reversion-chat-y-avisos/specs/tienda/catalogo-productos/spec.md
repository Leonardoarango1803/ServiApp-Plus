## ADDED Requirements

### Requirement: Tope de fotos con subidas a la vez
El tope de 5 fotos por producto SHALL cumplirse también cuando se suben varias fotos al mismo tiempo: cada subida espera a la anterior del mismo producto antes de contar.

#### Scenario: Dos subidas a la vez con 4 fotos
- **WHEN** un producto tiene 4 fotos y se suben dos fotos al mismo tiempo
- **THEN** una queda guardada, la otra responde 422 `LIMITE_FOTOS`, y el producto tiene 5 fotos
