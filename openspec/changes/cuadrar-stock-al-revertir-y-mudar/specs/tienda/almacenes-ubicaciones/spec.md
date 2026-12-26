# tienda/almacenes-ubicaciones (delta)

## ADDED Requirements

### Requirement: Mudanza con traslados en camino
Cambiar de sede un almacén del que salió un traslado que sigue EN_TRANSITO MUST responder 409 y no cambiarlo. El error SHALL indicar que primero se reciba o se anule el traslado.

#### Scenario: Almacén vaciado por un traslado
- **WHEN** un almacén de "CENTRO" despachó todo su stock a "MIRAFLORES" y se intenta pasar a "NORTE" antes de la recepción
- **THEN** el sistema responde 409 y el almacén sigue en "CENTRO"

#### Scenario: Traslado ya recibido
- **WHEN** "MIRAFLORES" recibe ese traslado y se repite la mudanza
- **THEN** el almacén pasa a "NORTE"

### Requirement: Almacenes durante el cierre de una sede
Cerrar una sede a la vez que se crea, muda o reactiva un almacén MUST NOT deshacer la mudanza ni dejar un almacén activo en la sede cerrada. La operación que llega después SHALL ver el resultado de la primera.

#### Scenario: Mudanza que sale de la sede
- **WHEN** el cierre de "SUR" espera a una mudanza que pasa un almacén de "SUR" a "NORTE"
- **THEN** "SUR" queda cerrada y el almacén queda activo en "NORTE"

#### Scenario: Mudanza que entra a la sede
- **WHEN** la mudanza de un almacén de "NORTE" a "SUR" espera al cierre de "SUR"
- **THEN** la mudanza responde 409 `SEDE_INACTIVA` y el almacén sigue activo en "NORTE"
