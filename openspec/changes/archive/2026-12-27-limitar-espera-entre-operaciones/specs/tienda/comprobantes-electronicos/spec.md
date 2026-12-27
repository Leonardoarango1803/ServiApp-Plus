## ADDED Requirements

### Requirement: Respuesta del proveedor siempre guardada
El tiempo máximo de espera entre operaciones MUST NOT cancelar el registro de la respuesta del proveedor al envío de un comprobante, un resumen o una baja. La consulta de un ticket SHALL poder cortarse y repetirse.

#### Scenario: Rechazo con la venta ocupada
- **WHEN** el proveedor rechaza un comprobante y los datos de su venta están ocupados más de 10 segundos
- **THEN** al liberarse, el comprobante queda rechazado y no se vuelve a enviar
