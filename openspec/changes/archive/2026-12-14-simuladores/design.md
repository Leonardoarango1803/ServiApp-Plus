# Design

## Context

- Ventas, inventario, catálogo y precios son módulos Spring Modulith. Un módulo solo usa la API pública de otro (paquete raíz) o contratos de `compartido.api`. `ArquitecturaModulosTest` lo verifica.
- Datos que ya existen:
  - `venta_linea` tiene cantidad, precio, descuento, subtotal y promoción.
  - `venta` tiene `descuento_cupon`, estado y `movimiento_id`.
  - El kárdex guarda en cada salida de venta un `costo_unitario` igual al costo promedio de ese momento, y es inmutable.
  - Una anulación crea un movimiento de reversión. Basta excluir las ventas ANULADAS.
- `MotorPromociones` (puro) y la validación de promociones viven en `pe.gestion.precios.promociones`, un paquete interno.
- Flyway es global: la última versión de empresa es V1_24 y la de control V1_10.
- No hay librería de Excel en el repositorio local de Maven y se trabaja sin conexión.

## Goals / Non-Goals

**Goals:**
- Cálculos puros (prorrateo, rentabilidad, simulación, aprendizaje, equilibrio) con pruebas unitarias y fechas fijas.
- Leer ventas e inventario en pocas consultas por rango, sin recorrer venta por venta.
- Que el módulo nuevo dependa de otros sin crear ciclos.

**Non-Goals:**
- Prorratear gastos fijos o planilla por producto.
- Elasticidad estadística: el aprendizaje es un promedio ponderado simple.
- Recalcular escenarios guardados.
- Incluir los días que solo tienen reporte diario, porque no tienen productos.

## Decisions

### D1. Módulo Maven `tienda/simuladores` y módulo de plataforma `SIMULADORES`
- **Maven.** Paquete `pe.gestion.simuladores`, con los subpaquetes `datos`, `calculo` (puro), `servicio` y `web`. Depende de `compartido`, `catalogo`, `inventario`, `ventas` y `precios`. Ninguno de ellos depende de simuladores.
- **Control (`V1_11__simuladores.sql`).**
  - Módulo `SIMULADORES`, que depende de `PRECIOS`, en los planes PRUEBA y PRO.
  - Permisos `SIMULADORES:VER` y `SIMULADORES:SIMULAR`.
  - Parámetros `ESTIMACION_PROMOCIONES` (TEXTO `MANUAL`) y `PERIODO_BASE_DIAS` (ENTERO `28`).
- **Alternativa descartada:** ponerlo dentro de `tienda/precios`. La rentabilidad es sobre todo de ventas e inventario, y un módulo aparte se puede vender en otro plan.

### D2. Datos de ventas: `VentasApi.lineasVendidas`
- **Contrato.** `List<LineaVendida> lineasVendidas(LocalDate desde, LocalDate hasta, UUID sedeId, Collection<UUID> productoIds)`. Cada línea trae `ventaId`, `fecha` (Lima), `sedeId`, `productoId`, `cantidad`, `precioUnitario`, `bruto`, `descuento`, `cuponProrrateado`, `promocionId` y `movimientoId`.
- **Consulta.** Una sola sobre `venta_linea` y `venta`, de ventas CONFIRMADAS. Una colección vacía o nula de productos significa todos.
- **Prorrateo del cupón.** Se calcula en ventas con una función pura (`Prorrateo`): reparte en proporción al importe neto de la línea con HALF_UP a 2 decimales, y deja el residuo en la línea de mayor importe (la primera, si empatan).

### D3. Costo de lo vendido: `InventarioApi.costosDeSalida`
- `Map<UUID, Map<UUID, BigDecimal>> costosDeSalida(Collection<UUID> movimientoIds)` da, por movimiento y producto, la suma de `-cantidad × costo_unitario` de sus filas de kárdex con cantidad negativa.
- Se consulta en lotes de 1000 movimientos.
- El costo de una línea es `costoMovimiento(producto) × cantidadLinea / cantidadTotalDelProductoEnLaVenta`. Así se cubren dos líneas del mismo producto en una venta.
- Para la simulación de precio se agrega `Map<UUID, BigDecimal> stockTotal(Collection<UUID> productoIds)`.

