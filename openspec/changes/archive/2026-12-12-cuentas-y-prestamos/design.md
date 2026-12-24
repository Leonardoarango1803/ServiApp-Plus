# Design: cuentas-y-prestamos

## Context

Motivación y alcance en `proposal.md`; comportamiento en los specs de este cambio. Estado actual que condiciona el diseño:

- **Ventas y caja:**
  - `VentasServicio` y `CuentasCobrarServicio` llaman a `compartido.api.RegistroCaja` con todos los pagos que no son "a cuenta" (efectivo, Yape, tarjeta…). Caja usa solo el efectivo.
  - `ReportesDiariosServicio` guarda los montos por medio (`registrar`, `corregir`, `aportarCierre`, `aportarConsumo`) y deja historial.
- **Categorías de caja:**
  - Las categorías son ítems de las listas `CATEGORIA_EGRESO_CAJA` y `CATEGORIA_INGRESO_CAJA`, con atributos `naturaleza` y `sistema`. Una categoría `sistema` no se usa en movimientos manuales.
  - Ya existen "Préstamo recibido", "Interés de préstamo", "Pago de préstamo" y "Depósito en banco".
- **Naturalezas:** la enumeración `Naturaleza` de caja tiene `DE_EGRESO` = todas y `DE_INGRESO` = {FINANCIAMIENTO, TRASLADO}.
- **Fondo:** `FondoMovimiento` guarda `banco` y `numeroOperacion` como texto.
- **Contratos:** compras y cuentas por pagar mueven dinero con `OperacionesCompraCaja` (egreso de caja con categoría, salida del fondo fija en COMPRA_MERCADERIA y reversiones), con los orígenes CAJA, FONDO y EXTERNO.
- **Infraestructura:** las migraciones de empresa van por la `V1_16`, las de control por la `V1_6`. Existe la tabla `secuencia` para correlativos y el soporte de `Idempotency-Key` que usan ventas y compras.

## Goals / Non-Goals

**Goals:**

- Que el saldo de cada cuenta se derive de movimientos con origen y referencia, igual que la caja y el fondo, y que cada operación de otro módulo deje un solo movimiento reversible.
- Calcular cronogramas, períodos e intereses en el servidor, con resultados exactos a dos decimales y reproducibles en las pruebas.
- Mantener intactos los flujos existentes cuando `FINANZAS` no está activo.

**Non-Goals:**

- Contabilidad de partida doble, plan de cuentas o asientos.
- Recalcular intereses por pagos anticipados en préstamos con cuotas (se reprograma).
- Procesos programados: los períodos de interés y los estados VENCIDA se calculan al consultar o pagar.

## Decisions

### D1. Módulo Maven nuevo `tienda/finanzas`

Se crea `tienda/finanzas` (paquete `pe.gestion.finanzas`) con `datos`, `servicio` y `web`, igual que compras:

- Depende de `compartido` y de nada más del dominio. Todo lo que necesita de caja, ventas y compras pasa por contratos de `compartido.api`, para que `ArquitecturaModulosTest` siga pasando.
- El módulo funcional `FINANZAS` depende de `VENTAS`, porque las cuentas se alimentan de ventas y cobros.
- Los orígenes y destinos CAJA y FONDO exigen además que `CAJA` esté activo (`CAJA_NO_DISPONIBLE`), como en compras.

*Alternativa descartada:* meter cuentas en el módulo de caja. Mezcla dinero físico con dinero bancario y obliga a contratar CAJA para tener cuentas.

### D2. Contratos entre módulos

| Contrato (`compartido.api`) | Implementa | Usan | Operaciones |
|---|---|---|---|
| `MovimientosCuentas` | finanzas | ventas, caja, compras | `disponible()`; `cobros(sede, fecha, origen, referencia, pagos)` y `reversionCobros(...)` para ventas y cobros; `sincronizarReporte(reporteId, sede, fecha, montosPorMedio)`; `ingreso` / `egreso(cuentaId, monto, naturaleza, categoria, proveedor, origen, referencia, motivo)`; `revertir(origen, referencia)`; `validarCuentaDeposito(cuentaId)` |
| `OperacionesDineroCaja` | caja | finanzas | `ingresoCaja` y `egresoCaja` con categoría y referencia; `entradaFondo` y `salidaFondo` con categoría (cualquier naturaleza); reversiones; `efectivoEsperado(sede)` y `saldoFondo(sede)` para la posición |
| `ComprasConsulta` | compras | finanzas | `compra(id)`: total, estado y proveedor, para vincular préstamos |
| `FinanciamientoCompras` | finanzas | compras | `prestamosDe(compraId)` para el detalle de la compra |

