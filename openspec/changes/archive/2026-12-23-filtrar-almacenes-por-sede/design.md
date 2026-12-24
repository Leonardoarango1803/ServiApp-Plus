# Design

## Context

- **Cómo se resuelve la sede.** `SedeConsulta` (en `compartido`) resuelve el acceso del usuario actual:
  - `accesibles()` devuelve vacío cuando hay acceso total;
  - `paraConsulta(sedeId)` valida el filtro y da 403 si la sede no es del usuario;
  - `tieneAcceso(sedeId)` responde por una sede.
- **Lo que ya filtra.** El plano (`AlmacenesApi.plano`) y el stock bajo mínimo (`ConsultasInventario.bajoMinimo`).
- **Lecturas sin filtro:**
  - `AlmacenesServicio`: `listar`, `consultar`, `ubicacionesDe` y `ubicacion`;
  - `ConsultasInventario`: `stockDe`, `disponibilidad` (detalle y tránsito), `lugaresConStock` y `kardex`;
  - `MatrizStockServicio.matriz`;
  - `MovimientosServicio.consultar`.
- **Quién más llama.** `VentasServicio` usa `InventarioApi.lugaresConStock` para armar el error `STOCK_INSUFICIENTE`.
- **Contexto de usuario.** Las rutas siempre corren con un usuario de empresa. Los procesos programados y la tienda pública no pasan por estas rutas, y `SedeConsulta` les da acceso total.

## Goals / Non-Goals

**Goals:**
- Que cada lectura de la API pública de almacenes e inventario respete las sedes del usuario, con la misma semántica que el resto del sistema:
  - un filtro `sedeId` ajeno da 403;
  - un registro puntual de otra sede da 404.
- No cambiar la forma de las respuestas existentes, salvo los campos nuevos.

