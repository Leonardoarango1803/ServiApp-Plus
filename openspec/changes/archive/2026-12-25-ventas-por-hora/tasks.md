# Tasks

## 1. Pruebas primero

- [x] 1.1 Crear `VentasPorHoraTest` en `app/src/test/java/pe/gestion/ventas`, con un caso por escenario de la spec. Mover la `fecha_hora` de las ventas y devoluciones en la base de prueba para fijar la hora. Verificar que fallan antes de implementar.

## 2. Resumen

- [x] 2.1 Agregar `porHora` y `sinHora` a `ResumenVentas.Resumen`, según D1 a D5, sin consultas nuevas. Verificar con `VentasPorHoraTest` en verde.
- [x] 2.2 Comprobar que el canal también filtra las horas, con un caso en `VentasPorHoraTest`.

## 3. Documentación y verificación

- [x] 3.1 Documentar los dos campos en `backend/README.md`, y quitar el pendiente de `PROTOTYPE/diseno/10-reportes/DISENO.md`.
- [x] 3.2 Correr las pruebas del área: `VentasPorHoraTest`, `VentasTest`, `CajaOperacionTest`, `SedeEnConsultasTest`, `CambiosSedesVigentesTest`, `RutasApiTest` y `ArquitecturaModulosTest`. Todas en verde.
- [x] 3.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos. Resultado: 958 pruebas y 1 fallo ajeno al cambio, `AdministracionEmpresasTest.busquedaSinTildesNiMayusculas`, porque el contenedor no tenía idioma configurado y PostgreSQL no convertía "Á" en "á". Con `LC_ALL=C.utf8` esa clase pasa completa.
- [x] 3.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. La skill no estaba instalada en ese entorno: la hizo un revisor independiente que leyó el diff. Resultado anotado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Archivar con sincronización de specs y hacer el commit, cuando el dueño lo pida.
