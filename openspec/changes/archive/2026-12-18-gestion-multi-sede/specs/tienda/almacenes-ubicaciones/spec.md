# Spec Delta

## MODIFIED Requirements

### Requirement: Gestión de almacenes
El sistema SHALL permitir crear, editar y desactivar almacenes con código, nombre, tipo (TIENDA, PRINCIPAL, SECUNDARIO), sede y dirección. Cada sede MUST tener a lo más un almacén de tipo TIENDA activo. Un almacén MUST NOT crearse, reactivarse ni moverse a una sede inactiva (409 `SEDE_INACTIVA`), y la sede de un almacén con stock MUST NOT cambiarse.

#### Scenario: Almacén secundario
- **WHEN** se crea el almacén "ALM-02" de tipo SECUNDARIO
- **THEN** queda disponible para movimientos y consultas de stock

#### Scenario: Segunda tienda en la misma sede
- **WHEN** se crea otro almacén TIENDA activo en una sede que ya tiene uno
- **THEN** el sistema rechaza la operación

#### Scenario: Almacén en una sede cerrada
- **WHEN** se crea un almacén en una sede inactiva
- **THEN** recibe 409 `SEDE_INACTIVA`

#### Scenario: Mudar un almacén con stock
- **WHEN** se edita la sede de un almacén que tiene stock
- **THEN** el sistema rechaza el cambio e indica trasladar primero la mercadería

### Requirement: Alerta de stock mínimo
El sistema SHALL listar los productos cuyo stock total o en TIENDA está por debajo de su stock mínimo. La lista SHALL aceptar `sedeId` para evaluar solo los almacenes de esa sede y, sin él, limitarse a los almacenes de las sedes a las que el usuario tiene acceso. Lo que está en tránsito MUST NOT contarse en el stock de ninguna sede.

#### Scenario: Producto bajo mínimo
- **WHEN** un producto con stock mínimo 20 tiene 15 unidades en total
- **THEN** aparece en la lista de productos bajo mínimo con la cantidad faltante 5

#### Scenario: Bajo mínimo en una sede
- **WHEN** un producto con stock mínimo 20 tiene 30 unidades en "CENTRO" y 5 en "MIRAFLORES", y se consulta la lista de "MIRAFLORES"
- **THEN** aparece con la cantidad faltante 15
