# Tasks

Requiere `caja-y-guardado` implementado.

## 1. Catálogo y resincronización

- [x] 1.1 Crear `db/control/V1_4__cobranzas.sql` con `VENTAS:COBRAR`, `VENTAS:CUENTAS` y el parámetro `PLAZO_CREDITO_DIAS` (design D6). Verificar con una prueba que la base de control migra limpia.
- [x] 1.2 Hacer que el migrador de empresas resincronice módulos y permisos tras cada migración exitosa (design D7). Verificar con una prueba: en una empresa ya aprovisionada, después de migrar, el Administrador tiene `VENTAS:COBRAR`.

## 2. Documentos por cobrar y cambios en ventas

- [x] 2.1 Crear `V1_11__cuentas_cobrar.sql` en `tienda/ventas` (design D8). Verificar con una prueba que una empresa con una venta a cuenta anterior a la migración queda con su documento y el saldo correcto.
- [x] 2.2 Generar el documento por cobrar al confirmar una venta a cuenta y controlar el límite de crédito bloqueando la fila del cliente (design D2 y D4). Verificar los escenarios "Venta parcialmente a cuenta", "Venta sin pago a cuenta", "Venta a cuenta con cliente", "Venta que excede el límite" y "Venta dentro del límite", y que "Venta a cuenta sin cliente" sigue pasando.
- [x] 2.3 Exponer el límite de crédito en el alta y edición de clientes, y agregar la operación de plataforma que recalcula `cliente.saldo` desde los documentos. Verificar con una prueba que corrige un saldo alterado a mano.
- [x] 2.4 En la anulación de ventas: anular el documento sin cobros y ajustar el saldo, o rechazar con `VENTA_CON_COBROS`. Verificar los escenarios "Anulación de venta a cuenta sin cobros" y "Anulación de venta a cuenta con cobros", y que "Anulación" y "Anulación con efectivo y caja abierta" siguen pasando.

## 3. Cobros y consultas

- [x] 3.1 Implementar el registro de cobros: aplicación a documentos indicados o FIFO, rechazo si supera la deuda o si el medio es "a cuenta", e `Idempotency-Key`, en `POST /api/v1/cuentas-por-cobrar/cobros` con `VENTAS:COBRAR`. Registrar los cobros en efectivo vía `RegistroCaja` (design D3). Verificar los escenarios "Cobro parcial a los más antiguos", "Cobro aplicado a un documento elegido", "Cobro mayor que la deuda", "Cobro con medio "a cuenta"" y "Cobro en efectivo con caja", y que en modo REPORTE_DIARIO un cobro no se suma a las ventas del cierre.
- [x] 3.2 Implementar la anulación de cobros con motivo, devolviendo los saldos según `cobro_aplicacion` y registrando el egreso en caja si fue en efectivo. Verificar los escenarios "Anulación de un cobro" y "Cobro ya anulado".
- [x] 3.3 Implementar el estado de cuenta por cliente y rango (`VENTAS:CUENTAS`). Verificar el escenario "Estado de cuenta del mes", y que el invariante `cliente.saldo = Σ saldos de documentos` se mantiene después de una secuencia de ventas, cobros y anulaciones.
- [x] 3.4 Implementar el reporte de antigüedad a una fecha de corte, paginado por cliente (design D5). Verificar el escenario "Deuda vencida" y los límites de cada tramo (0, 1, 30, 31, 90 y 91 días).

## 4. Integración final

- [x] 4.1 Prueba de extremo a extremo con PostgreSQL embebido: venta con efectivo y a cuenta, cobro en efectivo con caja abierta, anulación del cobro y cierre de caja. Verificar el efectivo esperado, el saldo del cliente, el estado de cuenta y que otra empresa no ve nada de esto.
- [x] 4.2 Verificar:
  - La cobertura de OpenAPI de las rutas nuevas (`ExtremoAExtremoTest`).
  - La actualización del README (permisos y parámetro nuevos).
  - Que la suite completa pase.
  - Que `openspec validate cuentas-por-cobrar --strict` no dé errores.

## Workflow follow-up

- Archivar el cambio cuando la implementación esté revisada, después de archivar `caja-y-guardado`.