- Cada implementación devuelve sin hacer nada (o `disponible() = false`) si su módulo no tiene acceso efectivo, como `RegistroCaja`.
- Los usuarios toman el contrato con `ObjectProvider.getIfAvailable()`. Eso evita el ciclo de beans caja ↔ finanzas, porque caja llama a finanzas en los depósitos y finanzas llama a caja en los préstamos.
- `OperacionesDineroCaja` reutiliza los métodos internos que ya usa `OperacionesCompraCajaServicio`: la resolución de la sesión y las reglas de efectivo y de saldo. `OperacionesCompraCaja` no cambia.
- Todo ocurre en la misma transacción y en la misma base de empresa, así que un rechazo de caja (EFECTIVO_INSUFICIENTE, SALDO_INSUFICIENTE) deshace también el préstamo o el pago.

*Alternativa descartada:* eventos de Spring Modulith. Son asíncronos o posteriores al commit, y un depósito sin su cuenta, o un préstamo sin su movimiento de caja, quedaría descuadrado.

### D3. Cuentas, saldo y movimientos

- `cuenta_dinero` guarda `saldo` y `por_liquidar` desnormalizados, y se actualizan con la fila de la cuenta bloqueada (PESSIMISTIC_WRITE). Así se valida SALDO_CUENTA_INSUFICIENTE sin carreras. El saldo acumulado de la consulta se calcula con una función de ventana sobre `cuenta_movimiento`.
- `cuenta_movimiento` lleva:
  - Tipo (INGRESO o EGRESO), monto positivo, fecha, naturaleza, categoría opcional y proveedor opcional.
  - `origen` y `referencia_id`, sin unicidad: un pago de préstamo genera dos movimientos (interés y capital) con la misma referencia. Los reintentos no duplican porque las operaciones que los originan tienen su propia clave de idempotencia o se bloquean por fila.
  - `revierte_id` y `liquidacion_id`.
- Naturalezas de cuenta: las de caja más `VENTA`, `COBRO`, `INGRESO_FINANCIERO`, `AJUSTE` y `SALDO_INICIAL`. El resumen por naturaleza resta las reversiones, igual que caja.
- Las cuentas TARJETA no usan `saldo`; usan `por_liquidar`. Solo reciben movimientos automáticos y confirmaciones.

### D4. Medio de pago → cuenta

- `medio_cuenta(medio_pago, sede_id NULL, cuenta_id)`, con unicidad sobre (medio, coalesce(sede, cero)).
- La resolución busca primero la sede y después la empresa.
- Se excluyen los medios con atributo `efectivo`, `aCuenta` o `planilla` (`ModoVentas` ya los reconoce).
- Una anulación de venta o de cobro no vuelve a resolver el medio: revierte el movimiento original buscándolo por (origen, referencia). Así sale de la misma cuenta aunque la asociación haya cambiado.

### D5. Reporte diario: aporte vigente por (reporte, medio)

- `aporte_reporte(reporte_id, medio_pago, cuenta_id, monto)` guarda lo que el reporte ya puso en cada cuenta.
- Ventas llama a `sincronizarReporte` con los montos vigentes del reporte al final de `registrar`, `corregir` y `aportarCierre`. Finanzas registra por cada medio solo la diferencia entre el monto nuevo y el aporte. Si el medio ahora apunta a otra cuenta, revierte el aporte anterior en la cuenta vieja y aporta el total a la nueva.
- `aportarConsumo` no llama, porque el medio PLANILLA está excluido.

