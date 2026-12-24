# Spec Delta

## ADDED Requirements

### Requirement: Ingreso por recepción de compra
Al aprobarse una recepción de compra, el sistema SHALL registrar un ingreso con motivo COMPRA al almacén de la recepción, con fecha de aprobación, referencia al número de la recepción y una línea por producto con la cantidad contada y su costo unitario. El ingreso MUST ser idempotente por recepción y MUST actualizar el kárdex y el costo promedio como cualquier ingreso. Una línea sin costo MUST usar el costo vigente del producto.

#### Scenario: Recepción aprobada
- **WHEN** se aprueba la recepción R-0012 con 114 POL-BL a 9.00 y 26 POL-DEP a 12.00 para el almacén de la tienda
- **THEN** el almacén recibe un ingreso COMPRA con referencia R-0012, el stock de ambos productos aumenta y su kárdex muestra la entrada

#### Scenario: Sin costo en la línea
- **WHEN** la recepción tiene 20 camisas varón escritas a mano, vinculadas a un producto con costo vigente 25.00
- **THEN** el ingreso registra las 20 camisas a 25.00

#### Scenario: Ingreso repetido
- **WHEN** el ingreso de la R-0012 se intenta registrar por segunda vez
- **THEN** el sistema devuelve el ingreso ya registrado sin volver a sumar stock
