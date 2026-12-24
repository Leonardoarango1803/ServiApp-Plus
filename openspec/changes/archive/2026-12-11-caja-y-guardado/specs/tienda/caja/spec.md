# Spec Delta

## Purpose

Controla el efectivo de cada punto de cobro de una sede: apertura con el fondo que quedó del día anterior, movimientos clasificados por naturaleza y cierre con arqueo, envío de lo guardado al fondo de guardado y monto que queda, para que la tienda sepa si su caja cuadra y cuánto vendió aunque no registre cada venta.

## ADDED Requirements

### Requirement: Cajas por sede
El sistema SHALL permitir definir cajas (puntos de cobro) por sede, con código único dentro de la sede, nombre y estado activo. Solo usuarios con CAJA:CONFIGURAR MUST poder crearlas o desactivarlas, y una caja con una sesión abierta MUST NOT desactivarse.

#### Scenario: Alta de caja
- **WHEN** un usuario con CAJA:CONFIGURAR crea la caja "CAJA-1" en la sede principal
- **THEN** la caja queda activa y disponible para abrir sesiones en esa sede

#### Scenario: Código repetido en la sede
- **WHEN** se intenta crear una segunda caja con el código "CAJA-1" en la misma sede
- **THEN** el sistema rechaza la operación con un error de conflicto

#### Scenario: Desactivar caja con sesión abierta
- **WHEN** se intenta desactivar una caja que tiene una sesión abierta
- **THEN** el sistema rechaza la operación indicando la sesión abierta

### Requirement: Apertura de sesión con fondo heredado
Un usuario con CAJA:OPERAR SHALL abrir una sesión en una caja activa declarando el fondo inicial; el sistema MUST proponer como fondo el monto que quedó en el último cierre de esa caja y registrar la diferencia de apertura si el declarado es distinto. Cada caja MUST tener como máximo una sesión abierta y cada usuario como máximo una por sede.

#### Scenario: Apertura con el fondo que quedó
- **WHEN** el último cierre de "CAJA-1" dejó 38.90 y el cajero abre declarando 38.90
- **THEN** la sesión queda ABIERTA con fondo 38.90 y sin diferencia de apertura

#### Scenario: Fondo distinto al que quedó
- **WHEN** el último cierre de "CAJA-1" dejó 38.90 y el cajero abre declarando 30.00
- **THEN** la sesión queda ABIERTA con fondo 30.00 y registra una diferencia de apertura de −8.90

#### Scenario: Primera apertura de la caja
- **WHEN** se abre por primera vez "CAJA-1" declarando 100.00
- **THEN** la sesión queda ABIERTA con fondo 100.00 y sin diferencia de apertura

#### Scenario: Caja ya abierta
- **WHEN** un segundo usuario intenta abrir "CAJA-1" mientras tiene una sesión abierta
- **THEN** el sistema rechaza la apertura indicando quién tiene la sesión abierta

#### Scenario: Usuario con otra sesión abierta
- **WHEN** un cajero con una sesión abierta en "CAJA-1" intenta abrir "CAJA-2" de la misma sede
- **THEN** el sistema rechaza la apertura indicando la sesión que ya tiene abierta

### Requirement: Modo de caja por usuario o compartida
El parámetro MODO_CAJA SHALL definir por sede a qué sesión van las operaciones. Con POR_USUARIO, cada operación va a la sesión abierta de quien la realiza. Con COMPARTIDA, un usuario sin sesión propia MUST usar la caja que indique o, si no indica, la única sesión abierta de la sede.

#### Scenario: Venta de un vendedor en caja compartida
- **WHEN** la sede está en COMPARTIDA con una sola sesión abierta y un vendedor sin sesión propia registra una venta en efectivo
- **THEN** el ingreso se registra en esa sesión a nombre del vendedor

#### Scenario: Caja compartida sin caja determinable
- **WHEN** la sede está en COMPARTIDA con dos sesiones abiertas y un vendedor sin sesión propia registra una venta en efectivo sin indicar la caja
- **THEN** el sistema rechaza la venta pidiendo indicar la caja

#### Scenario: Caja por usuario
- **WHEN** la sede está en POR_USUARIO y un vendedor sin sesión propia registra una venta en efectivo
- **THEN** la venta se trata como hecha sin sesión de caja

