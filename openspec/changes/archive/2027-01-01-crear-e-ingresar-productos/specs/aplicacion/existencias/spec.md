# aplicacion/existencias Specification

## Purpose
Permite que el stock del sistema sea el que hay en la tienda: registrar lo que llega, llevarlo a donde se vende y corregir lo que no cuadra.

## ADDED Requirements

### Requirement: Ingresar mercadería
Una persona con `INVENTARIO:INGRESAR` SHALL poder ingresar varios productos en una sola operación, buscándolos o con el lector. Cada lectura MUST sumar uno. El destino por defecto MUST ser la tienda de la sede que se ve en la pantalla. El ingreso se registra completo o no se registra, y un error MUST señalar la línea.

#### Scenario: Tres lecturas seguidas
- **WHEN** se lee dos veces el arroz y una el aceite
- **THEN** la lista tiene 2 de arroz y 1 de aceite

#### Scenario: Código desconocido
- **WHEN** se lee un código que no existe
- **THEN** la aplicación lo dice, la lista no cambia y, con permiso, ofrece crear el producto con ese código

#### Scenario: Lectura dentro de un campo
- **WHEN** se lee un código con el cursor en la cantidad, el costo o la guía
- **THEN** la lista no se registra

#### Scenario: Costo dudoso
- **WHEN** se escribe "1,500" como costo
- **THEN** la aplicación no adivina si es 1500 o 1.50 y pide escribirlo de otra forma

#### Scenario: Recargar la página
- **WHEN** se recarga con 30 productos en la lista
- **THEN** los 30 siguen ahí

### Requirement: Ingresar por tabla
Un producto con variantes SHALL poder ingresarse en una tabla con una casilla por variante. El teclado MUST pasar de una casilla a otra.

#### Scenario: Llega un surtido
- **WHEN** se escribe 5 en M negro y 3 en L blanco
- **THEN** se agregan esas dos líneas, y las casillas vacías no

### Requirement: Registrar una sola vez
Un ingreso, un paso a la tienda o un conteo MUST registrarse una sola vez aunque se toque dos veces, se corte la conexión o se recargue la página. Mientras no se sepa si se registró, la aplicación MUST NOT permitir cambiarlo ni enviar otro igual por error.

#### Scenario: Se pierde la respuesta
- **WHEN** el ingreso de 10 unidades se registra y la respuesta no llega
- **THEN** la aplicación ofrece comprobarlo, y el stock sube 10, no 20

#### Scenario: Otra persona usa la misma pestaña
- **WHEN** Ana sale con un ingreso sin respuesta, entra Luis y después vuelve Ana
- **THEN** Luis no lo ve, y Ana todavía puede comprobarlo

#### Scenario: Conteo sin respuesta y una venta después
- **WHEN** el conteo no llegó, se venden 3 y después se toca "Comprobar"
- **THEN** la aplicación no lo registra y pide contar otra vez

### Requirement: Pasar a la tienda
Una persona con `INVENTARIO:TRANSFERIR` SHALL poder pasar mercadería entre almacenes de la sede. La aplicación MUST mostrar cuánto hay en el origen y MUST NOT dejar pasar más.

#### Scenario: Del depósito a la tienda
- **WHEN** hay 20 en el depósito y se pasan 12
- **THEN** quedan 8 en el depósito y 12 más en la tienda

### Requirement: Contar
Una persona con `INVENTARIO:AJUSTAR` SHALL poder contar. La aplicación MUST NOT mostrar lo que dice el sistema antes de que escriba lo contado. Si hay diferencia, MUST pedir el motivo. Si el stock cambió después de comparar, MUST pedir contar de nuevo ese producto.

#### Scenario: Faltan tres
- **WHEN** el sistema tiene 50 y se cuentan 47
- **THEN** la aplicación dice que faltan 3, pide el motivo y el stock queda en 47

#### Scenario: Venta durante el conteo
- **WHEN** se vende una unidad después de comparar y antes de guardar
- **THEN** la aplicación no guarda y pide contar de nuevo ese producto

### Requirement: Ver y corregir movimientos
La ficha SHALL mostrar los movimientos del producto en la sede a quien tiene `ALMACENES:VER`, y los de sus sedes a los demás, diciéndolo, con fecha, cantidad y saldo. Con `INVENTARIO:REVERTIR`, MUST permitir revertir una sola vez lo que se registró a mano. Lo que viene de una venta o un traslado MUST NOT ofrecer revertirse aquí. Si el movimiento viene de la recepción de una compra, la aplicación MUST NOT revertirlo y MUST decir por qué.

#### Scenario: Ingreso equivocado
- **WHEN** se ingresaron 100 en lugar de 10 y se revierte
- **THEN** el stock vuelve a como estaba, y los dos movimientos quedan a la vista

#### Scenario: Movimiento de una venta
- **WHEN** se mira un movimiento que viene de una venta
- **THEN** no hay opción de revertirlo

### Requirement: Dónde está
La ficha SHALL mostrar en qué almacenes de la sede está el producto y si hay en otras sedes. Lo que está en un estante de la tienda MUST señalarse como no disponible para vender.

#### Scenario: Solo en el depósito
- **WHEN** no hay en la tienda y hay 15 en el depósito
- **THEN** la ficha lo dice y, con permiso, ofrece pasarlos a la tienda
