# Tasks

## 1. Módulo, migraciones y contratos

- [x] 1.1 Crear el módulo Maven `tienda/simuladores`, que depende de `compartido`, `catalogo`, `inventario`, `ventas` y `precios`, y agregarlo a `app`. Agregar `Modulos.SIMULADORES`, el paquete de datos a `ConfiguracionPersistencia` y las constantes de parámetros. Escribir la migración de control `V1_11__simuladores.sql` (D1):
  - el módulo, que depende de `PRECIOS`;
  - los permisos `SIMULADORES:VER` y `SIMULADORES:SIMULAR`;
  - los planes PRUEBA y PRO;
  - los parámetros `ESTIMACION_PROMOCIONES` y `PERIODO_BASE_DIAS`.

  Verificar con `ArquitecturaModulosTest` y con una prueba de que una empresa nueva tiene el módulo, sus permisos y los parámetros por defecto.
- [x] 1.2 Escribir la migración de empresa `V1_25__simuladores.sql` con `escenario_simulacion` (D7). Agregar `EsquemaAnterior.SIN_SIMULADORES` y actualizar a "1.25" las pruebas de migración existentes. Verificar que esas pruebas pasan.
- [x] 1.3 Agregar las APIs públicas de D2–D4:
  - `VentasApi.lineasVendidas`, con el prorrateo del cupón como función pura;
  - `InventarioApi.costosDeSalida` y `stockTotal`;
  - `PreciosApi`, moviendo `PromocionDatos` al paquete raíz de precios.

  Verificar con:
  - una prueba unitaria del prorrateo (escenarios "Cupón entre dos líneas" y "Redondeo");
  - una prueba de integración de que `lineasVendidas` excluye las anuladas;
  - una prueba de que `costosDeSalida` da el costo del momento de la venta aunque el costo suba después;
  - las pruebas existentes de promociones sin cambios.

## 2. Rentabilidad

- [x] 2.1 Implementar el cálculo puro `Rentabilidad` (D5): agrupación por producto o categoría, "Sin categoría", órdenes, posición, participación y totales. Verificar con pruebas unitarias de los escenarios "Polo con promoción y cupón" y "Agrupado por categoría", y con porcentajes nulos cuando el divisor es 0.
- [x] 2.2 Exponer `GET /api/v1/simuladores/rentabilidad` con rango por defecto, límite de 366 días, sede y categoría con subcategorías. Verificar con pruebas de integración de los escenarios de "Rentabilidad por producto", "Costo de lo vendido" y "Acceso a la rentabilidad".
- [x] 2.3 Implementar la exportación `Csv` y `Xlsx` sin dependencias (D8) y el parámetro `formato` en la rentabilidad. Verificar con los escenarios de "Exportación de la rentabilidad", y con una prueba que abre el `.xlsx` como zip, revisa sus partes y lee las celdas numéricas.

## 3. Simuladores

- [x] 3.1 Implementar los cálculos puros `SimuladorPromocion`, `AprendizajeAumento` y `SimuladorPrecio`, y el conteo de días en que rige una promoción (D5). Verificar con pruebas unitarias con fechas fijas de los escenarios:
  - "Polo al 15 %", "Solo los martes", "3x2 en jabón" y "Clientes que no llegan a la promoción";
  - "Equilibrio del polo" y "Promoción que no se compensa";
  - "Aprendido de los mismos productos" y "Aprendido de la categoría";
  - "Subir el polo" y "Precio por debajo del costo".
- [x] 3.2 Exponer `GET`/`PUT /api/v1/simuladores/configuracion` y el período base por defecto (D6). Verificar con los escenarios de "Configuración de la simulación" y "Período base de una simulación".
- [x] 3.3 Exponer `POST /api/v1/simuladores/promocion`, con la validación de `PreciosApi`, el costo base según la configuración de precios, la estimación manual y la aprendida con respaldo manual. Verificar con pruebas de integración con fechas relativas de:
  - "Simulación de una promoción" y "Descuento simulado por unidad";
  - "Aumento manual", "Aumento aprendido del historial" y "Respaldo manual del historial";
  - "Costo usado en la simulación".
- [x] 3.4 Exponer `POST /api/v1/simuladores/precio`. Verificar con los escenarios de "Simulación de un cambio de precio" y "Acceso a los simuladores".

## 4. Escenarios

- [x] 4.1 Implementar el guardado de escenarios (recalculando en el servidor), con lista, consulta y eliminación. Verificar con los escenarios de "Escenarios guardados", incluido el resultado congelado después de subir el costo.
- [x] 4.2 Implementar `POST /escenarios/{id}/promocion`, con la verificación de `PRECIOS:PROMOCIONES` y el 409 `ESCENARIO_CON_PROMOCION`. Verificar con los escenarios de "Promoción creada desde un escenario".
- [x] 4.3 Implementar la comparación con lo real de los escenarios de promoción y de precio, y la exportación de escenarios y comparaciones. Verificar con pruebas de integración con fechas relativas de:
  - "Comparación de una promoción con lo real" y "Comparación de un cambio de precio con lo real", ajustando las fechas de las ventas con SQL en la prueba;
  - "Exportación de escenarios";
  - "Acceso a los escenarios".

## 5. Extremo a extremo, documentación y suite

- [x] 5.1 Escribir una prueba de extremo a extremo de una tienda que, en orden:
  - revisa su rentabilidad del mes y la exporta;
  - simula un 15 % y un 3x2 con estimación manual;
  - cambia a `HISTORIAL` después de una promoción pasada y vuelve a simular;
  - simula una subida de precio;
  - guarda el mejor escenario y crea la promoción desde él;
  - vende durante la campaña y compara lo estimado con lo real.

  Verificar que pasa.
- [x] 5.2 Documentar en `backend/README.md` el módulo en la tabla, la sección de simuladores (endpoints y permisos, fórmulas, estimación manual e historial, escenarios y exportación) y el cambio en el párrafo de pruebas. Verificar que los ejemplos coinciden con la API.
- [x] 5.3 Correr la suite completa (`mvn -o test` desde `backend`) y verificar que termina sin fallas, incluido `ArquitecturaModulosTest`.
