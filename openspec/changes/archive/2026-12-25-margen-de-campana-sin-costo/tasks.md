# Tasks

## 1. Pruebas primero

- [x] 1.1 Agregar a `SimuladorCampanaCalculoTest` los tres escenarios de `tienda/simuladores`. Verificar que los dos primeros fallan antes de implementar.
- [x] 1.2 Agregar una prueba de integración de la comparación de una campaña con un producto sin costo, junto a las de escenarios de campaña que ya existen. Verificar que falla antes de implementar.

## 2. Simulación y comparación

- [x] 2.1 Calcular el margen solo con los productos con costo en `SimuladorCampana.escenario` (D1), sin cambiar los resultados cuando todos tienen costo.
- [x] 2.2 Agregar `sinCosto` a `SimuladorCampana.ProductoSimulado` (D2). Verificar que un escenario guardado sin ese campo se sigue abriendo.
- [x] 2.3 Vaciar el margen estimado de promociones y canales en `EscenariosServicio.compararCampana` si falta algún costo (D3).

## 3. Documentación y verificación

- [x] 3.1 Documentar la regla y el caso de D4 en `backend/README.md`, y quitar el pendiente de `PROTOTYPE/diseno/14-simuladores/DISENO.md`.
- [x] 3.2 Correr las pruebas de los paquetes `simuladores` y `precios`, `RutasApiTest` y `ArquitecturaModulosTest`. Todas en verde.
- [x] 3.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. 1007 pruebas, 0 fallos y 1 omitida, repartidas en tres copias del árbol y con los dos cambios del día juntos.
- [x] 3.4 Revisión de seguridad del diff, con aprobación previa del dueño. La hizo un revisor independiente sin la skill `security-audit`. Resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Archivar con sincronización de specs, hacer el commit y cerrar el issue #24, cuando el dueño lo pida.
