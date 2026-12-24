# Tasks

Requiere `caja-y-guardado`, `cuentas-por-cobrar` y `compras` implementados.

## 1. Módulo, configuración y migraciones

- [x] 1.1 Crear el módulo Maven `tienda/finanzas` (paquete `pe.gestion.finanzas`) y agregarlo a `app` (design D1). Verificar que `mvn -q -o install -DskipTests` compila y que `ArquitecturaModulosTest` pasa.
- [x] 1.2 Crear `db/control/V1_7__finanzas.sql` (design D9 y D11) con:
  - el módulo FINANZAS, su dependencia de VENTAS, sus permisos y los planes PRUEBA y PRO;
  - la lista global ENTIDAD_FINANCIERA;
  - las categorías nuevas y el atributo `deposito` en DEPOSITO_BANCO.

  Agregar las constantes a `Modulos` y `ListasValores`. Verificar con una prueba que una empresa nueva tiene FINANZAS, entidades y categorías nuevas, y que su Administrador tiene los permisos.
- [x] 1.3 Crear las migraciones de empresa:
  - `V1_17__finanzas` en finanzas, con las tablas de design D3 a D8 y las listas y categorías para las empresas existentes;
  - `V1_18__caja_finanzas` en caja;
  - `V1_19__compras_cuentas` en compras.

  Agregar `EsquemaAnterior.SIN_FINANZAS` y actualizar las pruebas de migración que esperan "1.16" para que esperen "1.19". Verificar que una empresa existente migra y recibe las categorías nuevas.

## 2. Caja: naturaleza y contratos

- [x] 2.1 Agregar INGRESO_FINANCIERO a `Naturaleza` como naturaleza solo de ingreso (design D9). Verificar los escenarios "Interés cobrado" y "Naturaleza de ingreso no permitida" del delta de caja, y que las pruebas de caja, planilla y compras siguen pasando.
- [x] 2.2 Crear los contratos de `compartido.api` (design D2): `MovimientosCuentas`, `OperacionesDineroCaja`, `ComprasConsulta` y `FinanciamientoCompras`. Implementar `OperacionesDineroCaja` en caja reutilizando la resolución de sesión y las reglas de efectivo y saldo. Verificar con una prueba de caja que llama al contrato:
  - un ingreso y un egreso por categoría con referencia, y su reversión;
  - una entrada y una salida del fondo con naturaleza GASTO_FINANCIERO;
  - EFECTIVO_INSUFICIENTE y SALDO_INSUFICIENTE.

## 3. Cuentas de dinero

- [x] 3.1 Implementar el registro, la edición y la desactivación de cuentas (`/api/v1/cuentas-dinero`). Verificar los escenarios "Cuenta del banco", "POS sin cuenta de abono", "Nombre repetido", "Cuenta con saldo" y "Cuenta en cero".
- [x] 3.2 Implementar la asociación de medios de pago por empresa y por sede, y los medios sin cuenta (design D4). Verificar los escenarios "Yape al banco", "Cuenta propia de una sede", "Efectivo no se asocia" y "Medios sin cuenta".
- [x] 3.3 Implementar `MovimientosCuentas` en finanzas y llamarlo desde ventas en ventas, anulaciones, cobros y sus anulaciones. Verificar los escenarios "Venta pagada en parte con Yape", "Anulación de la venta", "Cobro por transferencia" y "Medio sin cuenta", y que una anulación revierte en la cuenta original aunque la asociación haya cambiado.
- [x] 3.4 Implementar la sincronización del reporte diario por aporte vigente (design D5) y llamarla desde `registrar`, `corregir` y `aportarCierre`. Verificar los escenarios "Reporte del día", "Corrección del reporte" y "Reporte corregido a menos", y que un cierre de caja en REPORTE_DIARIO suma su Yape a la cuenta.
- [x] 3.5 Implementar las liquidaciones de tarjeta y su confirmación (design D6). Verificar los escenarios "Ventas con tarjeta del día", "Grupo con anulación", "Abono con otra comisión", "Abono mayor que lo vendido" y "Abono atrasado".
- [x] 3.6 Implementar los traslados entre cuentas y los retiros a la caja. Verificar los escenarios "Transferencia entre cuentas", "Retiro para la caja" y "Saldo insuficiente", y el escenario "Retiro del banco para el vuelto" del delta de caja.
- [x] 3.7 Implementar los movimientos manuales, su anulación y el ajuste al extracto. Verificar los escenarios "Luz pagada por banca móvil", "Egreso mayor que el saldo", "Movimiento en el POS", "Extracto con menos" y "Ajuste sin nota".
- [x] 3.8 Implementar la consulta de movimientos con saldo acumulado y resumen por naturaleza, y la posición de dinero. Verificar los escenarios "Movimientos de diciembre" y "Cuánto dinero hay", y la posición sin el módulo CAJA.
- [x] 3.9 Verificar el escenario "Ventas antes de activar" y que, con FINANZAS inactivo, ventas, cobros, reporte diario, caja y fondo no mueven cuentas.

## 4. Depósitos desde la caja y el fondo

- [x] 4.1 Exigir la cuenta en los egresos de caja de categorías con `deposito` cuando FINANZAS está activo, y alimentar la cuenta (design D9). Verificar los escenarios "Depósito del efectivo al banco" y "Depósito sin cuenta", y que sin el módulo el depósito no pide cuenta.
- [x] 4.2 Hacer lo mismo en las salidas del fondo, con el banco tomado de la cuenta. Verificar los escenarios "Depósito de lo guardado" y "Depósito a la cuenta del POS".

