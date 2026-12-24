## ADDED Requirements

### Requirement: Dirección que cuentan los límites públicos
Los límites por dirección IP de la tienda web y del chat público SHALL contar la dirección del cliente, según la plataforma la determina detrás de un proxy confiable, y MUST contar las direcciones IPv6 por su prefijo /64.

#### Scenario: Visitantes distintos detrás del proxy
- **WHEN** la plataforma está detrás de un proxy confiable y un visitante agota el límite de consultas al catálogo
- **THEN** otro visitante que llega por el mismo proxy sigue viendo el catálogo

#### Scenario: Pedidos desde el mismo prefijo IPv6
- **WHEN** un visitante registra 5 pedidos en una hora desde direcciones distintas del mismo prefijo /64 e intenta un sexto
- **THEN** el sistema responde 429 `DEMASIADAS_SOLICITUDES` y no crea el pedido