*Alternativa descartada:* un movimiento por cada cambio sin tabla de aportes. Obliga a recalcular el aporte sumando el historial y falla si cambia la asociación.

### D6. Liquidación de tarjeta

- `liquidacion_tarjeta(cuenta_id, fecha_venta)`, única por día y en estado PENDIENTE o CONFIRMADA, con `bruto`, `fecha_esperada`, `monto_recibido`, `comision` y `fecha_abono`.
- Cada cobro o reversión con un medio asociado a una cuenta TARJETA actualiza `bruto` y `por_liquidar` del grupo PENDIENTE de su fecha.
- La propuesta se calcula al consultar: neto = bruto × (1 − comisión), a dos decimales con HALF_UP; fecha esperada = fecha de venta + días de abono (días corridos).
- Al confirmar se registran, en una transacción:
  - en el POS, un egreso TRASLADO por lo recibido y un egreso de la comisión (categoría de sistema "Comisión de tarjeta", GASTO_FINANCIERO). Entre los dos bajan `por_liquidar` en el bruto;
  - en la cuenta de abono, el ingreso TRASLADO de lo recibido, que es lo que muestra el extracto.
- Si se anula una venta de un grupo ya confirmado, la reversión va a un grupo PENDIENTE nuevo de la fecha de la anulación, con bruto negativo, y se resuelve con la siguiente liquidación o con un ajuste.

### D7. Préstamos: una tabla de cuotas para todas las modalidades

- `prestamo` guarda la modalidad y sus parámetros: tipo y valor del interés, total a devolver, frecuencia, salto de domingos, tasa y su tipo, cargos fijos. También guarda el destino del desembolso con sus ids, estado, número y clave de idempotencia.
- `prestamo_cuota` sirve para cuotas y períodos: número, inicio (solo períodos), vencimiento, capital, interés y cargos programados, lo pagado y lo condonado de cada concepto, estado y `reemplazada`.
  - **INTERES_MENSUAL:** los períodos son cuotas con capital 0. Se materializan al consultar o pagar, hasta el período en curso (`asegurarPeriodos(hasta)`), con la fila del préstamo bloqueada. El interés de un período porcentual se fija al materializarlo, con el capital pendiente a su inicio. El capital del préstamo se lleva en `prestamo.capital_pendiente`.
  - **MONTO_FIJO:** cuota = total / n a dos decimales e interés = (total − capital) / n; la última cuota absorbe los redondeos. Las fechas avanzan 1 día (saltando domingos si corresponde), 7 días, 15 días o 1 mes, con la misma regla de fin de mes que los períodos.
  - **CUOTA_FIJA:** TEM = (1 + TEA)^(1/12) − 1, calculada con `BigDecimal` y `MathContext.DECIMAL64`. Cuota = C·i / (1 − (1 + i)^−n) a dos decimales. Por cuota, interés = saldo·i a dos decimales y capital = cuota − interés; la última toma el saldo restante como capital. La simulación usa el mismo cálculo sin persistir.
  - **CRONOGRAMA:** filas tal cual, validadas (vencimientos crecientes, montos no negativos, capital que suma el del préstamo).
- `prestamo_interes(prestamo_id, desde_periodo, tipo, valor)` guarda la historia del interés pactado. Cada período toma el valor vigente en su inicio.
- La cancelación de INTERES_MENSUAL con PROPORCIONAL calcula el interés del período en curso × días transcurridos / días del período, a dos decimales, y lo fija en ese período antes de aplicar el pago.

### D8. Pagos, aplicaciones y dinero

- `prestamo_pago` guarda fecha, monto total, desglose (cargos, interés, capital), origen con sus ids (caja, apartado, cuenta o medio y referencia), elección del período, estado y clave de idempotencia. `prestamo_pago_aplicacion(pago_id, cuota_id, cargos, interes, capital)` guarda a qué se aplicó.
- **Aplicación:**
  - Con cuotas: de la cuota más antigua con saldo, primero cargos, después interés y al final capital.
  - En INTERES_MENSUAL: el interés va a los períodos más antiguos y el capital baja `capital_pendiente`.
  - La validación de PAGO_EXCEDE_DEUDA e INTERES_PENDIENTE se hace con el préstamo bloqueado.