## 5. Préstamos

- [x] 5.1 Implementar el registro de préstamos con correlativo, idempotencia y desembolso a caja, fondo, cuenta o externo (`/api/v1/prestamos`). Verificar:
  - el registro: "Préstamo de la Sra. Lucy", "Capital cero" y "Reintento con la misma clave";
  - el desembolso: "Préstamo recibido en el banco", "Préstamo otorgado sin efectivo suficiente" y "Dinero que no pasa por la tienda";
  - "Préstamo guardado en el fondo" del delta de fondo.
- [x] 5.2 Implementar los períodos de INTERES_MENSUAL con interés fijo o porcentual (design D7). Verificar los escenarios "Interés de la Sra. Lucy", "Porcentaje sobre lo que se debe" y "Mes más corto".
- [x] 5.3 Implementar los pagos de interés mensual, la cancelación con elección del período y la condonación. Verificar:
  - los pagos: "Lucy cobra su interés", "Devolución en partes" e "Interés de meses futuros";
  - la cancelación: "Lucy recibe su capital a mitad del mes", "El dueño decide pagar el mes completo", "Cancelación sin elegir" e "Interés vencido sin pagar";
  - la condonación: "Lucy perdona un mes".
- [x] 5.4 Implementar las cuotas de MONTO_FIJO. Verificar los escenarios "Prestamista semanal", "Cuotas diarias sin domingo" y "Total menor que el capital".
- [x] 5.5 Implementar el CRONOGRAMA del banco. Verificar los escenarios "Cronograma de Caja Arequipa" y "Capital que no suma".
- [x] 5.6 Implementar CUOTA_FIJA y la simulación. Verificar los escenarios "Simulación de un préstamo bancario", "Tasa anual" y "Simular no registra".
- [x] 5.7 Implementar los pagos y cobros de cuotas con su aplicación e idempotencia (design D8). Verificar los escenarios "Pago parcial de la cuota", "Adelanto de cuotas", "Pago mayor que la deuda" y "Último pago".
- [x] 5.8 Registrar el dinero de pagos y cobros en caja, fondo, cuenta o externo, separando interés y capital. Verificar:
  - de préstamos: "Cuota del banco desde la cuenta", "Cobro de un préstamo otorgado" y "Pago por fuera";
  - del delta de caja: "Interés de Lucy desde la caja", "Devolución de capital desde la caja" y "Cobro en modo reporte diario";
  - del delta de fondo: "Interés pagado desde un apartado" y "Fondo sin saldo para la cuota".
- [x] 5.9 Implementar la anulación de pagos y de préstamos. Verificar los escenarios "Pago registrado por error", "Anular dos veces", "Préstamo registrado dos veces" y "Préstamo con pagos".
- [x] 5.10 Implementar la reprogramación y el cambio del interés pactado. Verificar los escenarios "El banco reprograma" y "Lucy baja el interés".
- [x] 5.11 Implementar el vínculo con compras: `ComprasConsulta` en compras, `FinanciamientoCompras` en finanzas y el préstamo en el detalle de la compra. Verificar los escenarios "Préstamo para mercadería" y "Más que el capital", y que una compra anulada deja de contar.
- [x] 5.12 Implementar la consulta de préstamos, los vencimientos y el resumen de intereses. Verificar los escenarios "Préstamos vigentes recibidos", "Por vencer esta semana" e "Intereses de diciembre".

## 6. Compras y cuentas por pagar desde una cuenta

- [x] 6.1 Aceptar el origen CUENTA en los pagos de compras y revertirlo al anular (design D10). Verificar los escenarios "Compra pagada por transferencia del banco", "Cuenta sin saldo", "Anulación de la compra pagada desde la cuenta" y "Sin el módulo de finanzas".
- [x] 6.2 Aceptar el origen CUENTA en los abonos y revertirlo al anular. Verificar los escenarios "Abono por transferencia desde el banco", "Anulación del abono desde la cuenta" y "Cuenta inactiva".

## 7. Documentación e integración

- [x] 7.1 Documentar en `backend/README.md`:
  - las cuentas de dinero, la asociación de medios y la liquidación de tarjeta;
  - las modalidades de préstamo con ejemplos y el uso en compras;
  - los permisos y las categorías nuevas.

  Verificar que las rutas documentadas existen en los controladores.
- [x] 7.2 Escribir una prueba de extremo a extremo de un mes de la tienda:
  1. cuentas BCP y POS, Yape asociado al BCP;
  2. ventas con Yape y tarjeta, y reporte diario corregido;
  3. depósito desde el fondo;
  4. préstamo de Lucy en la caja, pago de un interés y vínculo con una compra;
  5. préstamo del banco con CUOTA_FIJA pagado desde la cuenta;
  6. liquidación de tarjeta;
  7. devolución del capital de Lucy a mitad de mes con PROPORCIONAL;
  8. comprobación de saldos, posición de dinero, resumen de intereses y gasto del negocio de la caja.

  Verificar que pasa.
- [x] 7.3 Ejecutar `mvn -o test` completo. Verificar que pasan todas las pruebas, incluida `ArquitecturaModulosTest`.

## Workflow follow-up

- Archivar el cambio después de revisarlo y sincronizar los specs.
- Siguiente cambio de la hoja de ruta: gastos fijos, servicios básicos y alquileres (incluido el subarriendo).