### D4. `PreciosApi` pública en `pe.gestion.precios`
Los records van en el paquete raíz para no exponer clases internas:
- `List<PromocionInfo> promociones()`: definiciones con fechas, alcance, sedes, días, `creadoEn` y estado.
- `PromocionSimulada validarPromocion(PromocionDatos)`: reusa la validación de `PromocionesServicio` sin guardar y lanza los mismos errores.
- `BigDecimal descuento(PromocionSimulada, BigDecimal cantidad, BigDecimal precio)`: delega en `MotorPromociones.descuento`.
- `Map<UUID, BigDecimal> costosBase(Collection<UUID>)`: usa `Tarifario` según `BASE_COSTO_PRECIO`; los productos sin costo no aparecen.
- `Set<UUID> productosAlcanzados(PromocionSimulada, Collection<UUID> productoIds)`: los productos activos que alcanza, con las subcategorías; con `productoIds` nulo, todos. Se resuelve en una sola lectura del catálogo en vez de preguntar producto por producto.
- `UUID crearPromocion(PromocionDatos)`.

`PromocionDatos` es el mismo record del CRUD, que pasa al paquete raíz. El controlador de promociones sigue igual.

### D5. Cálculos puros (`calculo`)
- **`Rentabilidad`.** Agrupa las líneas con costo por producto o categoría y calcula:
  - margen = neta − costo;
  - margen sobre la venta = margen × 100 / neta;
  - margen sobre el costo = margen × 100 / costo;
  - participación = margen × 100 / margen total;
  - posición según el orden pedido.

  Los porcentajes van a 2 decimales y son nulos cuando el divisor es 0.
- **`SimuladorPromocion`.** Recibe:
  - unidades del período base y días base;
  - líneas base por producto (cantidad);
  - precio actual y costo;
  - días en que rige la promoción (fechas desde–hasta filtradas por días de la semana);
  - una función de descuento;
  - el aumento.

  Por producto:
  - descuento por unidad = Σ descuento(línea a precio actual) / Σ unidades;
  - unidades sin promoción = unidades/día × días;
  - unidades con promoción = sin × (1 + a);
  - equilibrio = (p − c) / (p − c − d) − 1, o nulo si p − c − d ≤ 0.

  El total usa las mismas fórmulas con las sumas. Las unidades van a 2 decimales y los montos se redondean al final.
- **`AprendizajeAumento`.** Recibe, por promoción pasada, sus fechas y alcance, y las unidades por producto y día. Aplica las reglas del spec (mínimo de 7 días o terminada, al menos 5 unidades previas, ponderado) y devuelve el aumento, las promociones usadas y el nivel (`PRODUCTO` o `CATEGORIA`). Si no hay datos, devuelve vacío.
- **`SimuladorPrecio`.** Calcula, por producto:
  - el margen por unidad actual y el nuevo;
  - las unidades del período = base × (1 + v);
  - las unidades para igualar = base × m_actual / m_nuevo;
  - la variación de equilibrio;
  - el valor del stock a cada precio.

  `bajoCosto` es m_nuevo ≤ 0.

### D6. Estimación y configuración
- `GET`/`PUT /api/v1/simuladores/configuracion` con `{estimacion: MANUAL|HISTORIAL, periodoBaseDias: 7..365}` se guarda en `Parametros` de la empresa.
- En `HISTORIAL`, el servicio:
  1. carga las promociones con `PreciosApi.promociones()`;
  2. pide `lineasVendidas` desde el inicio del período base de la promoción más antigua relevante;
  3. llama a `AprendizajeAumento`.

  Si no hay datos, usa el aumento del usuario (o 0) con `sinHistorial = true`.
- La respuesta trae `aumento`, `origenAumento` (`MANUAL` | `HISTORIAL`), `nivelAprendizaje`, `promocionesUsadas` y `sinHistorial`.

### D7. Escenarios
- **Tabla (`V1_25__simuladores.sql`).** `escenario_simulacion`:
  - `id`, `nombre`, `tipo` (PROMOCION | PRECIO);
  - `datos` JSONB, `resultado` JSONB;
  - `promocion_id`, `desde_precio`;
  - columnas de auditoría.
