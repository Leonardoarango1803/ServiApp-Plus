# Design: cuentas por cobrar

## Context

La motivación está en proposal.md y el comportamiento, en el spec `tienda/cuentas-por-cobrar` y el delta de `tienda/ventas`. Estado del código que condiciona el diseño, contando con que `caja-y-guardado` ya está implementado:

- **Ventas** (`tienda/ventas`):
  - `VentasServicio.registrar` valida los pagos y suma el monto a cuenta a `cliente.saldo`; `anular` lo resta. No hay documentos por cobrar, cobros ni historial del saldo.
  - El medio "a cuenta" se reconoce por el atributo `{"aCuenta": true}` de la lista `MEDIO_PAGO` (`ModoVentas.esACuenta`).
- **Caja:** el contrato `compartido.api.RegistroCaja` resuelve la sesión según `MODO_CAJA` y `CAJA_OBLIGATORIA` y registra movimientos con un origen. Si `CAJA` no está contratado, no hace nada.
- **Persistencia:** la última migración de empresa es `V1_10__adelantos`; la de control, `V1_3__caja_guardado`.
- **Módulos:** los permisos del rol Administrador se sincronizan solo cuando cambia una contratación o al aprovisionar. `VENTAS` ya está contratado en todas las empresas, así que sus permisos nuevos no llegarían solos.

## Goals / Non-Goals

**Goals:**
- Que el saldo del cliente siempre se pueda reconstruir a partir de documentos y cobros.
- Que el efectivo de cada cobro y su anulación quede en la caja dentro de la misma transacción.
- Que las empresas existentes queden consistentes tras desplegar.

**Non-Goals:**
- Saldo a favor, intereses o moras.
- Cobros con varios medios de pago en una sola operación: se registran como cobros separados.
- Contabilidad (asientos o plan de cuentas).

## Decisions

### D1. Cuentas por cobrar dentro de `tienda/ventas`

Las cuentas por cobrar dependen de entidades de ventas (cliente, venta, pagos), y el saldo del cliente ya vive allí.

*Alternativa:* un módulo `COBRANZAS` separado. Se descartó porque duplicaría la gestión de clientes y dejaría dos dueños del saldo.

### D2. Modelo

- **`cuenta_cobrar`:** `cliente_id`, `venta_id` (único), `sede_id`, `emision`, `vencimiento`, `monto`, `saldo`, `estado` (PENDIENTE, PAGADA o ANULADA).
- **`cobro`:** `cliente_id`, `sede_id`, `fecha`, `medio_pago`, `monto`, `nota`, `estado` (VIGENTE o ANULADO), campos de anulación e `idempotencia` única.
- **`cobro_aplicacion`:** `cobro_id`, `cuenta_id`, `monto`. Al anular un cobro indican exactamente qué saldo devolver.
- **Saldo del cliente:**
  - `cliente.saldo` se mantiene desnormalizado y se actualiza en la misma transacción.
  - Una prueba verifica `saldo = Σ cuenta_cobrar.saldo`.
- **Serialización:** se bloquea la fila del cliente (`FOR UPDATE`) en ventas a cuenta, cobros y anulaciones de ese cliente.

### D3. Cobros y caja

- Un cobro en efectivo llama a `RegistroCaja` con origen COBRO y su anulación, con origen ANULACION_COBRO. Ambos dentro de la transacción del cobro.
- Con `CAJA_OBLIGATORIA` activo y sin sesión determinable, el cobro en efectivo se rechaza con `CAJA_NO_ABIERTA`, igual que una venta.
- Los cobros no son ventas: en modo REPORTE_DIARIO, el cuadre de caja ya resta como ingreso que no es venta todo lo que otros módulos registran vía `RegistroCaja` (`caja-y-guardado`, D5). Una prueba lo confirma para los cobros.

### D4. Límite de crédito y vencimiento

- Columna `cliente.limite_credito` (nula = sin límite). Se compara contra el saldo más el monto a cuenta de la venta nueva, con la fila del cliente bloqueada.
- Vencimiento = emisión + `PLAZO_CREDITO_DIAS` vigente en la sede al momento de la venta.

### D5. Antigüedad

Días vencidos = corte − vencimiento, con fechas en zona Lima. Tramos: por vencer (≤ 0), 1–30, 31–60, 61–90 y más de 90. El reporte se pagina por cliente.

### D6. Permisos y parámetros (base de control `V1_4__cobranzas.sql`)

- Permisos `VENTAS:COBRAR` y `VENTAS:CUENTAS`.
- Parámetro `PLAZO_CREDITO_DIAS` (entero, 30), con valor por sede.

### D7. Resincronización de permisos tras migrar

Después de migrar con éxito la base de una empresa, el migrador llama a la sincronización de módulos, que es idempotente. Así `VENTAS:COBRAR` y `VENTAS:CUENTAS` llegan al Administrador de las empresas existentes.

### D8. Migración de empresa `V1_11__cuentas_cobrar.sql` (ventas)

- Crea las tablas de cobranza y agrega `cliente.limite_credito`.
- Convierte en documentos las ventas a cuenta existentes no anuladas, con vencimiento = fecha de la venta + 30 días.
- Recalcula `cliente.saldo` desde los documentos.

## Risks / Trade-offs

- **[Riesgo]** Un cliente con mucho movimiento serializa sus ventas a cuenta. → El bloqueo abarca solo a ese cliente y solo si la venta tiene monto a cuenta o es un cobro.
- **[Riesgo]** Saldos editados a mano antes de la migración no coinciden con las ventas. → El recálculo los corrige; la operación de recálculo (tarea 2.3) permite repetirlo.
- **[Trade-off]** Una venta con cobros no se puede anular directamente. → El error `VENTA_CON_COBROS` lista los cobros que hay que anular primero.

## Migration Plan

1. Desplegar después de `caja-y-guardado`. Al arrancar se ejecutan `V1_4` en control y `V1_11` en cada empresa. Cada empresa migrada se resincroniza (D7).
2. Comprobar en `/plataforma/migraciones` que ninguna empresa quedó con esquema fallido.
3. **Si hay que volver atrás:** las migraciones solo agregan tablas y columnas, así que la versión anterior sigue funcionando: ignora la cobranza y suma al saldo como antes. Si se vuelve atrás después de registrar cobros, al volver a desplegar la versión nueva se corrige `cliente.saldo` con la operación de recálculo (tarea 2.3).
