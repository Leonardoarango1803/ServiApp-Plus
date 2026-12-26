# tienda/escenarios-simulacion (delta)

## ADDED Requirements

### Requirement: Comparación con ventas reales sin costo
Al comparar un escenario de promoción, precio o campaña, si parte de lo vendido de una fila no tiene costo, su margen real y su desviación SHALL quedar vacíos, y la fila MUST marcarse con `realSinCosto`. Vale para cada producto, promoción y canal, y el total queda igual si le pasa a alguna de sus filas. El margen estimado MUST conservarse, salvo que ya deba ir vacío por un producto simulado sin costo. Unidades, descuento y venta neta MUST comparar todo lo vendido.

#### Scenario: Ventas anteriores al primer costo
- **WHEN** se compara un escenario de promoción de polos y gorras, y parte de las gorras se vendió antes de registrar su costo
- **THEN** las gorras y el total muestran el margen estimado, con el real vacío y `realSinCosto`, y los polos comparan su margen completo

#### Scenario: Canal sin ventas afectadas
- **WHEN** en un escenario de campaña las ventas sin costo fueron solo por WhatsApp
- **THEN** WhatsApp queda sin margen real, y el canal de la página conserva el suyo
