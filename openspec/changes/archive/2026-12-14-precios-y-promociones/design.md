# Design

## Context

- **Catálogo.** El producto guarda un solo `precio` y un `costo` en `tienda/catalogo`. `costo` es el costo promedio: el motor de inventario lo recalcula en cada ingreso con costo (`MotorInventario` → `CatalogoApi.actualizarCosto`). El catálogo ya calcula el margen como `(precio − costo) / costo × 100` y advierte `MARGEN_NEGATIVO`. Las categorías tienen `padreId`, pero `CatalogoApi` no las expone.
- **Último costo.** Ya está en el kárdex de inventario (`kardex.costo_unitario` de cada movimiento de ingreso), pero ninguna API lo devuelve.
- **Venta detallada.** `VentasServicio.crear` arma cada línea con `precioUnitario` (por defecto el precio del catálogo) y `descuento` (manual, o el porcentaje de personal). `venta.descuento` es la suma de los descuentos de línea. La fecha de la venta es `OffsetDateTime.now()`. `venta_linea` no guarda origen del descuento.
- **Módulos y dependencias.** Los módulos dependen de las API de otros (`ventas` → `catalogo`, `almacenes`, `inventario`) o de contratos en `compartido.api` implementados en otro módulo y opcionales vía `ObjectProvider` (por ejemplo `RegistroCaja` y `CargosPersonal`). `ArquitecturaModulosTest` prohíbe ciclos.
- **Migraciones y tareas.** La última migración de empresa es `V1_21__notificaciones.sql` y la última de control `V1_9`. Las tareas por empresa siguen el patrón de `ResumenesProgramados`: cron cada 15 minutos en America/Lima, recorre `EmpresasActivas`, usa `ContextoEmpresa.ejecutarComo` y se desactiva en las pruebas por propiedad.

## Goals / Non-Goals

**Goals:**
- El precio base sigue en el catálogo. Ventas no cambia la forma de obtenerlo, y todo cambio, venga de donde venga, deja historial.
- La regla de qué promoción y qué cupón se aplica vive en un solo lugar, calculado sin base de datos, para probar cada escenario con pruebas unitarias.
- Ventas no depende del módulo nuevo. Sin PRECIOS activo, la venta se comporta exactamente como hoy.
- El límite de usos de un cupón se respeta con ventas simultáneas.

**Non-Goals:**
- Precios distintos por sede o por lista de clientes: el precio base sigue siendo uno por producto.
- Prorratear el descuento del cupón entre las líneas.
- Promociones de combo o de regalo de otro producto (lleva A, gratis B).
- Simuladores de rentabilidad de promociones (cambio posterior de la hoja de ruta).
- Calendario de feriados.

## Decisions

### D1. Módulo Maven `tienda/precios` y módulo de plataforma `PRECIOS`

- **Maven.** Módulo nuevo `tienda/precios` con los paquetes `servicio` (historial, programados, lotes, márgenes, sugeridos) y `promociones` (promociones, cupones, motor, usos y reporte), más `datos` y `web`. Depende de `compartido`, `catalogo` e `inventario`.
- **Plataforma.** El módulo `PRECIOS` depende de `VENTAS` y está en los planes PRUEBA y PRO (`…0001` y `…0003`). Sus permisos son `PRECIOS:VER`, `PRECIOS:CAMBIAR` y `PRECIOS:PROMOCIONES`. Todo va en la migración de control `V1_10__precios.sql`, junto con los parámetros `MARGEN_OBJETIVO` (NUMERO, 30), `BASE_COSTO_PRECIO` (TEXTO: `PROMEDIO` o `ULTIMA_COMPRA`; por defecto `PROMEDIO`) y `REDONDEO_PRECIO` (TEXTO: `0.10`, `0.50`, `1.00` o `NINGUNO`; por defecto `0.10`).

*Alternativa:* poner precios en `catalogo` y promociones en `ventas`. Se descartó porque mezcla un módulo contratable con dos que no lo son, y las promociones necesitan tablas y permisos propios.

### D2. Historial del precio en el catálogo

