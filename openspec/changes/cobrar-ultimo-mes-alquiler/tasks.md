# Tasks

## 1. Pruebas primero

- [ ] 1.1 Agregar a `CalculoPeriodosTest` la renta por días: mes de 28, 29, 30 y 31 días, un solo día, mes entero, inicio y fin en el mismo mes, y redondeo. Verificar que fallan antes de implementar.
- [ ] 1.2 Crear `AlquileresUltimoMesTest` en `app/src/test/java/pe/gestion/finanzas`, con un caso por escenario nuevo de la especificación. Incluir los dos sentidos del contrato, los orígenes CAJA, CUENTA y EXTERNO, y que un rechazo no cambia cuotas ni dinero. Verificar que fallan.

## 2. Datos

- [ ] 2.1 Migración de empresa con `renta_completa`, `renta_devuelta` y las dos categorías, y migración de control con las categorías (D5, D7). Actualizar `EsquemaAnterior`. Verificar que una empresa nueva y una ya aprovisionada migran y tienen las dos categorías una sola vez.
- [ ] 2.2 Campos en `AlquilerCuota` y en la vista de la cuota.

## 3. Finalización

- [ ] 3.1 Cálculo de los días en `CalculoPeriodos` (D2). Verificar con `CalculoPeriodosTest` en verde.
- [ ] 3.2 `ultimoMes` en la finalización, ajuste de la cuota del mes y de las posteriores con pagos, y mora fija (D1, D3, D4, D5).
- [ ] 3.3 Liquidación con las dos fuentes, también sin garantía (D6), e historial (D9).
- [ ] 3.4 Rechazo de la anulación (D8). Verificar con `AlquileresUltimoMesTest` en verde.

## 4. Documentación y verificación

- [ ] 4.1 Actualizar `backend/README.md`: tabla de categorías, finalización y anulación. En `PROTOTYPE/diseno/08-finanzas`, quitar "Alquiler por días" de lo que falta en el backend, y dejar en cero el mes posterior ya pagado y usar lo pagado de más para cubrir la deuda.
- [ ] 4.2 Correr las pruebas del área: las de 1.1 y 1.2, `AlquileresCobrosTest`, `AlquileresContratosTest`, `GastosFijosTest`, `CuentasDineroTest`, `FinanzasPorSedeTest`, `ReversionConDevolucionesTest`, `MesFinanzasExtremoAExtremoTest`, `TrimestreAlquileresExtremoAExtremoTest`, `RutasApiTest` y `ArquitecturaModulosTest`. Todas en verde.
- [ ] 4.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos.
- [ ] 4.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Aprobado por el dueño el 2026-12-25, sin cambios. Falta programarlo.
- Programar sobre `limitar-finanzas-por-sede` (#13), que ya está en `main` de GitHub y cambió los mismos servicios.
- Archivar con sincronización de specs y hacer el commit con `Closes #29`, cuando el dueño lo pida.
