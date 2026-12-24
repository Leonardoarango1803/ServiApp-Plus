## MODIFIED Requirements

### Requirement: Excel y CSV
En Excel, los montos y cantidades SHALL ser números, las fechas valores de fecha y los textos celdas de texto, nunca fórmulas. El CSV SHALL usar UTF-8 con BOM, coma como separador, punto decimal y fechas `AAAA-MM-DD`. En el CSV, una celda de texto que empieza con `=`, `+`, `-`, `@`, tabulación o retorno de carro MUST escribirse con un apóstrofo (`'`) delante. Los montos, cantidades y fechas MUST escribirse sin cambios.

#### Scenario: Monto en el CSV
- **WHEN** una fila tiene venta neta 1234.50 y fecha 2027-07-20
- **THEN** el CSV muestra `1234.50` y `2027-07-20`

#### Scenario: Texto con una fórmula en el CSV
- **WHEN** un reporte de clientes tiene un cliente llamado `+51 PAGAR` y se descarga en CSV
- **THEN** la celda aparece como `'+51 PAGAR`

#### Scenario: Monto negativo en el CSV
- **WHEN** una fila tiene un saldo de -120.00
- **THEN** el CSV muestra `-120.00` sin apóstrofo

#### Scenario: Texto con una fórmula en Excel
- **WHEN** ese mismo reporte se descarga en Excel
- **THEN** la celda del cliente es una celda de texto con el valor `+51 PAGAR` y no una fórmula