- **Guardar.** `POST /escenarios` recibe `{nombre, tipo, simulacion}`. Recalcula la simulación con esos datos y guarda la entrada y el resultado, para que el resultado venga del servidor y no del cliente.
- **Crear la promoción.** `POST /escenarios/{id}/promocion` exige `PRECIOS:PROMOCIONES` por código (`UsuarioActual` con la autoridad) además de SIMULAR. Llama a `PreciosApi.crearPromocion` y guarda `promocion_id`. Un segundo intento responde 409.
- **Comparación.** Lee `lineasVendidas` del rango transcurrido con sus costos. Lo estimado se escala por días transcurridos / días totales, contando solo los días en que rige. Devuelve filas por producto y total con estimado, real y desviación (nula si lo estimado es 0), más `parcial`.

### D8. Exportación sin dependencias
- `formato=csv|xlsx` en `GET /rentabilidad`, `GET /escenarios/{id}` y `GET /escenarios/{id}/comparacion`. Sin `formato`, la respuesta es JSON. Cualquier otro valor da un error de validación en `formato`.
- Una clase `Tabla` (encabezados, filas y totales) se escribe con:
  - `Csv`: BOM UTF-8, comas, comillas cuando hacen falta y números con `toPlainString`;
  - `Xlsx`: zip con `[Content_Types].xml`, `_rels/.rels`, `xl/workbook.xml`, `xl/_rels/workbook.xml.rels` y `xl/worksheets/sheet1.xml`, con cadenas en línea (`t="inlineStr"`) y números `<v>`.
- Se responde con `Content-Disposition: attachment` y el tipo MIME correspondiente.
- **Alternativa descartada:** Apache POI o fastexcel. Habría que descargarlas y agregar peso por una sola hoja simple.

### D9. API
| Ruta | Permiso |
|---|---|
| `GET /api/v1/simuladores/rentabilidad?desde&hasta&sedeId&categoriaId&agrupar=PRODUCTO\|CATEGORIA&orden=MARGEN\|VENTA\|UNIDADES\|MARGEN_PORCENTAJE&formato` | VER |
| `GET`/`PUT /api/v1/simuladores/configuracion` | SIMULAR |
| `POST /api/v1/simuladores/promocion` `{promocion, baseDesde, baseHasta, aumento}` | SIMULAR |
| `POST /api/v1/simuladores/precio` `{productoIds \| categoriaId, precio \| porcentaje, variacionUnidades, desde, baseDesde, baseHasta}` | SIMULAR |
| `GET`/`POST /api/v1/simuladores/escenarios`, `GET`/`DELETE /{id}` | VER / SIMULAR |
| `POST /escenarios/{id}/promocion` | SIMULAR + PRECIOS:PROMOCIONES |
| `GET /escenarios/{id}/comparacion?formato` | VER |

Por defecto, `desde` y `hasta` de la rentabilidad son los últimos 30 días hasta hoy.

## Risks / Trade-offs

- [Rangos largos con muchas líneas] → Una consulta por rango con solo las columnas necesarias, costos en lotes de 1000 movimientos, y un rango de rentabilidad de hasta 366 días (más da un error de validación).
- [El aprendizaje puede dar aumentos extremos con pocos datos] → Mínimos de 7 días y 5 unidades, y la respuesta muestra las promociones usadas para que el usuario lo juzgue.
- [El costo de salida es el promedio del momento, no el costo de compra exacto del lote] → Es la política de costos del inventario, y se documenta.
- [El xlsx escrito a mano puede no abrir en algún programa] → Usar el XML mínimo de SpreadsheetML que aceptan Excel y LibreOffice, y una prueba que abre el zip y verifica sus partes.
- [`PromocionDatos` pasa al paquete raíz de precios] → Solo cambia el import en precios. El JSON de la API no cambia.

## Migration Plan

1. Control `V1_11__simuladores.sql`: el módulo, los permisos, los planes y los parámetros.
2. Empresa `V1_25__simuladores.sql`: la tabla `escenario_simulacion`.
3. `EsquemaAnterior.SIN_SIMULADORES` y las pruebas de migración pasan a esperar la versión 1.25.

Para revertir, basta desactivar el módulo SIMULADORES: ninguna tabla existente cambia.
