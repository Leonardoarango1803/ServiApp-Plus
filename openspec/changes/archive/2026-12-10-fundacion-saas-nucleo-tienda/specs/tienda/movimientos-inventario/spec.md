# Spec Delta

## Purpose

Registra toda entrada y salida de mercadería entre proveedores, almacenes, ubicaciones y clientes, deja un kárdex trazable por producto y permite cargar compras grandes de forma rápida.

## ADDED Requirements

### Requirement: Ingresos de mercadería
El sistema SHALL registrar ingresos con fecha, almacén destino, ubicación opcional, motivo (compra, devolución de cliente, inventario inicial, otro), documento de referencia y líneas de producto con cantidad y costo unitario. Un ingreso confirmado MUST aumentar el stock.

#### Scenario: Ingreso por compra
- **WHEN** se confirma un ingreso de 100 unidades de un producto al ALM-01 con costo 18.00
- **THEN** el stock del producto en ALM-01 aumenta en 100 y queda una entrada en su kárdex

### Requirement: Salidas de mercadería
El sistema SHALL registrar salidas con motivo (merma, consumo interno, devolución a proveedor, otro). Una salida MUST rechazarse si deja stock negativo, salvo que la empresa tenga habilitado el parámetro de stock negativo.

#### Scenario: Salida sin stock suficiente
- **WHEN** se registra una salida de 10 unidades de un producto con 4 unidades y el stock negativo está deshabilitado
- **THEN** el sistema rechaza la salida indicando el stock disponible

### Requirement: Transferencias entre almacenes y ubicaciones
El sistema SHALL registrar transferencias entre almacenes o entre ubicaciones de un mismo almacén, descontando del origen y sumando al destino en una sola operación atómica.

#### Scenario: Reposición de tienda
- **WHEN** se transfieren 20 unidades de ALM-01 Estante 4 a TIENDA
- **THEN** ALM-01 Estante 4 disminuye en 20, TIENDA aumenta en 20 y ambos kárdex reflejan el movimiento

### Requirement: Ajustes de inventario
El sistema SHALL registrar ajustes a partir de un conteo físico, guardando cantidad contada, cantidad del sistema, diferencia, motivo y usuario.

#### Scenario: Ajuste por conteo
- **WHEN** el conteo físico da 47 unidades y el sistema tiene 50
- **THEN** se registra un ajuste de -3 con motivo y el stock queda en 47

### Requirement: Kárdex
El sistema SHALL ofrecer el kárdex de cada producto por almacén y rango de fechas con cada movimiento, su tipo, cantidad, costo, saldo resultante, usuario y documento de origen. Los movimientos confirmados MUST NOT editarse ni eliminarse; solo pueden revertirse con un movimiento inverso.

#### Scenario: Reversión de ingreso
- **WHEN** se revierte un ingreso confirmado de 100 unidades
- **THEN** se crea un movimiento inverso de -100 que referencia al original y el original permanece intacto

### Requirement: Costo promedio
El sistema SHALL recalcular el costo promedio ponderado del producto con cada ingreso que tenga costo.

#### Scenario: Promedio tras dos compras
- **WHEN** un producto con 10 unidades a 10.00 recibe 10 unidades a 20.00
- **THEN** su costo promedio queda en 15.00

### Requirement: Ingreso masivo rápido
El sistema SHALL permitir registrar un ingreso con muchas líneas en una sola operación, desde una lista o un archivo CSV, identificando productos por código interno o código de barras. Las líneas MUST validarse individualmente y el ingreso solo se confirma si todas son válidas.

#### Scenario: Archivo con errores
- **WHEN** se carga un CSV de 200 líneas donde la línea 37 tiene un código inexistente
- **THEN** el sistema no confirma el ingreso y devuelve la lista de errores con número de línea y motivo

#### Scenario: Reenvío del mismo lote
- **WHEN** se envía dos veces el mismo ingreso masivo con la misma clave de idempotencia
- **THEN** el stock se incrementa una sola vez y la segunda respuesta devuelve el ingreso ya registrado
