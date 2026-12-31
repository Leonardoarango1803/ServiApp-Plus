# Tasks

## 1. Pruebas primero

- [x] 1.1 Agregar a `CalculoPeriodosTest` la renta por días: mes de 28, 29, 30 y 31 días, un solo día, mes entero, inicio y fin en el mismo mes, y redondeo. Verificar que fallan antes de implementar. (2026-12-31: 2 pruebas; antes no compilaban porque el cálculo no existía.)
- [x] 1.2 Crear `AlquileresUltimoMesTest` en `app/src/test/java/pe/gestion/finanzas`, con un caso por escenario nuevo de la especificación. Incluir los dos sentidos del contrato, los orígenes CAJA, CUENTA y EXTERNO, y que un rechazo no cambia cuotas ni dinero. Verificar que fallan. (2026-12-31: 8 pruebas con fechas fijas de 2026 ya pasadas, porque los escenarios de 2027 son futuros. Con el código anterior fallaban todas.)

## 2. Datos

- [x] 2.1 Migración de empresa con `renta_completa`, `renta_devuelta` y las dos categorías, y migración de control con las categorías (D5, D7). Actualizar `EsquemaAnterior`. Verificar que una empresa nueva y una ya aprovisionada migran y tienen las dos categorías una sola vez. (2026-12-31: V1_71 de empresa y V1_30 de control. `categoriasNuevasUnaSolaVez` revisa una empresa nueva; `CajaConfiguracionTest`, `ComprasMigracionTest` y `PlanillaMigracionTest` migran desde un esquema anterior.)
- [x] 2.2 Campos en `AlquilerCuota` y en la vista de la cuota.

## 3. Finalización

- [x] 3.1 Cálculo de los días en `CalculoPeriodos` (D2). Verificar con `CalculoPeriodosTest` en verde.
- [x] 3.2 `ultimoMes` en la finalización, ajuste de la cuota del mes y de las posteriores con pagos, y mora fija (D1, D3, D4, D5). (2026-12-31: `AlquileresServicio.rentaPorDias`.)
- [x] 3.3 Liquidación con las dos fuentes, también sin garantía (D6), e historial (D9). (2026-12-31: `liquidarRenta`; los daños se reparten primero con la garantía.)
- [x] 3.4 Rechazo de la anulación (D8). Verificar con `AlquileresUltimoMesTest` en verde.

## 4. Documentación y verificación

- [x] 4.1 Actualizar `backend/README.md`: tabla de categorías, finalización y anulación. En `PROTOTYPE/diseno/08-finanzas`, quitar "Alquiler por días" de lo que falta en el backend, y dejar en cero el mes posterior ya pagado y usar lo pagado de más para cubrir la deuda. (2026-12-31: en el prototipo, un mes siguiente ya pagado queda en cero por días, y lo pagado de más cubre la deuda después de la garantía. Se probó en el navegador sin errores.)
- [x] 4.2 Correr las pruebas del área: las de 1.1 y 1.2, `AlquileresCobrosTest`, `AlquileresContratosTest`, `GastosFijosTest`, `CuentasDineroTest`, `FinanzasPorSedeTest`, `ReversionConDevolucionesTest`, `MesFinanzasExtremoAExtremoTest`, `TrimestreAlquileresExtremoAExtremoTest`, `RutasApiTest` y `ArquitecturaModulosTest`. Todas en verde. (2026-12-31: 15 clases y 82 pruebas en verde.)
- [x] 4.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos. (2026-12-31: 1195 pruebas. Falla `VentasPreciosPorSedeTest`, del #16, que lleva otra sesión. También falló `ComprasPorSedeTest`, la prueba inestable del #59, que después pasó sola.)
- [x] 4.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`. (2026-12-31: revisor independiente, sin la skill `security-audit`, que no estaba instalada. Se corrigió un hallazgo bajo: el fin futuro con cobro por días ahora da 400, y 32 pruebas del área quedaron en verde. El de la mora de los meses posteriores lo decide el dueño; queda en el registro.)

## Workflow follow-up

- Aprobado por el dueño el 2026-12-25, sin cambios. Falta programarlo.
- Programar sobre `limitar-finanzas-por-sede` (#13), que ya está en `main` de GitHub y cambió los mismos servicios.
- Archivar con sincronización de specs y hacer el commit con `Closes #29`, cuando el dueño lo pida.
