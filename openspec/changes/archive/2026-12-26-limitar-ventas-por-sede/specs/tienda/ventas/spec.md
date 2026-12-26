## ADDED Requirements

### Requirement: Consumos, reportes y claves de otra sede
Un usuario sin acceso a la sede de un consumo del personal o de un reporte diario MUST recibir 403 `SEDE_NO_PERMITIDA` al anularlo o corregirlo, sin que cambien el consumo, el cargo del empleado ni el reporte. Repetir una `Idempotency-Key` usada en una venta de otra sede MUST responder lo mismo y MUST NOT mostrar esa venta.

#### Scenario: Corregir el reporte de otra tienda
- **WHEN** un usuario de NORTE corrige el reporte diario de CENTRO
- **THEN** recibe 403, y el reporte conserva sus montos y su historial

#### Scenario: Anular un consumo de otra tienda
- **WHEN** un usuario de NORTE anula un consumo del personal de CENTRO
- **THEN** recibe 403 y el empleado conserva el descuento

### Requirement: Modo de ventas de toda la empresa
Cambiar el modo de ventas sin indicar una sede SHALL exigir acceso a todas las sedes, también desde la configuración de parámetros. Sin él MUST responder 403 `SEDE_NO_PERMITIDA` sin guardar nada. Cambiarlo en una sede propia sigue exigiendo solo el permiso.

#### Scenario: Cambio para toda la empresa desde una tienda
- **WHEN** un usuario de NORTE cambia el modo de ventas sin indicar sede
- **THEN** recibe 403 y las demás tiendas siguen registrando ventas como antes
