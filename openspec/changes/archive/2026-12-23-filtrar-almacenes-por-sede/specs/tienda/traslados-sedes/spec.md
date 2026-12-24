## MODIFIED Requirements

### Requirement: Stock en tránsito
La mercadería de un traslado EN_TRANSITO MUST NOT contarse como disponible en ningún almacén ni en la tienda web. La consulta de disponibilidad de un producto SHALL mostrar aparte las cantidades en tránsito con su sede de destino, solo de los traslados cuya sede de origen o de destino es una de las sedes del usuario, igual que la consulta de traslados. El stock total de la empresa SHALL incluir todo lo que está en tránsito.

#### Scenario: Consulta en tránsito
- **WHEN** se consulta la disponibilidad de "MART-01" con 20 unidades en tránsito hacia "MIRAFLORES"
- **THEN** la respuesta muestra 20 en tránsito hacia "MIRAFLORES", que no suman al stock de ningún almacén

#### Scenario: Tránsito entre otras sedes
- **WHEN** un usuario con acceso solo a "NORTE" consulta la disponibilidad de "MART-01" con 20 unidades en tránsito de "CENTRO" hacia "MIRAFLORES"
- **THEN** la respuesta no muestra ese traslado y el stock total de la empresa incluye las 20 unidades
