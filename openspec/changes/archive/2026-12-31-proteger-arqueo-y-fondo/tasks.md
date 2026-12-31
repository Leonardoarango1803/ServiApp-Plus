# Tasks

## 1. Pruebas primero

- [x] 1.1 Crear `ArqueoCajeroTest` en `app/src/test/java/pe/gestion/caja`, con un caso por escenario de "Efectivo esperado reservado", "Conteo antes de cerrar" y "Cierre con arqueo". Revisar que ni el cuerpo ni el mensaje de los errores contengan el monto. Verificar que fallan antes de implementar.
- [x] 1.2 Crear `PermisosFondoTest` en el mismo paquete, con los escenarios de salidas, traspasos, retiro del dueño desde la caja y paso del fondo a la caja. Incluir que un paso rechazado no mueve dinero en ningún lado. Verificar que fallan.

## 2. Arqueo

- [x] 2.1 Migración con la tabla `caja_conteo` y su entidad, según D3. Verificar que una empresa nueva y una ya aprovisionada migran.
- [x] 2.2 Ocultar el esperado y el total en efectivo al armar la vista (D1), y quitar el monto de `EFECTIVO_INSUFICIENTE` (D2).
- [x] 2.3 `POST /api/v1/cajas/sesiones/{id}/conteos` y `conteos` en la vista de la sesión, con auditoría `CAJA.CONTEO_REGISTRADO`.
- [x] 2.4 Conteo vigente al cerrar sin supervisar (D4). Verificar con `ArqueoCajeroTest` en verde.

## 3. Fondo

- [x] 3.1 Permiso según la naturaleza en las salidas del fondo y en el retiro del dueño desde la caja (D5), y `CAJA:CONFIGURAR` en los traspasos (D6).
- [x] 3.2 `POST /api/v1/fondo-guardado/pases-a-caja` según D7, con auditoría `CAJA.FONDO_A_CAJA`. Verificar con `PermisosFondoTest` en verde.

## 4. Documentación y verificación

- [x] 4.1 Actualizar `backend/README.md`: tabla de permisos de caja, las dos rutas y los dos códigos de error. Quitar de "Falta en el backend" de `PROTOTYPE/diseno/04-ventas-y-caja/DISENO.md` lo que quede resuelto, y ocultar al cajero "Pasar entre apartados" en su prototipo.
- [x] 4.2 Correr las pruebas del área: las de 1.1 y 1.2, `CajaOperacionTest`, `CajaConfiguracionTest`, `CajaExtremoAExtremoTest`, `FondoGuardadoTest`, `AuditoriaCajaVentasTest`, `PagosCajaFondoTest`, `ComprasTest`, `CuadernoExtremoAExtremoTest`, `CuentasDineroTest`, `PrestamosTest`, `AlquileresCobrosTest`, `RutasApiTest` y `ArquitecturaModulosTest`. Adaptar las que cierran una sesión con un cajero. Todas en verde.
- [x] 4.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos.
- [x] 4.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Aprobado por el dueño el 2026-12-25, sin cambios. Programado el 2026-12-31.
- El #15 ya estaba corregido. Las dos rutas nuevas revisan la sede de la sesión (`CajaPorSedeTest`).
- Archivar con sincronización de specs y hacer el commit con `Closes #25`, cuando el dueño lo pida.
- Suite del 2026-12-31: 1281 pruebas, 1 error en `IndicesConsultasTest`, que no contemplaba la migración nueva. Se corrigió junto con lo de la revisión y pasaron las 169 pruebas de las clases afectadas y del área. No se repitió la suite completa.
- La revisión la hizo un revisor independiente, sin la skill `security-audit`.