### Requirement: Movimientos automáticos de efectivo
Las ventas y las anulaciones de ventas pagadas en efectivo, y las demás operaciones que otros módulos registren en caja, SHALL registrarse automáticamente como ingresos o egresos en la sesión que corresponda según MODO_CAJA, con referencia a la operación de origen. Los pagos con otros medios MUST registrarse solo como información de la sesión. Un medio de pago cuenta como efectivo según su atributo en la lista de medios de pago.

#### Scenario: Venta en efectivo con sesión abierta
- **WHEN** un cajero con sesión abierta y fondo 100.00 registra una venta de 50.00 pagada con 30.00 en efectivo y 20.00 por Yape
- **THEN** la sesión registra un ingreso de efectivo de 30.00 con referencia a la venta, el efectivo esperado pasa a 130.00 y el resumen muestra Yape 20.00

#### Scenario: Anulación de una venta en efectivo
- **WHEN** el cajero anula una venta que tuvo 30.00 en efectivo
- **THEN** su sesión abierta registra un egreso de 30.00 con referencia a la anulación

### Requirement: Caja obligatoria
Cuando el parámetro CAJA_OBLIGATORIA está activo para la sede, el sistema SHALL rechazar las ventas, anulaciones y demás operaciones que muevan efectivo si no se puede determinar una sesión abierta según MODO_CAJA. Con el parámetro inactivo, la operación MUST registrarse sin sesión de caja.

#### Scenario: Venta en efectivo sin caja abierta
- **WHEN** CAJA_OBLIGATORIA está activo y un usuario sin sesión abierta registra una venta con pago en efectivo en una sede POR_USUARIO
- **THEN** el sistema rechaza la venta con el código CAJA_NO_ABIERTA

#### Scenario: Venta solo con Yape sin caja abierta
- **WHEN** CAJA_OBLIGATORIA está activo y un usuario sin sesión abierta registra una venta pagada íntegramente por Yape
- **THEN** la venta se registra porque no mueve efectivo

#### Scenario: Caja no obligatoria
- **WHEN** CAJA_OBLIGATORIA está inactivo y un usuario sin sesión abierta registra una venta en efectivo
- **THEN** la venta se registra sin asociarse a ninguna sesión de caja

### Requirement: Categorías de movimientos con naturaleza
Los movimientos manuales SHALL clasificarse con categorías configurables por la empresa en las listas de egresos e ingresos de caja, cada una con naturaleza fija. Para egresos: GASTO, GASTO_FINANCIERO, PAGO_PERSONAL, ADELANTO_PERSONAL, COMPRA_MERCADERIA, FINANCIAMIENTO, TRASLADO o RETIRO_DUENO; para ingresos: FINANCIAMIENTO o TRASLADO. Una categoría con movimientos MUST NOT cambiar de naturaleza.

#### Scenario: Categoría propia
- **WHEN** la empresa agrega la categoría de egreso "Cebada para la casa" con naturaleza GASTO
- **THEN** la categoría queda disponible para registrar egresos y se reporta como gasto

#### Scenario: Categoría sin naturaleza
- **WHEN** se intenta agregar una categoría de egreso sin naturaleza o con una naturaleza no permitida
- **THEN** el sistema rechaza la categoría con un error de validación

#### Scenario: Cambio de naturaleza con movimientos
- **WHEN** se intenta cambiar a GASTO la naturaleza de una categoría COMPRA_MERCADERIA que ya tiene movimientos
- **THEN** el sistema rechaza el cambio

#### Scenario: Gastos del cuaderno por naturaleza
- **WHEN** en un día se registran pago a Leonardo 280.00 (PAGO_PERSONAL), adelanto a Ángel 50.00 (ADELANTO_PERSONAL), encomienda, cebada, gaseosa, luz y agua y menú por 69.00 (GASTO), interés a la Sra. Lucy 100.00 (GASTO_FINANCIERO) y 100.00 guardados para la meta de la casa (TRASLADO)
- **THEN** la sesión suma egresos por 599.00, de los cuales 449.00 se reportan como gasto del negocio

