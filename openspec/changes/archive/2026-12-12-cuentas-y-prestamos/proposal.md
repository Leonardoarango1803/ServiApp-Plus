# Propuesta: cuentas-y-prestamos

## Why

El dinero de la tienda no vive solo en la caja y en el fondo de guardado:

- **Cuentas:** lo que se vende por Yape llega a la cuenta del banco, lo que se cobra con tarjeta lo abona el POS días después y descontando su comisión, y lo guardado se deposita al banco por partes. Hoy el sistema registra el medio de pago de cada venta y el banco de cada depósito, pero nadie sabe cuánto hay en el banco ni si lo abonado por el POS cuadra.
- **Préstamos:** la tienda se financia con préstamos de bancos, cajas y personas, y a veces presta a otros. Se pactan de muchas formas:
  - La Sra. Lucy presta 5000.00 y el dueño le paga 100.00 de interés por cada mes que no le devuelve el capital. El interés no descuenta del capital. Si el dueño devuelve los 5000.00 el día 15, decide en ese momento si paga el mes completo, la parte proporcional o nada.
  - Otra persona presta 5000.00 al 5 % mensual sobre lo que se le debe.
  - Un prestamista da 1000.00 y se le devuelven 1200.00 en 10 cuotas semanales.
  - El banco entrega su cronograma de cuotas, o se conoce la tasa y el número de cuotas y hay que calcularlo.

Hoy el interés de la Sra. Lucy se anota como un egreso suelto de la caja ("Interés de préstamo") y el préstamo como un ingreso "Préstamo recibido". No queda cuánto se debe, cuándo vence la próxima cuota, cuánto se pagó en intereses ni en qué compra se usó el dinero. `caja-y-guardado` y `compras` dejaron estos puntos para Finanzas.

Los gastos fijos, los servicios básicos y los alquileres (incluido el subarriendo) quedan para un cambio posterior.

## What Changes

- **Módulo nuevo `FINANZAS`** (depende de `VENTAS`). Permisos:
  - `FINANZAS:VER`: cuentas, préstamos y posición de dinero.
  - `FINANZAS:OPERAR`: movimientos y traslados de cuentas, liquidaciones de tarjeta, pagos y cobros de préstamos.
  - `FINANZAS:GESTIONAR`: crear y editar cuentas y préstamos, asociar medios de pago, ajustar saldos al extracto, reprogramar y anular.
- **Cuentas de dinero:**
  - Tipos BANCO, BILLETERA (Yape, Plin), TARJETA (el POS, que abona días después) y OTRA. Cada una lleva entidad (lista configurable), número, sede opcional y saldo inicial con fecha. Solo soles.
  - **Saldo automático:** cada medio de pago que no es efectivo, a cuenta ni planilla se asocia a una cuenta por sede. Las ventas detalladas, sus anulaciones, los cobros de cuentas por cobrar y el reporte diario por medio mueven el saldo de esa cuenta.
  - **Tarjeta:** la cuenta del POS acumula lo cobrado por liquidar. El sistema propone el abono de cada día (bruto menos la comisión, en la fecha según los días de abono) y, al confirmarlo con lo que llegó, mueve el neto a la cuenta de destino y registra la comisión como gasto financiero.
  - **Traslados:** los depósitos desde la caja o el fondo indican la cuenta y la aumentan. Hay retiros de una cuenta a la caja y transferencias entre cuentas.
  - Movimientos manuales con las categorías de caja (y su naturaleza), ajuste al saldo del extracto con nota, movimientos con saldo acumulado y **posición de dinero**: cajas abiertas + fondo + cuentas + tarjeta por liquidar.
- **Préstamos recibidos y otorgados**, con contraparte (persona o entidad), número `PR-0001`, fecha, capital y destino del desembolso (caja, fondo, cuenta o externo). Cuatro modalidades:
  - `INTERES_MENSUAL`: interés por período mensual, como **monto fijo** (Lucy, 100.00) o **porcentaje** del capital pendiente. El capital se devuelve cuando se pueda, en partes o completo. Al cancelarlo a mitad de un período se elige interés COMPLETO, PROPORCIONAL o SIN_INTERES para ese período.
  - `MONTO_FIJO`: total a devolver, número de cuotas y frecuencia (diaria, con opción de saltar domingos, semanal, quincenal o mensual). La diferencia con el capital es interés.
  - `CRONOGRAMA`: cuotas copiadas del banco con capital, interés y otros cargos.
  - `CUOTA_FIJA`: tasa (TEA o TEM), número de cuotas y primer vencimiento. El sistema calcula el cronograma con cuota fija y se puede simular antes de registrar.
