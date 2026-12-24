# Design

## Context

- El módulo Maven `tienda/finanzas` ya tiene:
  - cuentas de dinero (`LibroCuentas`), con saldo bloqueado por fila;
  - préstamos, con períodos y cuotas materializados al consultar (`recalcular`);
  - el registro de dinero `DineroPrestamos`. Mueve plata en caja, fondo, cuenta o externo con categoría y naturaleza, y revierte por id de movimiento.
- Caja expone `OperacionesDineroCaja` en `compartido.api` y valida las categorías de sus listas con una naturaleza fija. Hoy la naturaleza de ingreso no operativo es `INGRESO_FINANCIERO`.
- No hay tareas programadas en el backend: todo lo que depende de la fecha se calcula al consultar u operar, con `Fechas.hoy()` (America/Lima).
- Ya existen las categorías de egreso `SERVICIOS` (GASTO) y `GASTO_MENOR`. No hay ninguna de alquiler.

## Goals / Non-Goals

**Goals:**
- Reutilizar el registro de dinero de préstamos para gastos y alquileres, sin un tercer camino para mover plata.
- Generar obligaciones y cuotas sin un proceso en segundo plano, con el mismo patrón perezoso de los préstamos.
- Que la forma de monto (FIJO o RECIBO) y cada opción del contrato (garantía, servicios, mora, ajuste) sean datos de configuración, no variantes de código.

**Non-Goals:**
- Prorrateo de la renta por días en el primer o último mes: la cuota del mes es completa.
- Varias monedas: todo es en soles, como las cuentas.
- Un módulo de plataforma nuevo: se usa `FINANZAS` y sus permisos.

## Decisions

### D1. Dentro de `tienda/finanzas` y del módulo FINANZAS

Los paquetes `gastos` y `alquileres` van en el módulo Maven `tienda/finanzas` y usan `@RequiereModulo(FINANZAS)` y los permisos `FINANZAS:VER`, `OPERAR` y `GESTIONAR`.

- **Alternativa:** un módulo `GASTOS` contratable aparte.
- **Por qué no:** obligaría a duplicar el registro de dinero o a exponer otro contrato entre módulos. Las tiendas que llevan cuentas son las mismas que programan gastos, y el plan PRUEBA ya incluye FINANZAS.

### D2. Registro de dinero común

`DineroPrestamos` se generaliza a `DineroFinanzas`:
- `Concepto` deja de ser un enum fijo y pasa a ser un valor (categoría de caja, entra/sale, naturaleza).
- Los préstamos usan constantes.
- Gastos y alquileres usan la categoría del gasto o las categorías nuevas.
- Se mantienen `Lugar`, `validar`, `mover`, `revertir` y `exigirDisponible`.
- La referencia en caja y fondo es el id del pago o cobro (no el del contrato), y en cuentas también.
- El proveedor del movimiento es el proveedor del gasto o la contraparte del contrato.

**Alternativa:** llamar directo a `OperacionesDineroCaja` y `LibroCuentas` desde cada servicio. Se descarta porque repetiría la validación de orígenes, permisos y reversión.

### D3. Naturaleza OTRO_INGRESO

- Se agrega `OTRO_INGRESO(false)` a `Naturaleza` de caja como naturaleza solo de ingreso, igual que `INGRESO_FINANCIERO`.
- El resumen de la sesión, el cuadre en REPORTE_DIARIO (ingresos que no son venta) y el resumen por naturaleza de las cuentas ya trabajan con cualquier naturaleza, así que no cambian.
- La posición de dinero no cambia.

**Alternativa:** usar `INGRESO_FINANCIERO` para alquileres. Se descarta porque mezclaría intereses con rentas en el resumen de intereses y en los reportes.

### D4. Gastos fijos: modelo y generación

- `gasto_fijo`:
  - nombre, categoría, frecuencia (meses por período: 1, 2, 3, 6 o 12), día;
  - mes de inicio y de fin, sede, proveedor (texto y `proveedor_id` opcional), suministro;
  - forma (`FIJO` o `RECIBO`), monto o estimado, activo.
- `gasto_obligacion`:
  - `(gasto_id, periodo_inicio)` único;
  - período inicio y fin, vencimiento;
  - estimado, monto, pagado, estado de recibo (número, emisión), omitida y motivo;
  - estado calculado.
- Generación perezosa:
  - al consultar un gasto, la lista de obligaciones, los vencimientos o el resumen, y al operar, se bloquea el gasto y se insertan los períodos faltantes hasta el primero cuyo vencimiento sea posterior a hoy;
  - el `ON CONFLICT DO NOTHING` sobre la clave única evita duplicados entre consultas concurrentes.
- Fechas del período:
  - el vencimiento es el día del gasto en el último mes del período, acotado al último día del mes;
  - el período n empieza en `inicio + n·meses`.
- Edición: los cambios de monto, estimado, día o categoría se aplican a las obligaciones sin pagos ni recibo (se recalculan). Las demás quedan como están.
- Estado:
  - PAGADA si `pagado = monto`;
  - si no, VENCIDA si vencimiento < hoy;
  - si no, PARCIAL si `pagado > 0`;
  - si no, PENDIENTE.
  
  OMITIDA tiene prioridad.

