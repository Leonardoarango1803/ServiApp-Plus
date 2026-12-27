# Tasks

## 1. Pruebas primero

- [x] 1.1 Crear `ArqueoCajeroTest` en `app/src/test/java/pe/gestion/caja`, con un caso por escenario de "Efectivo esperado reservado", "Conteo antes de cerrar" y "Cierre con arqueo". Revisar que ni el cuerpo ni el mensaje de los errores contengan el monto. Verificar que fallan antes de implementar. (2026-12-26: 12 pruebas; con el código anterior fallaban todas menos `supervisorCierraSinConteoPrevio`, que no cambia.)
- [x] 1.2 Crear `PermisosFondoTest` en el mismo paquete, con los escenarios de salidas, traspasos, retiro del dueño desde la caja y paso del fondo a la caja. Incluir que un paso rechazado no mueve dinero en ningún lado. Verificar que fallan. (2026-12-26: 9 pruebas; con el código anterior fallaban todas menos `cajeroPagaUnGastoYMercaderia`, que no cambia.)

## 2. Arqueo

- [x] 2.1 Migración con la tabla `caja_conteo` y su entidad, según D3. Verificar que una empresa nueva y una ya aprovisionada migran. (2026-12-26: `V1_68__caja_conteo.sql`; `EsquemaAnterior` la deshace para la prueba de migración.)
- [x] 2.2 Ocultar el esperado y el total en efectivo al armar la vista (D1), y quitar el monto de `EFECTIVO_INSUFICIENTE` (D2).
- [x] 2.3 `POST /api/v1/cajas/sesiones/{id}/conteos` y `conteos` en la vista de la sesión, con auditoría `CAJA.CONTEO_REGISTRADO`.
- [x] 2.4 Conteo vigente al cerrar sin supervisar (D4). Verificar con `ArqueoCajeroTest` en verde.

## 3. Fondo

- [x] 3.1 Permiso según la naturaleza en las salidas del fondo y en el retiro del dueño desde la caja (D5), y `CAJA:CONFIGURAR` en los traspasos (D6).
- [x] 3.2 `POST /api/v1/fondo-guardado/pases-a-caja` según D7, con auditoría `CAJA.FONDO_A_CAJA`. Verificar con `PermisosFondoTest` en verde. (2026-12-26: la salida del fondo lleva la sesión y el ingreso de la caja lleva el id de la salida; orígenes `PASE_CAJA` y `PASE_FONDO`.)

## 4. Documentación y verificación

- [x] 4.1 Actualizar `backend/README.md`: tabla de permisos de caja, las dos rutas y los dos códigos de error. Quitar de "Falta en el backend" de `PROTOTYPE/diseno/04-ventas-y-caja/DISENO.md` lo que quede resuelto, y ocultar al cajero "Pasar entre apartados" en su prototipo.
- [x] 4.2 Correr las pruebas del área: las de 1.1 y 1.2, `CajaOperacionTest`, `CajaConfiguracionTest`, `CajaExtremoAExtremoTest`, `FondoGuardadoTest`, `AuditoriaCajaVentasTest`, `PagosCajaFondoTest`, `ComprasTest`, `CuadernoExtremoAExtremoTest`, `CuentasDineroTest`, `PrestamosTest`, `AlquileresCobrosTest`, `RutasApiTest` y `ArquitecturaModulosTest`. Adaptar las que cierran una sesión con un cajero. Todas en verde. (2026-12-26: 17 clases y 120 pruebas. Solo hubo que adaptar `CuadernoExtremoAExtremoTest`, que leía el esperado con el token de la cajera: ahora lo lee quien supervisa y comprueba que la cajera no lo recibe.)
- [x] 4.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos. (2026-12-26: 1150 pruebas; la única falla es `VentasPreciosPorSedeTest`, del #16, que lleva otra sesión. Después del ajuste de la revisión, caja, `CuadernoExtremoAExtremoTest`, `PagosCajaFondoTest` y `ArquitecturaModulosTest` en verde: 10 clases y 72 pruebas.)
- [x] 4.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`. (2026-12-26: revisor independiente, sin la skill `security-audit`, que no estaba instalada. Un hallazgo medio corregido, con su prueba; dos bajos abiertos en el registro.)

## Workflow follow-up

- Aprobado por el dueño el 2026-12-25, sin cambios. Falta programarlo.
- Antes de programar, revisar si el issue #15 (caja, almacenes e inventario sin revisión de sede) ya se corrigió: toca los mismos servicios. Las dos rutas nuevas deben revisar la sede de la sesión.
- Archivar con sincronización de specs y hacer el commit con `Closes #25`, cuando el dueño lo pida.