El historial pertenece a quien guarda el precio:
- **Tabla.** `producto_precio_historial (producto_id, anterior, nuevo, origen, motivo, usuario_id, registrado_en)` va en el catálogo, migración `V1_22__precio_historial.sql`.
- **Catálogo.** `ProductosServicio.editar` registra `CATALOGO` cuando cambia el precio.
- **Contrato.** `CatalogoApi` gana `cambiarPrecio(productoId, precio, origen, motivo)`, `historialPrecio(productoId)` y `categorias()` (id, nombre, padreId, para la herencia de márgenes y el alcance de promociones). El módulo de precios usa solo estos métodos.

Así el historial existe aunque PRECIOS esté inactivo, como pide el spec.

### D3. Último costo de compra

`InventarioApi` gana `ultimosCostos(Collection<UUID>)`: el `costo_unitario` del último registro de kárdex con cantidad positiva y costo, de un movimiento de tipo INGRESO. Un producto sin ingresos con costo usa el costo promedio. Es una sola consulta con `DISTINCT ON (producto_id)` ordenada por `registrado_en DESC`.

### D4. Margen objetivo y precio sugerido

- **Tabla.** `margen_objetivo (id, categoria_id NULL, producto_id NULL, porcentaje)`, con exactamente uno de los dos ids y único parcial por cada uno.
- **Resolución.** El margen sale del producto, si no de su categoría subiendo por `padreId` hasta encontrar uno, y si no del parámetro de empresa. La respuesta incluye el `origen` del margen (`PRODUCTO`, `CATEGORIA` con su id, o `EMPRESA`).
- **Precio sugerido.** `redondearArriba(costoBase × (1 + margen/100), múltiplo)` con `BigDecimal`: `ceil(x / m) × m`, escala 2. Costo base 0 → sin sugerido y `motivo: SIN_COSTO`.
- **Margen bajo.** Se calcula al consultar sobre los productos activos, sin guardar nada.

### D5. Cambios programados y lotes

- **Tablas.** `precio_programado (id, producto_id, precio, desde DATE, estado PENDIENTE|APLICADO|CANCELADO, motivo, lote_id NULL, creado_por, creado_en, aplicado_en)`, con único parcial `(producto_id, desde)` donde PENDIENTE. `precio_lote (id, criterio JSON, modo PORCENTAJE|SUGERIDO, porcentaje, desde NULL, productos, creado_por, creado_en)`.
- **Aplicación.** `ProgramadosServicio.aplicarVencidos(hoy)` aplica en orden de `desde` los PENDIENTES con `desde ≤ hoy` vía `CatalogoApi.cambiarPrecio(…, PROGRAMADO)`. Se llama:
  - desde la tarea `PreciosProgramados` (cada 15 minutos, por empresa con PRECIOS activo, propiedad `app.precios.programado`, falsa en las pruebas);
  - al inicio de cada cálculo de venta mediante el contrato de D6, para no vender con el precio viejo si la tarea se atrasa.
- **Lotes.** La simulación y la aplicación comparten un solo cálculo. Aplicar inmediato llama a `cambiarPrecio(…, LOTE)` por producto en una transacción. Con `desde` futuro, crea programados con `lote_id`. Los productos sin cambio, porque el nuevo precio es igual o no tienen sugerido, aparecen en la simulación como omitidos con su motivo.

### D6. Contrato `PromocionesVenta` en `compartido.api`

Ventas no conoce el módulo de precios. Usa un contrato opcional (`ObjectProvider`), implementado por `tienda/precios`:

```java
interface PromocionesVenta {
  record Linea(UUID productoId, BigDecimal cantidad, BigDecimal precioBase,
               BigDecimal precioUnitario, BigDecimal descuentoManual, BigDecimal descuentoPersonal) {}
  record LineaResultado(BigDecimal descuento, UUID promocionId, String promocion, String origen) {} // origen: PROMOCION | PERSONAL | MANUAL | NINGUNO
  record CuponResultado(UUID cuponId, String codigo, boolean valido, String motivo, BigDecimal falta, BigDecimal descuento) {}
  record Resultado(List<LineaResultado> lineas, CuponResultado cupon) {}
  boolean disponible();                                   // módulo PRECIOS activo
  Resultado calcular(UUID sedeId, OffsetDateTime momento, List<Linea> lineas, String cupon);
  void registrarUso(UUID ventaId, List<UUID> lineaIds, UUID sedeId, OffsetDateTime momento, List<Linea> lineas, Resultado r);
  void liberar(UUID ventaId);
}
```