### D5. Pagos de gastos

- `gasto_pago`: obligación, fecha, monto, origen y sus ids, medio, referencia, idempotencia, estado, motivo y `movimiento_id`.
  - Un pago se aplica a una sola obligación, así que no se necesita una tabla de aplicaciones.
  - El dinero sale con la categoría y la naturaleza del gasto.
- La anulación revierte el movimiento y resta lo pagado.
- Se bloquea la obligación (PESSIMISTIC_WRITE) para validar lo pendiente sin carreras.

### D6. Contratos de alquiler: cuotas y montos

- `alquiler_contrato`:
  - número AL-%04d con la secuencia `'ALQUILER'`;
  - dirección, contraparte, espacio, sede, inicio, fin, día de pago;
  - garantía (monto, estado), mora (tipo, monto, días de gracia);
  - `contrato_local_id`, estado e idempotencia.
- `alquiler_renta(contrato_id, desde_mes, renta, nota, usuario)`: guarda la renta vigente por mes y deja el historial de ajustes.
- `alquiler_cuota(contrato_id, mes)` única:
  - vencimiento, renta, cargos, mora y mora condonada;
  - pagado de renta, de cargos y de mora;
  - `mora_fijada`.
- `alquiler_cargo`:
  - cuota, concepto, categoría, monto, pagado;
  - `servicio_id` y `obligacion_id` cuando viene de un servicio repartido.
  
  `cargos` de la cuota es su suma.
- Generación perezosa igual que en D4, con el bloqueo del contrato.
- Vencimiento:
  - el día de pago del mes, acotado;
  - en el primer mes, el máximo entre ese día y la fecha de inicio.

### D7. Mora calculada al consultar y fijada al saldar

- Al consultar u operar, cada cuota sin `mora_fijada` recalcula su mora a hoy.
  - FIJA: el monto si `hoy > vencimiento + gracia` y queda saldo de renta o cargos.
  - POR_DIA: monto × días desde `vencimiento + gracia + 1` hasta hoy.
- El pago que salda renta y cargos de una cuota calcula la mora a la fecha del pago y la marca `mora_fijada`.
  - Si el pago no alcanza la mora, la cuota sigue con mora pendiente pero ya no crece.
- La condonación resta de la mora pendiente y queda en el historial.
- Anular un pago desmarca `mora_fijada` en las cuotas que dejaron de estar saldadas, y la mora vuelve a calcularse.

**Alternativa:** cargar la mora por un proceso diario. Se descarta porque no hay tareas programadas y la mora a la fecha se obtiene igual al consultar.

### D8. Servicios repartidos

- `alquiler_servicio(contrato_id, gasto_id, tipo MONTO|PORCENTAJE, valor)`, solo en contratos COBRADOS.
- Cuando una obligación del gasto obtiene su monto real:
  - en una obligación RECIBO, al registrar o corregir el recibo;
  - en una FIJO, al generarse.
- En ese momento, el servicio de gastos llama a `AlquileresServicio.repartir(obligacion)`, dentro del mismo módulo y de la misma transacción. Ese método crea o actualiza el cargo en la cuota del mes del vencimiento de la obligación, generándola si hace falta, y solo si el cargo no tiene pagos.
- Si la cuota de ese mes aún no existe porque el contrato termina antes, no se crea cargo.

### D9. Cobros y pagos de alquiler

- `alquiler_pago`: contrato, fecha, monto, origen y sus ids, medio, referencia, idempotencia, estado y motivo.
- `alquiler_pago_aplicacion(pago, cuota, cargo opcional, concepto RENTA|CARGO|MORA, monto)`.
- Aplicación:
  - cuota más antigua con saldo: mora pendiente, después cargos en orden de alta y después renta;
  - antes de aplicar, se fija la mora de las cuotas que el pago salda.
- Dinero: un movimiento por concepto y categoría.
  - COBRADO: `ALQUILER_COBRADO`, `REEMBOLSO_SERVICIOS` y `MORA_COBRADA` (OTRO_INGRESO).
  - PAGADO: `ALQUILER` (GASTO) para renta y mora, y la categoría de cada cargo (por defecto `SERVICIOS`).
  
  Los ids de movimiento se guardan por aplicación para revertir.
- La anulación revierte cada movimiento, resta lo aplicado y desfija la mora (D7).

### D10. Garantía y finalización

- `alquiler_garantia_movimiento(contrato, tipo, fecha, monto, origen y sus ids, movimiento_id, concepto, revertido)`. Tipos:
  - `ENTRADA` o `SALIDA` inicial (recibida o entregada);
  - `APLICACION_DEUDA` (sin dinero);
  - `DESCUENTO` (daños);
  - `DEVOLUCION` (devuelta o recuperada).
