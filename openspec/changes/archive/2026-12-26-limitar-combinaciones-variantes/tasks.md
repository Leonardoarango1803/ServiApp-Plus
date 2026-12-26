# Tasks

## 1. Valores por atributo

- [x] 1.1 En `VariantesTest`, agregar una prueba por escenario de "Tope de valores por atributo": un atributo nuevo con 100 valores (alta directa por la API) rechaza el 101 con 422 `DEMASIADOS_VALORES` y sigue con 100; la talla "38" se sigue agregando. Verificar que la del valor 101 falla antes de implementar.
- [x] 1.2 Agregar a `AtributoValorRepositorio` el conteo de valores por atributo, y a `AtributosServicio.agregarValor` el tope `MAX_VALORES_ATRIBUTO` (100) con `ErrorNegocio.regla(DEMASIADOS_VALORES, …)` y el máximo en el detalle, antes de validar el código. Verificar con las pruebas de 1.1 en verde.

## 2. Generación de variantes

- [x] 2.1 En `VariantesTest`, agregar una prueba por escenario de "Tope de la generación antes de armar combinaciones" y "Tope de códigos por atributo en la generación":
  - 30 × 30 × 30 en un modelo sin variantes → 422 `DEMASIADAS_VARIANTES` con `cantidad` 27000 y ninguna variante creada;
  - un modelo con 150 variantes y una solicitud de 300 combinaciones → se crean las 150 nuevas;
  - 101 códigos para un atributo → 400 en `valores`.

  Verificar que la de 101 códigos falla antes de implementar. La de 27000 pasa hoy con el mismo 422 pero armando todo: comprobarla también con el tiempo de respuesta como referencia.
- [x] 2.2 En `ModelosServicio.generar`:
  - rechazar con 400 en `valores` la lista de más de `MAX_VALORES_ATRIBUTO` códigos de un atributo, antes de buscar valores;
  - contar las variantes existentes del modelo y calcular el producto de los ejes con `Math.multiplyExact` antes de `cartesiano`;
  - si el producto pasa de `MAX_GENERACION` más las existentes, lanzar `DEMASIADAS_VARIANTES` con `cantidad` = producto.

  Verificar con las pruebas de 2.1 y con `tope200Combinaciones` y `modeloGeneracionYTallaAgregadaDespues` en verde.

## 3. Matriz de stock

- [x] 3.1 En `VariantesTest`, agregar las pruebas de "Tope de celdas de la matriz de stock": un modelo de 3 atributos con 20 variantes que usan 20 valores distintos en cada eje → 422 `MATRIZ_DEMASIADO_GRANDE` con 8000 celdas; el "Polo básico" de 3 × 2 se sigue armando como hoy (`matrizTallaPorColor` ya lo cubre). Verificar que la de 8000 falla antes de implementar.
- [x] 3.2 En `MatrizStockServicio.matriz`, calcular filas × columnas × matrices con `Math.multiplyExact` después de filtrar los valores usados y antes del bucle de celdas; si pasa de `MAX_CELDAS_MATRIZ` (5000), lanzar `ErrorNegocio.regla(MATRIZ_DEMASIADO_GRANDE, …)` con las celdas en el detalle. Verificar con las pruebas de 3.1 en verde.

## 4. Documentación y verificación

- [x] 4.1 Actualizar `backend/README.md`, en la sección de variantes: el tope de 100 valores por atributo, el cálculo previo de la generación y el tope de 5000 celdas de la matriz, con sus códigos de error. Revisar el texto contra los specs del cambio.
- [x] 4.2 Correr las pruebas del área sin otro Maven en el árbol: `VariantesTest`, `VariantesLimitePlanTest`, `AfectacionIgvTest`, `AlmacenesPorSedeTest`, `TiendaWebTest` y `ArquitecturaModulosTest`. Todas en verde.
  - Resultado (2026-12-25): 35 pruebas del área y 13 de `VariantesTest`, 0 fallos.
- [x] 4.3 Hacer la revisión de seguridad del diff con la skill `security-audit` en modo revisión de un cambio, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`, en la tabla de revisiones, y en la corrida 2 marcar los 2 hallazgos altos del grupo de límites como corregidos.
  - Resultado (2026-12-25): sin hallazgos; anotado en `docs/seguridad/REGISTRO-AUDITORIA.md`.
- [x] 4.4 Correr la suite completa con `mvn -o verify` en segundo plano, empezando antes de las 22:30. Debe terminar con 0 fallos. (2026-12-25: las 41 clases que fallaron por la caché rota de Postgres embebido se volvieron a correr con la caché nueva: 198 pruebas, 0 fallos; el resto ya estaba en verde.)

## Workflow follow-up

- Archivar el cambio y sincronizar los specs `tienda/catalogo-productos` y `tienda/movimientos-inventario`.
- Commit `security(catalogo): …` con `Refs` al cambio archivado y `Closes #11`.
