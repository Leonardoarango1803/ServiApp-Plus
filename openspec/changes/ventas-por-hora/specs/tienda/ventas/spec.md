# tienda/ventas

## ADDED Requirements

### Requirement: Ventas por hora en el resumen
El resumen de ventas SHALL mostrar, por cada hora de Lima (0 a 23) con ventas detalladas no anuladas o devoluciones, el total neto, el número de ventas y el monto devuelto. En un rango de varios días, cada hora suma la de todos los días. MUST respetar los mismos filtros de fechas, sede y canal que el resumen, y las sedes del usuario.

#### Scenario: Un día con ventas en dos horas
- **WHEN** en el día se venden 40.00 a las 09:10, 60.00 a las 09:59 y 25.00 a las 18:00
- **THEN** el resumen muestra la hora 9 con 100.00 y 2 ventas, y la hora 18 con 25.00 y 1 venta

#### Scenario: Hora de Lima
- **WHEN** se registra una venta de 30.00 a las 23:30 de Lima del 2027-03-10
- **THEN** el resumen del 2027-03-10 la muestra en la hora 23, y el del 2027-03-11 no la muestra

#### Scenario: Devolución en otra hora
- **WHEN** a las 10:00 se vende 80.00 y a las 16:00 se devuelven 30.00 de esa venta
- **THEN** la hora 10 muestra 80.00 y 1 venta, y la hora 16 muestra −30.00, 0 ventas y 30.00 devueltos

#### Scenario: Venta anulada
- **WHEN** se anula una venta de 50.00 registrada a las 11:00
- **THEN** la hora 11 no la cuenta en su total ni en su número de ventas

#### Scenario: Varios días
- **WHEN** a las 12:00 se venden 20.00 un día y 35.00 al día siguiente, y se pide el resumen de los dos días
- **THEN** la hora 12 muestra 55.00 y 2 ventas

#### Scenario: Usuario de una sede
- **WHEN** un usuario con acceso solo a la sede Norte pide el resumen, y a las 15:00 vendieron la sede Centro y la sede Norte
- **THEN** la hora 15 solo cuenta lo vendido en Norte

### Requirement: Ventas sin hora en el resumen
El resumen SHALL informar la parte del total que no tiene hora, igual al total del resumen menos la suma de sus horas. MUST NOT repartirla ni estimar su hora.

#### Scenario: Tienda que anota el total del día
- **WHEN** una sede en modo REPORTE_DIARIO declara 420.00 y no tiene ventas detalladas
- **THEN** el resumen no trae horas y muestra 420.00 sin hora

#### Scenario: Ventas sin registro
- **WHEN** en el día hay ventas detalladas por 1648.00 y 290.00 clasificados como venta sin registro
- **THEN** las horas suman 1648.00 y quedan 290.00 sin hora

#### Scenario: Reporte diario y ventas detalladas
- **WHEN** una sede en modo AMBOS tiene ventas detalladas por 300.00 y un reporte diario de 380.00 del mismo día
- **THEN** las horas suman 300.00 y quedan 80.00 sin hora