- **Dinero:** hasta dos movimientos por pago, uno por el interés más los cargos y otro por el capital, con la referencia al pago. Sus categorías:

  | Dirección | Interés y cargos | Capital |
  |---|---|---|
  | RECIBIDO | "Interés de préstamo" (GASTO_FINANCIERO) | "Pago de préstamo" (FINANCIAMIENTO) |
  | OTORGADO | "Interés cobrado" (INGRESO_FINANCIERO) | "Cobro de préstamo" (FINANCIAMIENTO) |

  En la caja y el fondo se usan esas categorías por código. En las cuentas, la naturaleza.
- **Anulación:** revierte cada movimiento (`revertir` por origen y referencia), resta las aplicaciones y recalcula estados. Un préstamo CANCELADO vuelve a VIGENTE.
- **Estados de cuota:** PENDIENTE, PARCIAL y PAGADA se guardan. VENCIDA se deriva al leer (vencimiento < hoy con saldo), para no depender de procesos programados.

### D9. Caja: naturaleza INGRESO_FINANCIERO y depósitos con cuenta

- **Naturaleza:** se agrega `INGRESO_FINANCIERO(gasto = false)`. `DE_EGRESO` pasa a ser todas menos `INGRESO_FINANCIERO`, y `DE_INGRESO` = {FINANCIAMIENTO, TRASLADO, INGRESO_FINANCIERO}. El cuadre de REPORTE_DIARIO ya resta todos los ingresos que no son venta, así que la fórmula no cambia.
- **Categorías nuevas** (control y empresas existentes):

  | Lista | Código | Naturaleza | Sistema |
  |---|---|---|---|
  | Egreso | `PRESTAMO_OTORGADO` | FINANCIAMIENTO | no |
  | Egreso | `COMISION_TARJETA` | GASTO_FINANCIERO | sí |
  | Ingreso | `COBRO_PRESTAMO` | FINANCIAMIENTO | no |
  | Ingreso | `INTERES_COBRADO` | INGRESO_FINANCIERO | no |
  | Ingreso | `RETIRO_BANCO` | TRASLADO | sí |

  "Depósito en banco" (`DEPOSITO_BANCO`) recibe el atributo `{"deposito": true}`. Una empresa puede marcar así sus propias categorías de depósito.
- **Depósitos:** con FINANZAS activo, un egreso de caja o una salida del fondo de una categoría con `deposito` exige `cuentaId`. Caja valida la cuenta con `MovimientosCuentas.validarCuentaDeposito`, guarda `cuenta_id` en el movimiento y llama a `ingreso` con origen DEPOSITO_CAJA o DEPOSITO_FONDO. En el fondo, `banco` se llena con la entidad de la cuenta.
- Los retiros los inicia finanzas: egreso de la cuenta e `ingresoCaja` con `RETIRO_BANCO`.

### D10. Origen CUENTA en compras y cuentas por pagar

- `ComprasServicio` y `CuentasPagarServicio` aceptan `origen = CUENTA` con `cuentaId`.
  - Si `MovimientosCuentas.disponible()` es falso, rechazan con FINANZAS_NO_DISPONIBLE.
  - Si no, llaman a `egreso` con naturaleza COMPRA_MERCADERIA, el proveedor y la referencia a la compra o al abono.
- Sus anulaciones llaman a `revertir`.
- Las tablas de pagos de compra y de abono ganan `cuenta_id`.

### D11. Módulo, permisos y migraciones

- **Control `V1_7__finanzas.sql`:**
  - Módulo `FINANZAS` (depende de VENTAS) en PRUEBA y PRO, con los permisos `FINANZAS:VER`, `FINANZAS:OPERAR` y `FINANZAS:GESTIONAR`, asignados al Administrador.
  - Lista global `ENTIDAD_FINANCIERA`: BCP, BBVA, Interbank, Scotiabank, Banco de la Nación, Mibanco, Caja Arequipa, Caja Huancayo, Caja Piura, Yape, Plin, Niubiz, Izipay y Otra.
  - Las categorías de D9.
