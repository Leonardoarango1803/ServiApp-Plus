## ADDED Requirements

### Requirement: Memoria acotada del proveedor simulado
El proveedor simulado de facturación SHALL guardar hasta 10 000 tickets de resúmenes y bajas. Al pasar ese número, MUST descartar los más antiguos. Consultar un ticket descartado responde como un ticket que no existe.

#### Scenario: Ticket número 10 001
- **WHEN** el proveedor simulado recibe el ticket número 10 001
- **THEN** descarta el más antiguo y guarda el nuevo
