## ADDED Requirements

### Requirement: Costo reservado en los traslados
El costo unitario de cada línea de un traslado, el de su diferencia y el valor de las pérdidas SHALL entregarse solo a quien tiene INVENTARIO:COSTOS, en la lista, en el detalle, en la consulta de pérdidas y en la respuesta al despachar, recibir o anular. A los demás MUST NOT llegarles esos datos, ni en cero ni vacíos. Las cantidades, las diferencias y sus motivos SHALL llegar siempre.

#### Scenario: Recepción con faltante
- **WHEN** la encargada, sin INVENTARIO:COSTOS, recibe 8 de 10 unidades de un producto con costo 20.00 y anota que 2 llegaron dañadas
- **THEN** la respuesta muestra 10 enviadas, 8 recibidas, 2 de diferencia y el motivo, sin costos

#### Scenario: Pérdidas sin dinero
- **WHEN** la encargada consulta las pérdidas de sus traslados
- **THEN** ve las 2 unidades, sin su costo ni el total

#### Scenario: Pérdidas con el permiso
- **WHEN** un usuario con INVENTARIO:VER e INVENTARIO:COSTOS consulta esas pérdidas
- **THEN** ve las 2 unidades a 20.00, con un total de 40.00