**Non-Goals:**
- Filtrar las APIs internas entre módulos (`AlmacenesApi.almacen`, `almacenes`, `deSede`, `stockPorProductos`…), que usan procesos y validaciones que deben ver todo. La excepción es `lugaresConStock`, que solo se usa para un mensaje al usuario.
- Los reportes personalizados (issue #6) y la tienda web pública.
- Cambiar los permisos (`ALMACENES:VER`, `INVENTARIO:VER`).

## Decisions

### D1. El filtro vive en el servicio, no en el controlador

Cada método de servicio que atiende una ruta pública aplica `SedeConsulta`. Las pruebas que llaman al servicio desde otra ruta (por ejemplo, la venta) obtienen la misma regla.

- *Alternativa descartada:* un filtro HTTP o un aspecto por ruta. Habría que conocer la sede de cada recurso fuera del servicio y duplicaría la consulta.

### D2. Almacenes visibles en una sola consulta

- `AlmacenesServicio.listar(sedeId)` usa `sedes.paraConsulta(sedeId)`:
  - vacío: `findAllByOrderByCodigoAsc()`, como hoy;
  - con conjunto: `findBySedeIdInOrderByCodigoAsc(conjunto)`, un método nuevo del repositorio, sin migración.
- `consultar`, `ubicacionesDe` y `ubicacion` usan un método privado `almacenVisible(id)`. Lanza 404 "Almacén no encontrado" si el almacén no existe o si `!sedes.tieneAcceso(sedeId)`.
- `ubicacion` comprueba primero el almacén y después la ubicación, para que un almacén ajeno con una ubicación inexistente también dé 404 por el almacén.

### D3. Stock filtrado por los almacenes visibles

En `ConsultasInventario`, un ayudante `almacenesVisibles()` devuelve `Optional<Set<UUID>>`:

- vacío si hay acceso total;
- si no, los almacenes de las sedes accesibles, activos e inactivos, a través de `almacenes.todosDeSede(sede)` por cada sede.

Las empresas tienen pocas sedes, así que el costo es de una consulta por sede.

- **`stockDe(productoId, sedeId)`:**
  - Con `sedeId`, primero `sedes.paraConsulta(sedeId)` (403 si es ajena), y el conjunto queda en los almacenes de esa sede.
  - Filtra las filas de `Stock` por el conjunto antes de sumar y detallar.
- **`kardex`:**
  - Con `almacenId`: si el almacén no existe o no es visible, responde 404 "Almacén no encontrado". Hoy un almacén inexistente devuelve una lista vacía; el spec pide 404 para el ajeno y se iguala el inexistente, porque distinguirlos revelaría que existe.
  - Sin `almacenId`: filtra las líneas por el conjunto. El saldo de cada línea ya es por almacén, así que filtrar no altera los saldos mostrados.
- **Matriz:**
  - Con `almacenId` no visible: 400 `almacenId` "Almacén no encontrado", el mismo error que hoy para uno inexistente.
  - Sin `almacenId` y sin acceso total: suma `stockPorProductos(ids, almacenId)` por cada almacén visible.
  - *Alternativa descartada:* un método nuevo en el repositorio con `almacenId in (...)`. Es más eficiente, pero agrega una consulta al motor de inventario para un caso de pocas filas. Se puede optimizar después sin cambiar el spec.

### D4. Disponibilidad: detalle propio, total ajeno

- `otrosLugares` se filtra por el conjunto visible.
- Campo nuevo: `otrasSedes: List<StockSede(UUID sedeId, String sede, BigDecimal cantidad)>`.
  - Suma el stock positivo de los almacenes no visibles, agrupado por la sede del almacén.
  - Se ordena por cantidad descendente.
  - Con acceso total queda vacío, porque todo está en `otrosLugares`.
  - El código de la sede sale de `sedes.codigo(sedeId)`.
- **Mensaje:**
  - Lista primero los lugares visibles y después "30 unidades en la sede CENTRO".
  - "No hay en tienda ni en otros almacenes" solo cuando ambas listas están vacías.
- **`enTransito`:** solo los traslados con `sedeOrigenId` o `sedeDestinoId` accesibles. `totalEmpresa` sigue sumando todo el stock y todo el tránsito, por el spec de traslados.
- *Alternativa descartada:* ocultar las otras sedes por completo. El dueño eligió mostrar el total por sede para poder pedir un traslado.

### D5. Venta sin stock

- `InventarioApi.lugaresConStock(productoId)` pasa a devolver solo los lugares visibles para el usuario actual. Su javadoc lo dice.
- Método nuevo en `InventarioApi`: `List<StockSede> stockEnOtrasSedes(UUID productoId)`, con un record `StockSede` en la API del módulo.
- `VentasServicio` agrega ese dato al mensaje ("…; en otras sedes: 30 en CENTRO") y a la propiedad `otrasSedes` del error 422.
- `ConsultasInventario` reutiliza el mismo cálculo para la disponibilidad (D4).
- *Alternativa descartada:* un solo método que devuelva ambos. Cambiaría el contrato de `lugaresConStock` para su único llamador sin ganar nada.

### D6. Detalle de un movimiento

`MovimientosServicio.consultar(id)`:

1. Lee las líneas de kárdex del movimiento.
2. Si no hay acceso total, se queda con las de almacenes visibles.
3. Si no queda ninguna y el movimiento tenía líneas, responde 404 "Movimiento no encontrado".

Un movimiento sin líneas (no debería existir) se muestra como hoy. `vista(Movimiento)` recibe las líneas ya filtradas, y la reversión sigue usando la versión sin filtro.

### D7. Parámetro `sedeId`

- Se agrega `@RequestParam(required = false) UUID sedeId` a `GET /api/v1/almacenes` y a `GET /api/v1/inventario/productos/{productoId}/stock`, con su descripción en OpenAPI.
- `RutasApiTest` debe seguir pasando: el parámetro es opcional y no cambia la ruta.

## Risks / Trade-offs

- **[Front que asumía ver todos los almacenes]** Una pantalla de traslado que liste los almacenes de destino de otra sede dejaría de verlos. → El traslado entre sedes elige la **sede** de destino, no el almacén, y el almacén de recepción lo elige quien recibe (`traslados-sedes`), así que no se rompe ningún flujo del spec.
- **[Kárdex de un almacén inexistente]** Pasa de lista vacía a 404. → Es un cambio menor de comportamiento. Se anota en el README del backend. Ninguna prueba depende de la lista vacía (se verifica al implementar).
- **[Costo de `almacenesVisibles`]** Hace una consulta por sede accesible. → Las empresas tienen pocas sedes. Si crece, se agrega `findBySedeIdIn`.
- **[Total de la empresa visible]** `totalEmpresa` sigue mostrando el stock de toda la empresa a un usuario limitado. → El dueño aceptó mostrar el total por sede, que ya revela lo mismo. No revela almacenes ni ubicaciones.

## Migration Plan

Sin migraciones de base de datos. Se despliega con el jar. Para volver atrás basta con desplegar la versión anterior: no hay datos nuevos.
