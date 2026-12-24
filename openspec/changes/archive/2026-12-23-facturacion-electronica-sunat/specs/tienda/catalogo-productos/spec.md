# Spec Delta

## ADDED Requirements

### Requirement: Afectación al IGV del producto
Cada producto SHALL tener su afectación al IGV: `GRAVADO`, `EXONERADO` o `INAFECTO`. Un producto nuevo es `GRAVADO` si no se indica otra, y los productos existentes MUST quedar `GRAVADO`. Las variantes de un modelo SHALL heredar la afectación del modelo, salvo que se cambie en la variante. El precio de venta del producto incluye el IGV cuando es gravado. Cambiar la afectación MUST NOT cambiar los comprobantes ya emitidos.

#### Scenario: Arroz exonerado
- **WHEN** se crea el producto "Arroz extra 1 kg" con afectación `EXONERADO` y precio 4.20
- **THEN** sus comprobantes lo muestran como operación exonerada de 4.20, sin IGV

#### Scenario: Productos existentes
- **WHEN** se migra una empresa que ya tenía productos
- **THEN** todos sus productos quedan `GRAVADO`

### Requirement: Código SUNAT de las unidades
Cada unidad de medida de la empresa SHALL tener su código de unidad de SUNAT (catálogo 03), por ejemplo `NIU` para unidades de bienes, `ZZ` para servicios, `KGM` para kilogramos o `LTR` para litros. Las unidades existentes MUST quedar con `NIU`, salvo las que se reconocen por su código o nombre, que toman el código que les corresponde. Un comprobante SHALL usar el código de la unidad de cada línea.

#### Scenario: Venta por kilos
- **WHEN** se vende 1.5 de un producto cuya unidad es "Kilogramo" con código `KGM`
- **THEN** la línea del comprobante lleva la cantidad 1.5 con la unidad `KGM`