- **Sin contrato.** Si no hay implementación o `disponible()` es falso, ventas calcula como hoy, y una venta con `cupon` se rechaza con 422 `CUPONES_NO_DISPONIBLES`.
- **Personal frente a promoción.** Ventas calcula el descuento de personal de cada línea y se lo pasa al contrato, que elige el mayor entre él y la mejor promoción.
- **Cupón.** El cupón va después de resolver las líneas, porque su base depende de qué líneas quedaron con promoción.

*Alternativa:* que ventas dependa del módulo de precios. Se descartó porque el reporte de promociones necesita leer ventas, y eso arma un ciclo.

### D7. Motor de promociones puro

`MotorPromociones` recibe las promociones candidatas ya cargadas (vigentes en la fecha, ACTIVAS, con la sede y el día de la semana que corresponden), el mapa de categorías expandido con sus descendientes y las líneas. Por cada línea sin precio ni descuento manual, calcula el descuento de cada promoción que alcanza al producto:
- DESCUENTO: `% × importe`, o `monto × cantidad` sin pasar el importe;
- NXM: `floor(cantidad / N) × (N − M) × precio`;
- PRECIO_CANTIDAD: `(precioBase − precioEscala) × cantidad`.

Elige el mayor (empate: `hasta` menor y luego `creado_en` menor) y lo compara con el de personal. Todo se redondea HALF_UP a 2 decimales por línea. `MotorCupones` valida y calcula el cupón con el mismo estilo. Los dos se prueban con pruebas unitarias, sin Spring.

**Modelo.**
- `promocion (id, nombre, tipo, porcentaje, monto, lleva, paga, desde, hasta, dias_semana SMALLINT bitmask NULL, estado ACTIVA|PAUSADA, creado_por, creado_en)`.
- `promocion_producto (promocion_id, producto_id)` y `promocion_categoria (promocion_id, categoria_id)`.
- `promocion_sede (promocion_id, sede_id)`.
- `promocion_escala (promocion_id, desde_cantidad, precio)`.

Las candidatas se cargan con una consulta por fecha y se filtran en memoria; una tienda tiene pocas promociones a la vez.

### D8. Cupones y usos

- **Tablas.**
  - `cupon (id, codigo, codigo_normalizado UNIQUE, tipo PORCENTAJE|MONTO, valor, tope, minimo, limite_usos, acumulable, desde, hasta, activo, …)`. El código se normaliza con `upper(trim(codigo))`.
  - `uso_promocion (id, venta_id, venta_linea_id, promocion_id, sede_id, fecha, unidades, descuento, anulado)`.
  - `uso_cupon (venta_id PK, cupon_id, sede_id, fecha, descuento, anulado)`.
- **Registro.** `registrarUso` corre dentro de la transacción de la venta (misma base de empresa y transacción primaria). Bloquea la fila del cupón con `PESSIMISTIC_WRITE` (`SELECT … FOR UPDATE`), vuelve a contar los usos no anulados y, si llegó al límite, lanza `CUPON_NO_VALIDO`/`AGOTADO`. Eso revierte toda la venta, stock incluido. Con el bloqueo, la segunda venta simultánea espera y ve el conteo actualizado.
- **Liberación.** `liberar` marca `anulado` en los usos de la venta, dentro de la anulación.
- **Reporte.** El reporte de promociones lee solo `uso_promocion` y `uso_cupon`, sin tocar ventas.

*Alternativa:* un contador `usos` en el cupón. Se descartó porque contar los usos no anulados no se desajusta con las anulaciones.

### D9. Cambios en ventas

