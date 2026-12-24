# Tasks

## 1. Módulo, migraciones y contratos

- [x] 1.1 Crear el módulo Maven `tienda/precios`, que depende de `compartido`, `catalogo` e `inventario`, y agregarlo a `app`. Agregar `Modulos.PRECIOS` y los paquetes de datos a `ConfiguracionPersistencia`. Escribir la migración de control `V1_10__precios.sql` (D1):
  - el módulo `PRECIOS`, que depende de `VENTAS`, con sus permisos, en los planes PRUEBA y PRO;
  - los parámetros `MARGEN_OBJETIVO`, `BASE_COSTO_PRECIO` y `REDONDEO_PRECIO`.

  Verificar con `ArquitecturaModulosTest` y con una prueba de que una empresa nueva tiene el módulo y los permisos.
- [x] 1.2 Escribir las migraciones de empresa `V1_22__precio_historial.sql` (catálogo), `V1_23__ventas_promociones.sql` (ventas) y `V1_24__precios.sql` (precios) con las tablas y columnas de D2, D4, D5, D7, D8 y D9. Agregar `EsquemaAnterior.SIN_PRECIOS` y actualizar a "1.24" las pruebas de migración existentes. Verificar que esas pruebas pasan.
- [x] 1.3 Agregar a `CatalogoApi` `cambiarPrecio`, `historialPrecio` y `categorias()`; a `InventarioApi`, `ultimosCostos` (D2, D3); y a `compartido.api`, el contrato `PromocionesVenta` (D6). Verificar con una prueba de integración que el último costo es el del último ingreso con costo, y el promedio cuando no hay ingresos.

## 2. Precios: historial, márgenes y sugeridos

- [x] 2.1 Registrar en el catálogo el historial de cada cambio de precio (origen `CATALOGO` al editar un producto), con el módulo PRECIOS activo o no. Exponer `GET /api/v1/precios/productos/{id}` y `…/historial`. Verificar con los escenarios de "Historial del precio base".
- [x] 2.2 Implementar los márgenes objetivo de empresa, categoría (heredado del padre) y producto, la base de costo, el redondeo hacia arriba, el precio sugerido y la consulta de margen bajo (D4). Verificar con una prueba unitaria del cálculo con los escenarios de "Margen objetivo" y "Precio sugerido", y con una prueba de integración de "Productos con margen bajo" después de un ingreso que sube el costo.
- [x] 2.3 Implementar el cambio de precio inmediato con motivo y el programado: cancelarlo, rechazar fechas pasadas y duplicados, y aplicar los vencidos en la tarea `PreciosProgramados` y antes de calcular una venta (D5). Verificar con los escenarios de "Cambios de precio programados", llamando a `aplicarVencidos` con la fecha del día siguiente.
- [x] 2.4 Implementar la simulación y la aplicación de lotes por categoría o lista, con porcentaje o precio sugerido, inmediata o programada. Verificar con los escenarios de "Cambio de precios en lote" y "Acceso a precios".

## 3. Promociones y cupones

- [x] 3.1 Implementar `MotorPromociones` y `MotorCupones` sin dependencias de Spring (D7, D8). Verificar con pruebas unitarias que cubren:
  - cada escenario con fechas fijas de "Promociones con vigencia", "Promoción NxM" y "Precio por cantidad";
  - la elección del mayor descuento con su desempate;
  - la comparación con el descuento de personal;
  - cada motivo de cupón no válido.
- [x] 3.2 Implementar el registro, la edición, la pausa y la reanudación de promociones, con sus validaciones por tipo y el 409 `PROMOCION_CON_USOS` ("Edición de promociones"). Implementar los cupones con código normalizado, su edición limitada y la desactivación. Exponer `/api/v1/promociones` y `/api/v1/cupones` con permisos y módulo. Verificar con pruebas de integración de "Promoción de descuento", "Edición de promociones", "Cupones con código" y "Acceso a promociones".
- [x] 3.3 Implementar `PromocionesVenta` en el módulo de precios: candidatas vigentes, árbol de categorías, programados vencidos, `registrarUso` con bloqueo del cupón y `liberar`. Verificar con una prueba de integración de dos ventas simultáneas con el último uso de un cupón ("Último uso a la vez").

## 4. Venta detallada, reporte diario y resumen

- [x] 4.1 Separar en `VentasServicio` el cálculo de la venta y usar `PromocionesVenta` cuando está disponible. Guardar en cada línea la promoción y el origen del descuento, y en la venta el cupón y su descuento. Rechazar `CUPONES_NO_DISPONIBLES` sin el módulo. Verificar con los escenarios de "Mejor promoción por línea", "Líneas sin promoción", "Aplicación del cupón", "Cupón no válido y límite de usos" y "Promociones y cupón en la venta detallada", y con las pruebas existentes de ventas sin cambios.
- [x] 4.2 Exponer `POST /api/v1/ventas/calculo`, que no guarda nada, y combinar el descuento de personal con las promociones. Verificar con los escenarios de "Cálculo previo de la venta" y los de "Precio preferencial para el personal".
- [x] 4.3 Liberar el uso del cupón al anular una venta. Agregar `descuentos` al reporte diario, con validación e historial, y al resumen de ventas. Verificar con los escenarios de "Anulación de una venta con cupón", "Descuentos del día en el reporte diario" y "Descuentos en el resumen de ventas".
- [x] 4.4 Implementar el reporte de promociones y cupones por rango y sede, sin ventas anuladas. Verificar con el escenario "Balance de Fiestas Patrias" adaptado a fechas relativas.

## 5. Extremo a extremo, documentación y suite

- [x] 5.1 Escribir una prueba de extremo a extremo de una tienda de ropa. Debe cubrir en orden:
  - margen objetivo por categoría;
  - un ingreso que sube el costo y deja productos con margen bajo;
  - un lote con el precio sugerido;
  - una campaña de descuento, un 3x2 y precio por docena;
  - un cupón con mínimo y límite;
  - ventas con personal y cupón;
  - una anulación que libera el cupón;
  - el reporte de promociones y el resumen con descuentos.

  Verificar que pasa.
- [x] 5.2 Documentar en `backend/README.md` la sección de precios y promociones: endpoints y permisos, márgenes y sugerido, reglas de aplicación, cupones y parámetros. Agregar el cambio al párrafo de pruebas y verificar que los ejemplos de la sección coinciden con la API.
- [x] 5.3 Correr la suite completa (`mvn -o test` desde `backend`) y verificar que termina sin fallas, incluido `ArquitecturaModulosTest`.
