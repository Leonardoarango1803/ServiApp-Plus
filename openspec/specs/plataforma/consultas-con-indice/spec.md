# plataforma/consultas-con-indice Specification

## Purpose
Mantiene rápidas las consultas de todos los días aunque la tienda acumule años de ventas, en empresas nuevas y en las que ya existen.

## Requirements

### Requirement: Consultas diarias con índice
Las consultas que se repiten en la operación diaria MUST poder resolverse con un índice que empiece por la columna buscada, sin recorrer la tabla entera: líneas y pagos de una venta, líneas de una devolución, ventas de un cliente, kárdex de un movimiento, códigos de barras de un producto, compras de una recepción y sesiones vigentes de un usuario.

#### Scenario: Líneas de una venta
- **WHEN** se piden las líneas de una venta en una empresa con muchas ventas
- **THEN** la base las encuentra con el índice por venta, sin leer las líneas de las demás

#### Scenario: Últimas ventas de un cliente
- **WHEN** la mesa de ayuda pide las cinco últimas ventas de un cliente
- **THEN** la base usa el índice por cliente y fecha

#### Scenario: Cerrar las sesiones de una persona
- **WHEN** una persona cambia su contraseña
- **THEN** la base encuentra sus sesiones vigentes con el índice por usuario

### Requirement: Índices en empresas que ya existen
Al actualizar, el sistema SHALL agregar los índices a la base de cada empresa ya creada, sin cambiar sus datos. Una empresa nueva MUST nacer con ellos.

#### Scenario: Empresa con ventas anteriores
- **WHEN** se actualiza una empresa que ya tiene ventas y movimientos de inventario
- **THEN** su base queda con los índices y con las mismas filas que antes

#### Scenario: Empresa nueva
- **WHEN** se aprovisiona una empresa después de la actualización
- **THEN** su base ya tiene los índices