- **Pagos y cobros de préstamos:**
  - Se aplican a lo más antiguo: primero otros cargos, después interés, al final capital. En `INTERES_MENSUAL` se indica cuánto es interés y cuánto es capital.
  - Salen o entran por caja, fondo, cuenta o externo, separando interés (gasto o ingreso financiero) de capital (financiamiento). Son idempotentes y se pueden anular con reversión.
  - Reprogramación del cronograma pendiente y cambio del interés pactado para los períodos siguientes.
- **Uso del préstamo:** un préstamo recibido se vincula a las compras que financió, con su monto. La compra muestra el préstamo y el préstamo muestra en qué se usó.
- **Consultas:** cronograma o períodos con su estado (pendiente, pagada, vencida), saldo de capital, interés pendiente, préstamos por vencer y resumen mensual de intereses pagados y cobrados.

## Capabilities

### New Capabilities

- `tienda/cuentas-dinero`: cuentas de banco, billetera y tarjeta con saldo alimentado por ventas, cobros, depósitos y pagos; liquidación de tarjeta, traslados, conciliación y posición de dinero.
- `tienda/prestamos`: préstamos recibidos y otorgados en cuatro modalidades, cronograma o períodos de interés, pagos y cobros con su origen, cancelación anticipada, reprogramación, uso en compras y consultas.

### Modified Capabilities

- `tienda/caja`:
  - "Categorías de movimientos con naturaleza" acepta la naturaleza de ingreso INGRESO_FINANCIERO (intereses cobrados), que no es venta.
  - Nuevos requisitos: "Depósitos y retiros entre la caja y las cuentas" y "Movimientos de préstamos en la caja".
- `tienda/fondo-guardado`: nuevos requisitos "Depósitos a una cuenta de dinero" y "Movimientos de préstamos en el fondo".
- `tienda/compras`: nuevo requisito "Pago de compras desde una cuenta de dinero".
- `tienda/cuentas-por-pagar`: nuevo requisito "Abono desde una cuenta de dinero".

## Impact

- **Código:**
  - Módulo Maven nuevo `tienda/finanzas` (paquete `pe.gestion.finanzas`) con cuentas, movimientos, liquidaciones de tarjeta, préstamos, cuotas, pagos y vínculos con compras.
  - Ventas avisa los pagos que no son efectivo (ventas, anulaciones, cobros y reporte diario) a un contrato nuevo.
  - Caja y fondo piden la cuenta en los depósitos y registran los movimientos de préstamos.
  - Compras y cuentas por pagar aceptan el origen CUENTA.
- **Contratos en `compartido.api`:**
  - `MovimientosCuentas`, implementado por finanzas: entradas y salidas de cuentas con su origen y referencia, y sus reversiones. No hace nada si `FINANZAS` no está activo.
  - Caja amplía su contrato de operaciones con ingresos y egresos por categoría para préstamos y retiros.
  - `Modulos.FINANZAS` y la lista nueva.
- **Bases de empresa:** tablas de cuentas, asociación medio–cuenta, movimientos, liquidaciones, préstamos, cuotas o períodos, pagos con aplicaciones y vínculos con compras; en caja y fondo, la cuenta del depósito. Las categorías nuevas se agregan a las empresas existentes.
- **Base de control:** módulo `FINANZAS` en los planes PRUEBA y PRO con sus permisos, la lista `ENTIDAD_FINANCIERA` y las categorías de caja nuevas: préstamo otorgado, cobro de préstamo, interés cobrado, retiro de banco y comisión de tarjeta.
- **API:** nuevas rutas `/api/v1/cuentas-dinero/**` y `/api/v1/prestamos/**`.
- **Supuestos:**
  - Las cuentas se alimentan desde que el módulo se activa; lo anterior se refleja en el saldo inicial.
  - Una venta cobrada con un medio sin cuenta asociada no mueve ninguna cuenta, y la configuración muestra esos medios.
  - Los períodos de `INTERES_MENSUAL` van de la fecha del desembolso al mismo día del mes siguiente (o al último día si ese mes es más corto). El proporcional se calcula por días del período.
  - El interés no pagado no genera interés (no se capitaliza) y no hay mora automática.
  - Un pago anticipado de un préstamo con cuotas cubre las cuotas siguientes en orden. Si el banco recalcula, se reprograma.
  - Las categorías "Interés de préstamo" y "Pago de préstamo" de la caja se siguen pudiendo usar a mano para préstamos que no se registren.
- **Fuera de alcance:**
  - Gastos fijos, servicios básicos y alquileres cobrados o pagados (incluido el subarriendo): siguiente cambio.
  - Moneda extranjera y tipo de cambio.
  - Conciliación bancaria importando extractos y conexión con bancos o Yape.
  - Mora e intereses moratorios automáticos, refinanciación con nuevo préstamo y garantías.
  - Pago de planilla desde una cuenta.
  - Avisos de vencimiento por WhatsApp o correo: irán en el cambio de notificaciones.