- Finalizar en una transacción, con el origen de la liquidación (puede ser EXTERNO):
  1. Fija la fecha de fin y borra las cuotas posteriores sin aplicaciones ni cargos pagados.
  2. Aplica la garantía a la deuda como un cobro o pago normal en ese origen (D9), con su propio movimiento compensatorio: en COBRADO un egreso "Devolución de garantía" y en PAGADO un ingreso "Garantía recuperada", ambos FINANCIAMIENTO y por el mismo monto. El saldo del origen no cambia, pero la renta, los cargos y la mora quedan en los reportes como ingreso o gasto. El movimiento de garantía es `APLICACION_DEUDA` y guarda el id del cobro.
  3. Registra los daños con el mismo par compensado: COBRADO "Daños cobrados" (OTRO_INGRESO) contra "Devolución de garantía"; PAGADO "Alquiler" (GASTO) contra "Garantía recuperada".
  4. Mueve el resto como devolución o recuperación real en el origen.
  
  En caja, los ingresos del par se registran antes que los egresos, así que la regla de efectivo solo frena por el resto que de verdad sale.
- Si cualquier paso falla (por ejemplo EFECTIVO_INSUFICIENTE), no se finaliza nada.

### D11. Categorías, listas y migraciones

- Control `V1_8__gastos_alquileres.sql`, con las categorías nuevas para las empresas nuevas:
  - Egreso: `ALQUILER` (GASTO), `GARANTIA_ENTREGADA` y `DEVOLUCION_GARANTIA` (FINANCIAMIENTO, sistema).
  - Ingreso: `ALQUILER_COBRADO`, `REEMBOLSO_SERVICIOS`, `MORA_COBRADA` y `DANOS_COBRADOS` (OTRO_INGRESO, sistema salvo `ALQUILER_COBRADO`), y `GARANTIA_RECIBIDA` y `GARANTIA_RECUPERADA` (FINANCIAMIENTO, sistema).
- Empresa `V1_20__gastos_alquileres.sql`, en finanzas:
  - las tablas de D4 a D10;
  - las mismas categorías para las empresas existentes, con `ON CONFLICT DO NOTHING`.
  
  Se agregan `EsquemaAnterior.SIN_GASTOS_ALQUILERES` y la versión esperada "1.20" en las pruebas de migración.
- `ALQUILER` y `ALQUILER_COBRADO` no son de sistema: se pueden usar a mano en la caja.

### D12. API

- `/api/v1/gastos-fijos`:
  - `GET` y `POST`, `GET` y `PUT` de `/{id}`, `POST /{id}/activacion`;
  - `GET /{id}/obligaciones`, `PUT /obligaciones/{id}/recibo`, `POST /obligaciones/{id}/omision` y `POST /obligaciones/{id}/reapertura`;
  - `POST /obligaciones/{id}/pagos` (Idempotency-Key) y `POST /pagos/{id}/anulacion`;
  - `GET /vencimientos?dias` y `GET /resumen?desde&hasta` (meses `YYYY-MM`).
- `/api/v1/alquileres`:
  - `GET?direccion&estado&contraparte` y `POST` (Idempotency-Key), `GET /{id}`;
  - `PUT /{id}/servicios`, `PUT /{id}/renta` (ajuste) y `POST /{id}/garantia`;
  - `POST /cuotas/{id}/cargos` y `DELETE /cargos/{id}`;
  - `POST /{id}/pagos` (Idempotency-Key) y `POST /pagos/{id}/anulacion`;
  - `POST /{id}/condonaciones` (mora), `POST /{id}/finalizacion` y `POST /{id}/anulacion`;
  - `GET /vencimientos?dias` y `GET /{id}/neto?desde&hasta`.
- Permisos:
  - VER para las consultas;
  - OPERAR para recibos, pagos, cobros, cargos y garantía;
  - GESTIONAR para el registro, la edición, la omisión, las anulaciones, la condonación, el ajuste y la finalización.

## Risks / Trade-offs

- [Generación perezosa: una empresa que no consulta en meses genera muchas filas de golpe] → El costo es acotado: un gasto mensual de un año son 12 filas. Se genera por gasto o contrato dentro de su bloqueo.
- [Mora que cambia cada día en la consulta] → Es el comportamiento esperado para POR_DIA. Al saldar se fija, y la anulación la reabre.
- [Servicio repartido sobre un recibo que se corrige después de cobrar el cargo] → El cargo no se modifica si ya tiene pagos aplicados. Se puede agregar un cargo manual por la diferencia.
- [El descuento de garantía como par de movimientos neutro puede confundir al leer la caja] → Ambos llevan la referencia a la finalización y el motivo. El efectivo esperado no cambia.
- [Refactor de `DineroPrestamos`] → Las pruebas de préstamos existentes cubren el comportamiento y deben seguir pasando sin cambios.

## Migration Plan

1. Desplegar las migraciones de control y de empresa. Las empresas existentes reciben las categorías y las tablas vacías.
2. Rollback: las tablas nuevas no son referenciadas por las anteriores. Basta con revertir el despliegue. Las categorías nuevas sin movimientos se pueden desactivar.