### Requirement: Movimientos manuales de efectivo
Quien opera una sesión abierta SHALL registrar ingresos y egresos manuales de efectivo con categoría, monto positivo y motivo obligatorio. Los egresos PAGO_PERSONAL MAY indicar el empleado y los ADELANTO_PERSONAL MUST indicarlo. En modo DETALLADO o AMBOS, un egreso MUST NOT superar el efectivo esperado de la sesión; en REPORTE_DIARIO las ventas no se registran y el efectivo del cajón solo se conoce al contarlo.

#### Scenario: Pago a personal
- **WHEN** el cajero registra un egreso de 280.00 en la categoría "Pago de personal" indicando al empleado Leonardo
- **THEN** la sesión registra el egreso con naturaleza PAGO_PERSONAL y la referencia al empleado

#### Scenario: Adelanto sin empleado
- **WHEN** el cajero intenta registrar un egreso de naturaleza ADELANTO_PERSONAL sin indicar el empleado
- **THEN** el sistema rechaza el egreso con un error de validación del empleado

#### Scenario: Préstamo recibido en efectivo
- **WHEN** el cajero registra un ingreso de 1000.00 en la categoría "Préstamo recibido" con motivo "Préstamo de Leo para compras"
- **THEN** el efectivo esperado aumenta en 1000.00 y el ingreso se reporta como FINANCIAMIENTO, no como venta

#### Scenario: Egreso mayor al efectivo
- **WHEN** en modo DETALLADO el cajero intenta registrar un egreso de 200.00 con efectivo esperado de 130.00
- **THEN** el sistema rechaza el egreso indicando el efectivo disponible

### Requirement: Separación al fondo de guardado durante el día
Quien opera una sesión abierta SHALL poder separar efectivo hacia el fondo de guardado de la sede, opcionalmente a un apartado. El sistema MUST registrar un egreso de naturaleza TRASLADO en la sesión y, en la misma operación, la entrada correspondiente en el fondo.

#### Scenario: Aporte diario a la meta
- **WHEN** el cajero separa 100.00 hacia el apartado "Casa semana 1" durante el día
- **THEN** el efectivo esperado de la sesión baja en 100.00 y el apartado aumenta en 100.00

### Requirement: Cierre con arqueo
El titular de la sesión, o un usuario con CAJA:SUPERVISAR, SHALL cerrar la sesión declarando el efectivo contado (opcionalmente por denominación), los totales de los demás medios de pago y observaciones. En modo DETALLADO o AMBOS el sistema MUST calcular la diferencia contra el esperado y exigir justificación si un faltante supera TOLERANCIA_CAJA. Una sesión cerrada MUST NOT recibir movimientos.

#### Scenario: Caja cuadrada
- **WHEN** en una sede en modo DETALLADO se cierra una sesión con efectivo esperado 130.00 declarando 130.00 contados
- **THEN** la sesión queda CERRADA con diferencia 0.00

#### Scenario: Faltante dentro de la tolerancia
- **WHEN** TOLERANCIA_CAJA es 5.00 y se cierra una sesión con esperado 130.00 declarando 127.00
- **THEN** la sesión queda CERRADA con un faltante de 3.00 sin requerir justificación

#### Scenario: Faltante fuera de la tolerancia
- **WHEN** TOLERANCIA_CAJA es 5.00 y se intenta cerrar una sesión con esperado 130.00 declarando 110.00 sin justificación
- **THEN** el sistema rechaza el cierre indicando un faltante de 20.00 y que la justificación es obligatoria

#### Scenario: Conteo por denominación
- **WHEN** se cierra declarando 1 billete de 100, 1 billete de 20 y 2 monedas de 5
- **THEN** el sistema calcula 130.00 contados y guarda el desglose con la sesión

#### Scenario: Movimiento en sesión cerrada
- **WHEN** se intenta registrar un movimiento en una sesión CERRADA
- **THEN** el sistema rechaza el movimiento

### Requirement: Sobrante como venta sin registro
En modo DETALLADO o AMBOS, al cerrar con sobrante el usuario SHALL poder clasificarlo como "venta sin registro"; el monto MUST sumarse a las ventas en efectivo del día de la sede, separado de las ventas registradas. Sin esa clasificación, el sobrante queda como diferencia de arqueo.

#### Scenario: Ventas sin guía
- **WHEN** una sesión con fondo 10.40, ventas registradas en efectivo por 1648.00 y egresos por 309.50 se cierra declarando 1638.90 y clasificando el sobrante como venta sin registro
- **THEN** la sesión queda CERRADA con un sobrante de 290.00 clasificado como venta sin registro y diferencia de arqueo 0.00

