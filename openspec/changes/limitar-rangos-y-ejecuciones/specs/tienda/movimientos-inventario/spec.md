## ADDED Requirements

### Requirement: Tope de líneas antes de procesar
El ingreso masivo y los ajustes de inventario SHALL admitir hasta 10 000 líneas. Con más, el sistema MUST responder 400 en `lineas` o en `conteos` antes de buscar códigos o tocar el stock.

#### Scenario: Ingreso masivo de 10 001 líneas
- **WHEN** un usuario envía un ingreso masivo con 10 001 líneas
- **THEN** el sistema responde 400 en `lineas` sin buscar ningún código

#### Scenario: Ajuste de 10 001 conteos
- **WHEN** un usuario envía un ajuste con 10 001 conteos
- **THEN** el sistema responde 400 en `conteos` y el stock no cambia
