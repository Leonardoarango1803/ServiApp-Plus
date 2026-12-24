# Spec Delta

## Purpose

Registra los ingresos por ventas de forma flexible: desde el simple reporte del total vendido en el día, separado por medio de pago, hasta la venta detallada producto por producto que descuenta el inventario.

## ADDED Requirements

### Requirement: Modo de registro de ventas
Cada empresa (o sede) SHALL configurar su modo de ventas: REPORTE_DIARIO, DETALLADO o AMBOS. El sistema MUST aceptar solo los tipos de registro permitidos por el modo vigente.

#### Scenario: Modo solo reporte diario
- **WHEN** una empresa en modo REPORTE_DIARIO intenta registrar una venta detallada
- **THEN** el sistema rechaza la operación indicando el modo configurado

### Requirement: Reporte diario de ventas
En modo REPORTE_DIARIO o AMBOS el sistema SHALL registrar por sede y fecha el total vendido desglosado por medio de pago (efectivo, Yape, tarjeta, a cuenta y los medios propios de la empresa) con observaciones. La suma del desglose MUST igualar el total.

#### Scenario: Reporte cuadrado
- **WHEN** se registra un reporte del día con efectivo 800, Yape 350, tarjeta 200 y a cuenta 150
- **THEN** el sistema guarda el reporte con total 1500

#### Scenario: Reporte descuadrado
- **WHEN** se registra un total de 1500 con un desglose que suma 1450
- **THEN** el sistema rechaza el reporte indicando la diferencia de 50

#### Scenario: Reporte duplicado
- **WHEN** se registra un segundo reporte para la misma sede y fecha
- **THEN** el sistema rechaza el registro y permite corregir el existente con historial del cambio

### Requirement: Venta detallada
En modo DETALLADO o AMBOS el sistema SHALL registrar ventas con número correlativo por sede, fecha y hora, cliente opcional, líneas (producto, cantidad, precio unitario, descuento manual) y uno o varios pagos. Al confirmarse MUST descontar el stock del almacén configurado para la venta.

#### Scenario: Venta con pago mixto
- **WHEN** se confirma una venta de 2 martillos a 25.00 pagada con 30.00 en efectivo y 20.00 por Yape
- **THEN** la venta queda con total 50.00, el stock de la tienda baja en 2 y se asigna el siguiente correlativo

#### Scenario: Pago incompleto
- **WHEN** los pagos suman menos que el total y ninguno es "a cuenta"
- **THEN** el sistema rechaza la venta indicando el saldo pendiente

#### Scenario: Stock insuficiente en tienda
- **WHEN** se intenta vender un producto sin stock en TIENDA y el stock negativo está deshabilitado
- **THEN** el sistema rechaza la línea e informa en qué almacenes hay stock

### Requirement: Registro básico de clientes
El sistema SHALL permitir registrar clientes con tipo y número de documento (DNI, RUC u otro), nombre y teléfono, únicos por documento dentro de la empresa, para asociarlos a ventas.

#### Scenario: Cliente nuevo desde la venta
- **WHEN** se registra un cliente con DNI 45678912 durante una venta
- **THEN** el cliente queda disponible para futuras ventas de la empresa

### Requirement: Ventas a cuenta
Un pago "a cuenta" SHALL exigir un cliente identificado y registrar el saldo pendiente de ese cliente.

#### Scenario: Venta a cuenta sin cliente
- **WHEN** se registra un pago a cuenta sin cliente
- **THEN** el sistema rechaza la venta indicando que el cliente es obligatorio

### Requirement: Anulación de ventas
El sistema SHALL permitir anular una venta detallada con motivo y usuario autorizado; la anulación MUST devolver el stock y conservar la venta original marcada como ANULADA. El correlativo MUST NOT reutilizarse.

#### Scenario: Anulación
- **WHEN** un usuario con permiso VENTAS:ANULAR anula una venta de 2 unidades
- **THEN** la venta queda ANULADA, el stock aumenta en 2 y el correlativo sigue reservado

### Requirement: Resumen de ventas
El sistema SHALL ofrecer un resumen por rango de fechas y sede con total vendido y total por medio de pago, combinando reportes diarios y ventas detalladas sin contar dos veces el mismo día cuando una sede usa ambos modos.

#### Scenario: Resumen en modo AMBOS
- **WHEN** una sede en modo AMBOS tiene ventas detalladas y además un reporte diario del mismo día
- **THEN** el resumen usa el reporte diario como total de ese día y muestra la diferencia con las ventas detalladas
