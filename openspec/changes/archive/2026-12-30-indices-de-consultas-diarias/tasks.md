# Tasks

## 1. Pruebas que fallan antes de corregir

- [x] 1.1 Partir de `main` de GitHub y tomar los números de migración siguientes al último.
- [x] 1.2 Crear `IndicesConsultasTest`: para cada consulta de D1, pedir el plan con `enable_seqscan = off` y comprobar que nombra el índice esperado (D4). Verificar que las ocho fallan con el esquema actual.
- [x] 1.3 Agregar a la misma clase la actualización de una empresa con ventas y kárdex desde el esquema anterior: quedan los índices y las mismas filas.

## 2. Corrección

- [x] 2.1 Migraciones de empresa en `ventas`, `inventario`, `catalogo` y `compras` (D1, D3).
- [x] 2.2 Migración de control en `auth`.
- [x] 2.3 Actualizar las pruebas que fijan la última versión del esquema (`EsquemaAnterior` y las que nombran `1.66` o `1.28`). Verificar con 1.2 y 1.3 en verde.

## 3. Documentación y verificación

- [x] 3.1 Actualizar `backend/README.md`: qué índices hay, cuándo agregar uno y la recomendación de actualizar fuera del horario de venta.
- [x] 3.2 Repetir la medición con 100 000 ventas de prueba y anotar el antes y el después, también el tiempo de crear los índices y de registrar una venta. Resultado: líneas de una venta 13 → 0,2 ms, pagos 5 → 0,15 ms, kárdex 13 → 0,13 ms, ventas de un cliente 8 → 0,2 ms. Crear los índices, 0,3 s. Registrar una venta, solo en la base, de unos 160 a 185 microsegundos. Ocupan 30 MB.
- [x] 3.3 Correr las pruebas de migración, los paquetes `ventas`, `inventario`, `catalogo`, `compras` y `auth`, y `ArquitecturaModulosTest`. Todas en verde.
- [x] 3.4 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos. Resultado: 1170 pruebas, 0 fallos y 1 omitida, con las correcciones de 3.5.
- [x] 3.5 Revisión de seguridad del diff, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`. Resultado: sin altos; 1 medio y 2 bajos corregidos.

## Workflow follow-up

- Aprobado por el dueño el 2026-12-30, sin cambios. Se programa después de cerrar `entrar-a-la-aplicacion`. Revisión, cierre y subida autorizados el 2026-12-30.
- Archivar con sincronización de specs y hacer el commit con `Closes #63`, cuando el dueño lo pida.
