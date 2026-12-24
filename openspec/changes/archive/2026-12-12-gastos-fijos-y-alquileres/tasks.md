# Tasks

## 1. Caja y migraciones

- [x] 1.1 Agregar `OTRO_INGRESO` como naturaleza solo de ingreso en caja (enum, validación de categorías de ingreso, resumen de sesión y cuadre REPORTE_DIARIO). Verificar con una prueba de caja del escenario "Alquiler cobrado en la caja" y con la de naturaleza de ingreso no permitida.
- [x] 1.2 Escribir la migración de control `V1_8__gastos_alquileres.sql` con las categorías nuevas de egreso e ingreso (D11). Verificar que una empresa nueva las tiene en sus listas con la naturaleza y la marca de sistema correctas.
- [x] 1.3 Escribir la migración de empresa `V1_20__gastos_alquileres.sql` con las tablas de D4 a D10 y las categorías para las empresas existentes (`ON CONFLICT DO NOTHING`). Agregar `EsquemaAnterior.SIN_GASTOS_ALQUILERES` y actualizar a "1.20" las pruebas de migración (CajaConfiguracionTest, ComprasMigracionTest, PlanillaMigracionTest, CuentasPorCobrarTest). Verificar que esas pruebas pasan.
- [x] 1.4 Generalizar `DineroPrestamos` a `DineroFinanzas` con un concepto como valor (categoría, entra o sale, naturaleza, proveedor) según D2. Verificar que `PrestamosTest`, `ComprasDesdeCuentaTest` y `MesFinanzasExtremoAExtremoTest` siguen pasando sin cambios.

## 2. Gastos fijos

- [x] 2.1 Crear las entidades y repositorios de `gasto_fijo`, `gasto_obligacion` y `gasto_pago`, y el cálculo de períodos y vencimientos (frecuencia, día acotado al fin de mes). Verificar con pruebas unitarias de "Meses de la luz", "Día 31 en febrero" y "Gasto bimestral".
- [x] 2.2 Implementar el registro, la edición y la activación de gastos con validaciones (categoría de egreso activa y no de sistema, FIJO con monto, día 1–31) y la generación perezosa de obligaciones con bloqueo. Verificar con las pruebas de "Registro de gastos fijos" y "Cambios y desactivación del gasto".
- [x] 2.3 Implementar el recibo (monto real, número, emisión, vencimiento, corrección solo sin pagos) y la regla RECIBO_PENDIENTE. Verificar con los escenarios de "Recibo del período".
- [x] 2.4 Implementar el pago de obligaciones en una o varias partes, desde CAJA, FONDO, CUENTA o EXTERNO, con idempotencia y PAGO_EXCEDE_DEUDA, y la anulación con reversión. Verificar con los escenarios de "Pago de obligaciones", "Anulación de pagos de gastos" y "Luz pagada desde la caja" del delta de caja.
- [x] 2.5 Implementar la omisión y la reapertura, la consulta de vencimientos y el resumen estimado contra real. Verificar con los escenarios de "Omisión de un período", "Vencimientos de gastos fijos" y "Resumen de gastos fijos".
- [x] 2.6 Exponer `/api/v1/gastos-fijos` (D12) con `@RequiereModulo(FINANZAS)` y los permisos VER, OPERAR y GESTIONAR. Verificar con una prueba de API de acceso denegado sin permiso y de módulo FINANZAS inactivo.

## 3. Contratos de alquiler

- [x] 3.1 Crear las entidades y repositorios de contratos, rentas, cuotas, cargos, servicios, pagos, aplicaciones y movimientos de garantía, con la secuencia `ALQUILER` (AL-0001). Verificar que la aplicación arranca y que `ArquitecturaModulosTest` pasa.
- [x] 3.2 Implementar el registro de contratos COBRADO y PAGADO (contraparte, espacio, renta, día de pago, vínculo al local solo hacia un PAGADO) y la generación perezosa de cuotas con su vencimiento. Verificar con los escenarios de "Registro de contratos de alquiler" y "Cuotas mensuales del contrato".
- [x] 3.3 Implementar el ajuste de renta desde un mes con historial y conflicto si hay cuotas pagadas. Verificar con los escenarios de "Ajuste de renta".
- [x] 3.4 Implementar los cargos manuales y los servicios repartidos (monto o porcentaje), enganchados al recibo y a la generación de obligaciones FIJO (D8). Verificar con "Parte de la luz del stand", "Agua con monto fijo" y "Arbitrios cobrados por el arrendador".
- [x] 3.5 Implementar el cálculo de mora FIJA y POR_DIA con días de gracia, fijada al saldar y desfijada al anular, y la condonación con nota (D7). Verificar con los escenarios de "Mora por atraso".

## 4. Cobros, pagos, garantía y consultas de alquiler

- [x] 4.1 Implementar los cobros y pagos de cuotas en orden (mora, cargos, renta), con idempotencia, PAGO_EXCEDE_DEUDA y un movimiento por concepto y categoría en CAJA, FONDO, CUENTA o EXTERNO (D9). Verificar con los escenarios de "Cobros y pagos de cuotas", "Dinero de los cobros y pagos de alquiler" y "Alquiler cobrado en modo reporte diario".
- [x] 4.2 Implementar la anulación de cobros y pagos con reversión de cada movimiento y recálculo de mora, y la anulación de contratos sin movimientos (CONTRATO_CON_MOVIMIENTOS). Verificar con los escenarios de "Anulación de cobros y pagos de alquiler" y "Anulación de contratos".
- [x] 4.3 Implementar la garantía recibida o entregada y la finalización con liquidación compensada (deuda, daños, resto) según D10, todo en una transacción. Verificar con "Garantía del stand", "Garantía entregada al arrendador", "Rosa deja el stand", "Deuda mayor que la garantía" y "Devolución de garantía sin efectivo".
- [x] 4.4 Implementar las consultas de contratos y deuda, de vencimientos de alquileres y del neto del local subarrendado. Verificar con "Inquilinos que deben", "Alquileres de la semana" y "Costo neto del local".
- [x] 4.5 Exponer `/api/v1/alquileres` (D12) con módulo y permisos. Verificar con una prueba de acceso denegado y de idempotencia por la cabecera Idempotency-Key.

## 5. Integración y documentación

- [x] 5.1 Escribir una prueba de extremo a extremo de un trimestre: contrato del local con garantía; stand subarrendado con 30 % de la luz y mora diaria; luz y vigilancia como gastos fijos; cobros por caja y por cuenta; un atraso con mora; y la finalización del stand. Verificar los saldos de caja, cuenta y fondo, el resumen de gastos y el neto del local.
- [x] 5.2 Documentar en `backend/README.md` la sección de gastos fijos y alquileres (endpoints, reglas de mora y garantía, categorías). Agregar el cambio en el párrafo de pruebas y verificar que los ejemplos de la sección coinciden con la API.
- [x] 5.3 Correr la suite completa en segundo plano (`mvn -o test`) y verificar que no hay fallas, `ArquitecturaModulosTest` incluido.

## Workflow follow-up

- Archivar el cambio cuando el usuario lo pida, sincronizando los specs de `tienda/gastos-fijos`, `tienda/alquileres` y `tienda/caja`.