- **Migración `V1_23__ventas_promociones.sql`.** Agrega `venta_linea.promocion_id`, `venta_linea.origen_descuento`, `venta.cupon_id`, `venta.cupon_codigo`, `venta.descuento_cupon NUMERIC(14,2) DEFAULT 0` y `reporte_diario.descuentos NUMERIC(14,2) DEFAULT 0` (CHECK ≥ 0).
- **Totales.** `venta.descuento` sigue siendo la suma de los descuentos de línea. `total = subtotal − descuento − descuento_cupon`.
- **Cálculo previo.** `VentasServicio.crear` separa el cálculo en `calcular(solicitud)`, que no guarda nada. `POST /api/v1/ventas/calculo` (VENTAS:CREAR) lo expone con el mismo cuerpo de la venta. Los pagos son opcionales y no se valida stock.
- **Venta.** `POST /api/v1/ventas` acepta `cupon`. Tras guardar la venta y sus líneas, llama a `registrarUso`. La anulación llama a `liberar`.
- **Resumen.** El resumen agrega `descuentos` por día con la regla del spec. El reporte diario acepta y corrige `descuentos`, y el cambio queda en su historial.

### D10. API

| Ruta | Permiso |
|---|---|
| `GET /api/v1/precios/productos/{id}` (precio, costos, margen, sugerido, programados), `GET …/{id}/historial` | PRECIOS:VER |
| `PUT /api/v1/precios/productos/{id}` `{precio, motivo, desde?}` (sin `desde` o con hoy aplica ya; con fecha futura programa) | PRECIOS:CAMBIAR |
| `DELETE /api/v1/precios/programados/{id}` | PRECIOS:CAMBIAR |
| `POST /api/v1/precios/lotes/simulacion`, `POST /api/v1/precios/lotes` | PRECIOS:CAMBIAR |
| `GET`/`PUT /api/v1/precios/margenes` (empresa, base de costo y redondeo), `PUT`/`DELETE …/margenes/categorias/{id}`, `…/margenes/productos/{id}` | VER / CAMBIAR |
| `GET /api/v1/precios/margen-bajo?categoriaId` | PRECIOS:VER |
| `GET`/`POST /api/v1/promociones`, `GET`/`PUT /{id}`, `POST /{id}/pausa`, `POST /{id}/reanudacion` | VER / PROMOCIONES |
| `GET`/`POST /api/v1/cupones`, `GET`/`PUT /{id}`, `POST /{id}/desactivacion` | VER / PROMOCIONES |
| `GET /api/v1/promociones/reporte?desde&hasta&sedeId` | PRECIOS:VER |

Todas llevan `@RequiereModulo(Modulos.PRECIOS)`.

## Risks / Trade-offs

- [El cupón no se prorratea entre líneas, así que un análisis por producto ve el importe antes del cupón] → El descuento del cupón queda en la venta y en `uso_cupon`. Prorratear se puede agregar después sin cambiar la API.
- [El bloqueo del cupón serializa las ventas que usan el mismo cupón] → Solo afecta a ventas con ese cupón, y el bloqueo dura lo que dura la transacción de la venta.
- [Un cambio programado no se aplica si PRECIOS se desactiva] → Queda PENDIENTE y se aplica al reactivar. La consulta del producto muestra los programados pendientes.
- [La venta usa `now()`, así que las pruebas de vigencia dependen de la fecha real] → Las pruebas de integración crean promociones con fechas relativas a hoy y con el día de la semana de hoy. Los casos de fechas fijas (Fiestas Patrias, martes) van en las pruebas unitarias del motor.
- [Muchas promociones o categorías profundas encarecen el cálculo de cada venta] → Las candidatas se filtran por fecha en la base, y el árbol de categorías se carga una vez por cálculo.
- [Un cliente envía `precioUnitario` igual al precio base] → Cuenta como precio base y la línea recibe promoción. Solo un precio distinto la excluye.

## Migration Plan

1. **Control `V1_10__precios.sql`.** Módulo, dependencia, permisos, planes y parámetros. Las empresas existentes reciben el módulo según su plan, como en los cambios anteriores.
2. **Empresa.**
   - `V1_22__precio_historial.sql` (catálogo).
   - `V1_23__ventas_promociones.sql` (ventas).
   - `V1_24__precios.sql` (precios, promociones, cupones y usos).

   Todas son aditivas, con valores por defecto: las ventas y los reportes existentes quedan con descuentos de cupón y del día en 0 y sin promoción.
3. **Pruebas.** Agregar `SIN_PRECIOS` a `EsquemaAnterior`, y que las pruebas de migración apliquen ese esquema y esperen la versión `1.24`.
4. **Reversión.** Desactivar el módulo PRECIOS en los planes deja la venta como antes. Las columnas nuevas no estorban.