#### Scenario: Sobrante no clasificado
- **WHEN** se cierra con un sobrante de 15.00 sin clasificarlo
- **THEN** la sesión queda CERRADA con una diferencia de arqueo de +15.00 que no se suma a las ventas

### Requirement: Cuadre en modo reporte diario
En una sede en modo REPORTE_DIARIO, el cierre SHALL calcular las ventas en efectivo como contado + egresos − fondo − ingresos que no son venta (manuales o registrados por otros módulos, como cobros), y MUST sumar ese monto y los totales declarados de los demás medios al reporte diario de la sede en la fecha de apertura de la sesión, creándolo si no existe y dejando historial. En este modo no hay diferencia de arqueo.

#### Scenario: Cuadre del cuaderno
- **WHEN** en modo REPORTE_DIARIO una sesión con fondo 10.40 y egresos de 296.00 y 13.50 se cierra declarando 1638.90 en efectivo y 594.00 por Yape
- **THEN** el cierre calcula ventas en efectivo de 1938.00 y el reporte diario de ese día queda con efectivo 1938.00, Yape 594.00 y total 2532.00

#### Scenario: Segundo cierre del mismo día
- **WHEN** en modo REPORTE_DIARIO se cierra una segunda sesión de la sede el mismo día con 300.00 de ventas en efectivo calculadas
- **THEN** el reporte diario de ese día suma 300.00 al efectivo y registra el cambio en su historial

#### Scenario: Préstamo no cuenta como venta
- **WHEN** en modo REPORTE_DIARIO una sesión con fondo 0.00 y un ingreso manual de 1000.00 de préstamo se cierra declarando 1500.00
- **THEN** el cierre calcula ventas en efectivo de 500.00

### Requirement: Guardado al cierre y monto que queda
Al cerrar, el usuario SHALL poder indicar el monto a guardar, repartido opcionalmente entre apartados del fondo de guardado; el sistema MUST registrarlo como egreso TRASLADO después del arqueo y como entrada en el fondo, y el monto que queda (contado − guardado, no negativo) MUST proponerse como fondo de la siguiente apertura.

#### Scenario: Guardado y queda
- **WHEN** se cierra declarando 1141.90 contados y 1100.00 para guardar
- **THEN** la sesión registra el traslado de 1100.00, el fondo de guardado aumenta en 1100.00, quedan 41.90 y la siguiente apertura de esa caja propone un fondo de 41.90

#### Scenario: Guardado repartido entre apartados
- **WHEN** se cierra guardando 1100.00 con 100.00 para el apartado "Casa semana 1" y el resto sin apartado
- **THEN** el apartado aumenta en 100.00 y el saldo general del fondo aumenta en 1000.00

#### Scenario: Guardado mayor al contado
- **WHEN** se intenta guardar 1200.00 de 1141.90 contados
- **THEN** el sistema rechaza el cierre indicando que lo guardado supera el efectivo contado

### Requirement: Consulta de sesiones
El sistema SHALL permitir consultar una sesión con su fondo, movimientos, efectivo esperado, resumen por medio de pago y por naturaleza, arqueo, guardado y monto que queda. Con CAJA:VER el usuario MUST ver solo sus sesiones; con CAJA:SUPERVISAR, las de todos los usuarios de la sede, filtrando por caja, usuario, estado y fechas. Solo GASTO, GASTO_FINANCIERO y PAGO_PERSONAL MUST sumarse como gasto del negocio.

#### Scenario: Resumen por naturaleza
- **WHEN** se consulta una sesión con egresos de 296.00 en pago de personal, 13.50 en gasto y 1600.00 guardados
- **THEN** el resumen muestra PAGO_PERSONAL 296.00, GASTO 13.50 y TRASLADO 1600.00, sin sumar el traslado a los gastos

#### Scenario: Cajero consulta sesión ajena
- **WHEN** un cajero sin CAJA:SUPERVISAR consulta la sesión de otro cajero
- **THEN** el sistema responde acceso denegado

#### Scenario: Supervisor revisa los cierres del día
- **WHEN** un supervisor consulta las sesiones cerradas de la sede en la fecha de hoy
- **THEN** obtiene cada sesión con su usuario, esperado, contado, diferencia y monto que queda
