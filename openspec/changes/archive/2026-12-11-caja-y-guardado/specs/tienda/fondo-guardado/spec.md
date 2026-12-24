# Spec Delta

## Purpose

Lleva el dinero que la tienda separa de las ventas y guarda en el negocio hasta usarlo: su saldo, los apartados con metas de ahorro y cada salida (depósito, pago de mercadería, gasto o retiro del dueño), para saber siempre cuánto hay guardado y adónde fue.

## ADDED Requirements

### Requirement: Fondo de guardado por sede
Cada sede SHALL tener un fondo de guardado con saldo general y apartados. Su saldo MUST ser la suma de entradas menos salidas, y ni el saldo general ni el de un apartado MUST quedar negativos. Las entradas MUST provenir de separaciones y guardados de la caja o de ingresos manuales con categoría.

#### Scenario: Guardado de varios días
- **WHEN** los cierres del 30/08 y del 31/08 guardan 2050.00 y 650.00 sin apartado
- **THEN** el saldo general del fondo es 2700.00 con las dos entradas y su sesión de origen

#### Scenario: Salida mayor al saldo
- **WHEN** se intenta sacar 3000.00 de un fondo con saldo general de 2700.00
- **THEN** el sistema rechaza la salida indicando el saldo disponible

### Requirement: Salidas del fondo
Un usuario con CAJA:OPERAR SHALL registrar salidas del saldo general o de un apartado con categoría de egreso (y su naturaleza), monto, fecha, responsable y motivo. Los depósitos MUST registrar además el banco y el número de operación, y los pagos de mercadería MAY registrar el proveedor.

#### Scenario: Depósitos por partes
- **WHEN** de un saldo de 2700.00 Melany deposita 2000.00 con su número de operación y otra persona deposita 700.00
- **THEN** el fondo registra dos salidas TRASLADO con responsable, banco y número de operación, y su saldo queda en 0.00

#### Scenario: Pago de mercadería a crédito
- **WHEN** se pagan 800.00 del fondo a un proveedor por mercadería que se compró a cuenta
- **THEN** se registra una salida COMPRA_MERCADERIA con el nombre del proveedor y el saldo baja en 800.00

#### Scenario: Depósito sin número de operación
- **WHEN** se registra un depósito sin número de operación
- **THEN** el sistema rechaza la salida con un error de validación

### Requirement: Apartados con meta de ahorro
El sistema SHALL permitir crear apartados con nombre, monto meta opcional y fecha objetivo opcional. Para un apartado con meta y fecha, MUST informar lo acumulado, el avance y el aporte sugerido por día: lo que falta dividido entre los días que restan hasta la fecha objetivo, incluido el día de hoy.

#### Scenario: Aporte sugerido
- **WHEN** el lunes se crea el apartado "Casa semana 1" con meta 500.00 y fecha objetivo el viernes de esa semana
- **THEN** el apartado muestra acumulado 0.00, avance 0 % y aporte sugerido de 100.00 por día

#### Scenario: Meta cumplida
- **WHEN** el apartado "Casa semana 1" recibe 100.00 de lunes a viernes
- **THEN** el apartado muestra acumulado 500.00, avance 100 % y la meta como cumplida

#### Scenario: Retiro del dueño al cumplir la meta
- **WHEN** el dueño se lleva los 500.00 del apartado cumplido
- **THEN** se registra una salida RETIRO_DUENO del apartado, su saldo queda en 0.00 y el apartado se cierra

### Requirement: Traspaso entre apartados
Un usuario con CAJA:OPERAR SHALL traspasar saldo entre el saldo general y un apartado, o entre apartados, sin que cambie el saldo total del fondo.

#### Scenario: Completar una meta con el saldo general
- **WHEN** el apartado "Casa semana 1" tiene 400.00 y se traspasan 100.00 desde el saldo general
- **THEN** el apartado queda con 500.00, el saldo general baja en 100.00 y el saldo total no cambia

### Requirement: Consulta del fondo
Un usuario con CAJA:VER SHALL consultar el saldo general, cada apartado y los movimientos del fondo por rango de fechas, con un resumen de salidas por naturaleza. Así se ve cuánto de lo guardado fue al banco, a proveedores, a gastos y al dueño.

#### Scenario: Adónde fue lo guardado
- **WHEN** se consulta un mes en que salieron del fondo 5000.00 en depósitos, 1200.00 en mercadería, 300.00 en gastos y 2000.00 al dueño
- **THEN** el resumen muestra TRASLADO 5000.00, COMPRA_MERCADERIA 1200.00, GASTO 300.00 y RETIRO_DUENO 2000.00