- **Empresa:**
  - `V1_17__finanzas` (finanzas): las tablas de D3 a D8, y las listas y categorías nuevas para las empresas existentes, como hizo `V1_15`.
  - `V1_18__caja_finanzas` (caja): `cuenta_id` en `caja_movimiento` y `fondo_movimiento`, y la restricción de naturaleza ampliada si existe.
  - `V1_19__compras_cuentas` (compras): `cuenta_id` en los pagos de compra y los abonos.
- `EsquemaAnterior.SIN_FINANZAS`. Las pruebas de migración pasan a esperar la versión "1.19".
- Correlativo de préstamos con `secuencia` y clave `PRESTAMO` por empresa (no por sede), con el formato `PR-%04d`.

### D12. API

- **`/api/v1/cuentas-dinero`:**
  - Cuentas: `GET`, `POST`, `PUT /{id}`, `POST /{id}/activacion`.
  - Medios: `GET` y `PUT /medios`, `GET /medios/sin-cuenta`.
  - Movimientos: `GET /{id}/movimientos?desde&hasta`, `POST /{id}/movimientos`, `POST /movimientos/{id}/anulacion`.
  - Traslados y ajustes: `POST /traslados`, `POST /retiros`, `POST /{id}/ajustes`.
  - Tarjeta: `GET /liquidaciones?estado&cuentaId`, `POST /liquidaciones/{id}/confirmacion`.
  - `GET /posicion?sedeId`.
- **`/api/v1/prestamos`:**
  - Préstamos: `POST` (Idempotency-Key), `POST /simulacion`, `GET` (direccion, estado, contraparte), `GET /{id}`, `POST /{id}/anulacion`.
  - Pagos: `POST /{id}/pagos` (Idempotency-Key), `POST /pagos/{id}/anulacion`.
  - Ajustes del préstamo: `POST /{id}/condonaciones`, `POST /{id}/reprogramacion`, `PUT /{id}/interes`.
  - Compras: `POST /{id}/compras` y `DELETE /{id}/compras/{compraId}`.
  - Consultas: `GET /vencimientos?dias`, `GET /intereses?desde&hasta`.
- **Permisos:** las consultas piden `FINANZAS:VER`. Movimientos, traslados, retiros, confirmaciones y pagos piden `FINANZAS:OPERAR`. El resto pide `FINANZAS:GESTIONAR`. Pagar desde el fondo exige además `CAJA:OPERAR`.

## Risks / Trade-offs

- [Ventas antes de activar el módulo, o con un medio sin cuenta, no mueven cuentas] → El saldo inicial, el ajuste al extracto y la lista de medios sin cuenta lo hacen visible.
- [Una anulación de venta después de confirmar la liquidación deja un grupo negativo] → Se muestra como pendiente y se resuelve en la siguiente liquidación o con un ajuste (D6).
- [Redondeos de cuota fija distintos a los del banco] → La última cuota ajusta. Si el banco difiere, se usa CRONOGRAMA o se reprograma.
- [Períodos materializados al leer: una consulta escribe] → Ocurre con el préstamo bloqueado y es idempotente (`asegurarPeriodos` no duplica: unicidad (prestamo, numero)).
- [Ciclo caja ↔ finanzas] → `ObjectProvider` en los dos lados y contratos solo en `compartido.api`. `ArquitecturaModulosTest` lo vigila.
- [Las categorías "Interés de préstamo" y "Pago de préstamo" siguen siendo manuales] → Se pueden registrar intereses sin préstamo, a propósito, para quien no registra el préstamo. Se documenta en el README.

## Migration Plan

1. Desplegar las migraciones: la de control agrega el módulo, los permisos, la lista y las categorías; las de empresa crean las tablas y agregan las listas y categorías a las empresas existentes.
2. El módulo no se activa solo en empresas existentes fuera de los planes que lo incluyen. Al activarse, las cuentas empiezan vacías y se cargan con saldo inicial.
3. Rollback: desactivar `FINANZAS`. Ventas, caja, fondo y compras vuelven a su comportamiento anterior (D2), y las tablas nuevas quedan sin uso.
