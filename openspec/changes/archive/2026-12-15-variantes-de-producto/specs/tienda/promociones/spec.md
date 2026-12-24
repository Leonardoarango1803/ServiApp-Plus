# Spec Delta

## ADDED Requirements

### Requirement: Promoción por modelo
Una promoción SHALL poder incluir modelos además de productos y categorías. Un modelo incluido MUST abarcar todas sus variantes, incluidas las que se generen después de crear la promoción. El simulador de promociones MUST aceptar el mismo alcance.

#### Scenario: Todas las tallas en oferta
- **WHEN** la promoción "Fin de temporada" da 20 % al modelo "Polo básico" y después se genera la talla XL
- **THEN** la venta de un "Polo básico XL Negro" durante la vigencia lleva el 20 %
