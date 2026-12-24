# Tasks

## 1. Prueba de integración primero

- [x] 1.1 Crear `app/src/test/java/pe/gestion/almacenes/AlmacenesPorSedeTest.java` con la preparación común. Verificar con `mvn -o -pl app -Dtest=AlmacenesPorSedeTest verify`: compila y la preparación corre. La preparación arma:
  - una empresa PRO con las sedes "CENTRO" (principal) y "NORTE";
  - un rol sin `CONFIGURACION:TODAS_LAS_SEDES`;
  - un usuario asignado solo a "NORTE", por el mismo camino que `SedeEnConsultasTest.preparar`;
  - un almacén ALM-C en "CENTRO" con ubicación E4, y un almacén ALM-N en "NORTE";
  - ingresos del mismo producto en TIENDA de "CENTRO", ALM-C/E4, TIENDA de "NORTE" y ALM-N.
- [x] 1.2 Escribir las pruebas de cada escenario del spec. Al principio deben fallar, salvo las que ya cumple el código. Escenarios:
  - almacenes de mi sede, `sedeId` ajeno → 403, detalle de un almacén ajeno → 404, acceso total ve ambas;
  - ubicaciones ajenas → 404;
  - stock de mi sede, stock con `sedeId` ajeno → 403;
  - disponibilidad con detalle propio y `otrasSedes` con el total de "CENTRO" sin ALM-C ni E4;
  - tránsito entre otras sedes oculto, con `totalEmpresa` completo;
  - venta sin stock con `otrasSedes`;
  - kárdex filtrado, kárdex de un almacén ajeno → 404;
  - matriz filtrada, matriz en un almacén ajeno → 400 `almacenId`;
  - movimiento ajeno → 404, movimiento propio con sus líneas.

## 2. Almacenes y ubicaciones

- [x] 2.1 Agregar `findBySedeIdInOrderByCodigoAsc` al repositorio de almacenes. Cambiar `AlmacenesServicio.listar(UUID sedeId)` para que use `sedes.paraConsulta(sedeId)`, y agregar el parámetro opcional `sedeId` en `AlmacenesController` con su descripción OpenAPI. Verificar con las pruebas de listado de 1.2 y con `AlmacenesTest`.
- [x] 2.2 Agregar `almacenVisible(id)`, que responde 404 si el almacén no existe o no hay acceso, y usarlo en `consultar`, `ubicacionesDe` y `ubicacion` (primero el almacén). Verificar con las pruebas de detalle y ubicaciones de 1.2 y con `PlanoAlmacenesTest`.

## 3. Stock, kárdex, matriz y movimiento

- [x] 3.1 En `ConsultasInventario`, agregar el ayudante `almacenesVisibles()` y aplicarlo en `stockDe(productoId, sedeId)`, con el parámetro `sedeId` en `InventarioController` y en OpenAPI. Verificar con las pruebas de stock de 1.2 y con `InventarioTest`.
- [x] 3.2 En el kárdex: con `almacenId` inexistente o no visible, 404; sin él, solo las líneas visibles. Verificar con las pruebas de kárdex de 1.2, y que `InventarioTest`, `TrasladosTest` y `RecepcionesTest` sigan pasando.
- [x] 3.3 En `MatrizStockServicio.matriz`: con un almacén no visible, 400 en `almacenId`; sin almacén, sumar solo los visibles. Verificar con las pruebas de matriz de 1.2 y con la prueba existente de la matriz de variantes.
- [x] 3.4 En `MovimientosServicio.consultar`: filtrar las líneas por almacén visible y responder 404 si no queda ninguna. Verificar con las pruebas de movimiento de 1.2.

## 4. Disponibilidad y venta sin stock

- [x] 4.1 Agregar el record `StockSede` y `stockEnOtrasSedes(productoId)` a `InventarioApi`, y filtrar `lugaresConStock` por almacén visible, con el javadoc actualizado. Verificar compilando con `mvn -o -q -DskipTests install`.
- [x] 4.2 En `ConsultasInventario.disponibilidad`, aplicar a `otrosLugares`, al campo nuevo `otrasSedes`, al mensaje y al tránsito filtrado por sede de origen o destino, sin tocar `totalEmpresa`. Verificar con las pruebas de disponibilidad y tránsito de 1.2, y que `TrasladosTest` siga pasando.
- [x] 4.3 En `VentasServicio`, agregar `otrasSedes` al mensaje y a las propiedades del 422 `STOCK_INSUFICIENTE`. Verificar con la prueba de venta sin stock de 1.2 y con las pruebas existentes de ventas que esperan ese error.

## 5. Documentación y verificación

- [x] 5.1 Actualizar `backend/README.md` en las secciones de almacenes e inventario: los filtros por sede, el parámetro `sedeId`, `otrasSedes` y el kárdex de un almacén inexistente que ahora da 404. Verificar leyendo la sección.
- [x] 5.2 Correr las pruebas del área, sin otro Maven en el árbol: `AlmacenesPorSedeTest`, `AlmacenesTest`, `PlanoAlmacenesTest`, `InventarioTest`, `TrasladosTest`, `SedeEnConsultasTest`, `RutasApiTest`, `ArquitecturaModulosTest` y las de ventas. Todas en verde.
- [x] 5.3 Correr la suite completa con `mvn -o verify` en segundo plano. Debe terminar con 0 fallos.
- [x] 5.4 Hacer la revisión de seguridad del diff con la skill `security-audit` en modo revisión de un cambio, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`, y corregir o abrir un issue por cada hallazgo.

## Workflow follow-up

- Archivar el cambio con sincronización de specs, con aprobación del dueño.
- Commit `security(almacenes): filtrar almacenes, stock y kárdex por sede del usuario` con `Refs` al archivo y `Closes #1`, y luego push.
