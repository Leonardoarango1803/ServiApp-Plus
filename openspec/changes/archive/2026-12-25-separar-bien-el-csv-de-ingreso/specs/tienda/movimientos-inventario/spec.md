# tienda/movimientos-inventario (delta)

## ADDED Requirements

### Requirement: Separador y decimales del archivo de ingreso
El archivo de ingreso masivo SHALL usar un solo separador de columnas: punto y coma si aparece en la primera línea con texto, y coma en otro caso. Con punto y coma, los decimales SHALL aceptarse con punto o con coma. Con coma, solo con punto. En un archivo con punto y coma, un número que combina punto y coma, o que lleva una coma seguida de exactamente tres dígitos tras una parte entera distinta de cero, MUST dar error en su línea. Un número con un punto seguido de exactamente tres dígitos tras una parte entera distinta de cero MUST dar error también, si otro número del mismo archivo usa coma decimal. Una cantidad con más de tres decimales o un costo con más de cuatro MUST dar error, porque se guardaría otro valor.

#### Scenario: Decimal con coma
- **WHEN** se carga un archivo cuya única línea es `ACE-01;7,5`
- **THEN** entran 7.5 unidades de ACE-01, sin costo indicado

#### Scenario: Costo con coma
- **WHEN** se carga un archivo con la cabecera `codigo;cantidad;costo` y la línea `ACE-01;3;2,50`
- **THEN** entran 3 unidades a 2.50

#### Scenario: Archivo con coma
- **WHEN** se carga un archivo con la cabecera `codigo,cantidad,costo` y la línea `ACE-01,7.5,2.50`
- **THEN** entran 7.5 unidades a 2.50

#### Scenario: Número que podría ser de miles
- **WHEN** la línea 2 de un archivo con punto y coma tiene la cantidad `1,234`
- **THEN** el sistema responde 422 con el error de la línea 2 en `cantidad`, y no confirma el ingreso

#### Scenario: Punto en un archivo con coma decimal
- **WHEN** se carga un archivo cuya única línea es `ACE-01;1.234;2,50`
- **THEN** el sistema responde 422 con el error de la línea 1 en `cantidad`, y no confirma el ingreso

#### Scenario: Punto en un archivo sin coma decimal
- **WHEN** se carga un archivo cuya única línea es `ACE-01;1.250;2.50`
- **THEN** entran 1.25 unidades a 2.50

#### Scenario: Más decimales de los que se guardan
- **WHEN** la línea 1 de un archivo es `ACE-01;1,2345`
- **THEN** el sistema responde 422 con el error de la línea 1 en `cantidad`, y no confirma el ingreso

#### Scenario: Línea con otro separador
- **WHEN** la primera línea de un archivo es `ACE-01;3;2.50` y la segunda es `ACE-02,4,2.50`
- **THEN** el sistema responde 422 con el error de la línea 2 y no confirma el ingreso

### Requirement: Columnas del archivo de ingreso
Cada línea del archivo de ingreso masivo SHALL tener dos o tres columnas, y no más que la cabecera si la hay. La cabecera SHALL ser `codigo`, `cantidad` y, si está, `costo`, en ese orden, y con otra MUST responder 422. Una línea con datos en más columnas MUST dar error. Las columnas vacías al final SHALL aceptarse.

#### Scenario: Cabecera en otro orden
- **WHEN** se carga un archivo con la cabecera `codigo;costo;cantidad`
- **THEN** el sistema responde 422 con el error de la línea 1 y no confirma el ingreso

#### Scenario: Demasiadas líneas con error
- **WHEN** se carga un archivo con 10 001 líneas de una sola columna
- **THEN** el sistema responde 400 por el máximo de 10 000 líneas, sin listar cada error

#### Scenario: Más columnas que la cabecera
- **WHEN** se carga un archivo con la cabecera `codigo,cantidad` y la línea `ACE-01,7,5`
- **THEN** el sistema responde 422 con el error de la línea 2 y no confirma el ingreso

#### Scenario: Columnas vacías al final
- **WHEN** se carga un archivo con la línea `ACE-01;3;;`
- **THEN** entran 3 unidades de ACE-01, sin costo indicado
