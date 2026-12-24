# Spec Delta

## MODIFIED Requirements

### Requirement: Anulación de ventas
El sistema SHALL permitir anular una venta detallada con motivo y usuario autorizado; la anulación MUST devolver el stock y conservar la venta original marcada como ANULADA. El correlativo MUST NOT reutilizarse. Si la venta tuvo pagos en efectivo, la anulación MUST registrar el egreso correspondiente en la caja.

#### Scenario: Anulación
- **WHEN** un usuario con permiso VENTAS:ANULAR anula una venta de 2 unidades
- **THEN** la venta queda ANULADA, el stock aumenta en 2 y el correlativo sigue reservado

#### Scenario: Anulación con efectivo y caja abierta
- **WHEN** un cajero con sesión abierta anula una venta que tuvo 30.00 en efectivo
- **THEN** la venta queda ANULADA y su sesión registra un egreso de 30.00 con referencia a la anulación

### Requirement: Reporte diario de ventas
En modo REPORTE_DIARIO o AMBOS el sistema SHALL registrar por sede y fecha el total vendido desglosado por medio de pago (efectivo, Yape, tarjeta, a cuenta y los medios propios de la empresa) con observaciones. La suma del desglose MUST igualar el total. Los cierres de caja en modo REPORTE_DIARIO MUST sumar sus montos al reporte del día, creándolo si no existe, y cada aporte MUST quedar en el historial del reporte con su sesión de origen, en la fecha de apertura de esa sesión.

#### Scenario: Reporte cuadrado
- **WHEN** se registra un reporte del día con efectivo 800, Yape 350, tarjeta 200 y a cuenta 150
- **THEN** el sistema guarda el reporte con total 1500

#### Scenario: Reporte descuadrado
- **WHEN** se registra un total de 1500 con un desglose que suma 1450
- **THEN** el sistema rechaza el reporte indicando la diferencia de 50

#### Scenario: Reporte duplicado
- **WHEN** se registra un segundo reporte para la misma sede y fecha
- **THEN** el sistema rechaza el registro y permite corregir el existente con historial del cambio

#### Scenario: Reporte alimentado por el cierre de caja
- **WHEN** en modo REPORTE_DIARIO no existe reporte del día y se cierra una sesión de caja con ventas en efectivo calculadas de 1938.00 y Yape declarado de 594.00
- **THEN** se crea el reporte del día con efectivo 1938.00, Yape 594.00 y total 2532.00, y su historial indica la sesión de origen

### Requirement: Resumen de ventas
El sistema SHALL ofrecer un resumen por rango de fechas y sede con total vendido y total por medio de pago, combinando reportes diarios y ventas detalladas sin contar dos veces el mismo día cuando una sede usa ambos modos. Las ventas sin registro clasificadas en los cierres de caja MUST sumarse al efectivo del día y mostrarse por separado de las ventas registradas.

#### Scenario: Resumen en modo AMBOS
- **WHEN** una sede en modo AMBOS tiene ventas detalladas y además un reporte diario del mismo día
- **THEN** el resumen usa el reporte diario como total de ese día y muestra la diferencia con las ventas detalladas

#### Scenario: Resumen con ventas sin registro
- **WHEN** una sede en modo DETALLADO tiene en el día ventas registradas en efectivo por 1648.00 y un cierre que clasificó 290.00 como venta sin registro
- **THEN** el resumen del día muestra efectivo 1938.00, con 1648.00 registradas y 290.00 sin registro
