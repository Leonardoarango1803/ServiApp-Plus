## ADDED Requirements

### Requirement: Fecha esperada de llegada
Una recepción en camino SHALL poder llevar la fecha en que se espera su llegada a la tienda. Es opcional y MUST NOT ser anterior a la fecha de la recepción. Se SHALL poder cambiar o quitar mientras la recepción esté en camino o en el terminal, con los permisos que permiten registrarla y en una sede con acceso.

#### Scenario: Registrar con fecha esperada
- **WHEN** se registra una recepción en camino con llegada esperada para el jueves
- **THEN** queda guardada y se ve en su detalle

#### Scenario: Fecha anterior
- **WHEN** se indica una llegada esperada anterior a la fecha de la recepción
- **THEN** el sistema responde 400 indicando el campo llegadaEsperada

#### Scenario: Ya llegó
- **WHEN** se intenta cambiar la fecha esperada de una recepción ya recibida
- **THEN** el sistema responde 409 y no la cambia
