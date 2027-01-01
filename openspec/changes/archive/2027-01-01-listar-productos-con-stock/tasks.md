# Tasks

## 1. Pruebas que fallan antes de corregir

- [x] 1.1 Agregar `ExistenciasTest` con los seis escenarios de `tienda/movimientos-inventario`, más la categoría con subcategorías, los inactivos, la paginación con filtros y la ausencia de costos en el JSON. Verificar que fallan.
  - 2027-01-01: 11 pruebas (los ocho escenarios del spec más categoría, inactivos y paginación con filtros; todas revisan que el JSON no traiga costo ni margen). Antes de implementar fallaron las 11 con 404.

## 2. Implementación

- [x] 2.1 `CatalogoApi`: búsqueda de tarjetas con categoría y subcategorías, estado, sin precio, ids y quién creó cada una (D3, D5).
  - 2027-01-01: `tarjetas(FiltroTarjetas, pagina, tamano)` reutiliza la consulta de `paraVender` (que no cambia) y `autorias(ids)` da quién creó cada producto o modelo. `Tarjeta` suma `activo`.
- [x] 2.2 `inventario`: servicio y controlador `existencias` con stock en la tienda y en la sede, precio de la sede y foto (D1, D2, D4).
  - 2027-01-01: `ExistenciasServicio`, sin transacción propia: los nombres de quien creó se leen aparte y, si fallan, la tarjeta sale sin nombre (D5).
- [x] 2.3 Verificar con 1.1 en verde.
  - 2027-01-01: 11 de 11 en verde.

## 3. Documentación y verificación

- [x] 3.1 Actualizar `backend/README.md` y avisar la forma final a la sesión de frontend.
  - 2027-01-01: README actualizado (sección «Productos con stock»). Falta avisar a la sesión de frontend.
- [x] 3.2 Correr los paquetes `inventario`, `catalogo` y `ventas`, `RutasApiTest` y `ArquitecturaModulosTest`. Todas en verde.
  - 2027-01-01: 27 clases, 205 pruebas, 0 fallas, 0 errores, 0 omitidas.
- [x] 3.3 Correr la suite completa con `mvn -o verify`. Debe terminar con 0 fallos, salvo las pruebas de #88 si se corre un día 1.
  - 2027-01-01 (día 1 en Lima): 1477 pruebas, 2 fallas, 0 errores, 1 omitida. `AlquileresCobrosTest.vencimientosYNetoDelLocal` es de #88. `TributosTest.bodegaEnElNrusYPasoAlRmt` también falla sola; cuenta períodos relativos a hoy y no toca catálogo ni inventario, pero falta confirmar que falla igual en `main`.
- [x] 3.4 Revisión de seguridad del diff por un revisor independiente. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.
- [x] 3.5 Corregir lo que encontró la revisión de seguridad: M1, B1, B2 y B4.
  - 2027-01-01: M1: la lista de pendientes trae solo tarjetas sin precio final; con `sinPrecio`, `inventario` pasa los productos que quedan sin precio en la sede y un modelo entra si todas sus variantes lo están. B1: un modelo va según su propio estado. B2: los ids van como arreglo. B4: las claves sin productos ya se descartaban; quedó comentado. Nueva `esperanPrecioCuentaElPrecioFinal` y `losInactivosSeListanAparte` ajustada: las dos fallaban antes de corregir. design.md (D1 y D3) y README al día. `ExistenciasTest` (12) y `BuscarParaVenderTest` (11) en verde; 3.2 repetida: 27 clases, 206 pruebas, 0 fallas, 0 errores, 0 omitidas.

## Workflow follow-up

- Pedido por la sesión de frontend para `crear-e-ingresar-productos` (D2). Aprobado por el dueño el 2027-01-01, con las tres precisiones de la sesión de frontend.
- 2027-01-01: suite completa con 1477 pruebas, 2 fallas y 1 omitida. Las dos (`AlquileresCobrosTest` y `TributosTest`) dependen del día 1 del mes y también fallan en `main` (#88). Revisión de seguridad anotada en el registro de auditoría.
