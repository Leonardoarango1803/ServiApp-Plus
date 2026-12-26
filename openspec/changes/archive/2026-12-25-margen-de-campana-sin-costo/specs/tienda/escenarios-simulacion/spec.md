# tienda/escenarios-simulacion (delta)

## ADDED Requirements

### Requirement: Comparación de una campaña con productos sin costo
Al comparar un escenario de campaña con algún producto sin costo, el margen estimado, el real y su desviación SHALL quedar vacíos en el total, en cada promoción y en cada canal. El margen de cada producto con costo SHALL compararse igual que siempre. Unidades, descuento y venta neta MUST comparar todos los productos. La regla vale también para los escenarios guardados antes de existir. En ellos, un producto sin ventas en el período base cuenta como si no tuviera costo, porque no se distinguen.

#### Scenario: Producto con costo y sin ventas en el período base
- **WHEN** se compara un escenario guardado con esta regla, de una campaña cuyos productos tienen costo, pero uno no tuvo ventas en el período base
- **THEN** el margen se compara en el total, en las promociones y en los canales

#### Scenario: Campaña con un producto sin costo
- **WHEN** se compara una campaña con polos con costo y bolsas sin costo
- **THEN** el margen sale vacío en el total, en las promociones y en los canales, el de los polos muestra estimado y real, y las unidades suman los dos productos
