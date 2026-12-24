# Design

## Context

- **Cómo se arma un reporte.**
  - `ReportesServicio` resuelve la fuente con `CatalogoFuentes.exigir` (módulo activo y permiso de ver).
  - Luego llama a `EjecucionReportes.ejecutar` (ejecución y vista previa) o a `ejecutarTodo` (descarga).
  - Las dos pasan por `EjecucionReportes.correr`, que llama a `ConstructorConsulta.armar`.
  - `armar` es puro: arma un `FROM <vista> WHERE …` común para las consultas de datos, conteo y totales, o para el `ROLLUP` agrupado, con parámetros posicionales.
- **Quién más ejecuta.** Nadie fuera del módulo `reportes`: `EjecucionReportes` solo lo llama `ReportesServicio`, y ningún proceso programado ejecuta reportes.
- **Las vistas `rpt_*` solo exponen el nombre de la sede.** Lo muestran como campo `sede` (TEXTO), no su id, y `rpt_kardex` no tiene sede. Para filtrar por `SedeConsulta.accesibles()`, que da ids, cada vista necesita una columna `sede_id`. Esto obliga a una migración, a diferencia de `filtrar-almacenes-por-sede`.
- **`SedeConsulta` (en `compartido.api`).**
  - `accesibles()` devuelve vacío con acceso total: permiso `CONFIGURACION:TODAS_LAS_SEDES`, acceso de soporte o proceso sin usuario de empresa.
  - `visible(sedeId)` trata un registro sin sede como de toda la empresa, visible para todos.
  - `GastosFijosServicio.listar` aplica la misma regla: "Lo de toda la empresa (sin sede) siempre entra".
- **Dependencias.** `reportes` solo depende de `compartido`, donde están `SedeConsulta` y `FuenteReporte`. No hace falta tocar `ArquitecturaModulosTest`.

### Inventario de las fuentes

Las 13 fuentes que publican hoy los módulos. Todas tienen sede. Las tablas base tienen `sede_id NOT NULL`, salvo `gasto_fijo`.

| Fuente | Módulo | Vista (migración vigente) | Sede de la fila | Columna nueva `sede_id` | ¿Filas sin sede? |
|---|---|---|---|---|---|
| `VENTAS_LINEAS` | ventas | `rpt_ventas_lineas` (V1_56) | Sede de la venta, también en las filas `DEVOLUCION` | `v.sede_id` en las dos ramas del `UNION ALL` | No |
| `VENTAS_DEVOLUCIONES` | ventas | `rpt_ventas_devoluciones` (V1_56) | Sede donde se registró la devolución | `d.sede_id` | No |
| `VENTAS` | ventas | `rpt_ventas` (V1_56) | Sede de la venta | `v.sede_id` | No |
| `VENTAS_PAGOS` | ventas | `rpt_ventas_pagos` (V1_27) | Sede de la venta o del reporte diario | `v.sede_id` / `r.sede_id` en cada rama | No |
| `CUENTAS_POR_COBRAR` | ventas | `rpt_cuentas_cobrar` (V1_27) | Sede de la cuenta | `c.sede_id` | No |
| `COBROS` | ventas | `rpt_cobros` (V1_27) | Sede del cobro | `c.sede_id` | No |
| `STOCK` | inventario | `rpt_stock` (V1_28) | Sede del almacén | `a.sede_id` | No |
| `KARDEX` | inventario | `rpt_kardex` (V1_28) | Sede del almacén, sin campo `sede` visible | `a.sede_id` | No |
| `COMPRAS_LINEAS` | compras | `rpt_compras_lineas` (V1_29) | Sede de la compra | `c.sede_id` | No |
| `CUENTAS_POR_PAGAR` | compras | `rpt_cuentas_pagar` (V1_29) | Sede del documento por pagar | `d.sede_id` | No |
| `CAJA_MOVIMIENTOS` | caja | `rpt_caja_movimientos` (V1_30) | Sede de la sesión de caja | `se.sede_id` | No |
| `CIERRES_CAJA` | caja | `rpt_cierres_caja` (V1_30) | Sede de la sesión de caja | `se.sede_id` | No |
| `GASTOS` | finanzas | `rpt_gastos` (V1_31) | Sede del gasto fijo | `g.sede_id`, agregada al CTE `base` y al `SELECT` final | **Sí**: gastos de toda la empresa |

Fuentes sin sede: ninguna hoy. La decisión del dueño (abajo) cubre las filas sin sede de `GASTOS` y las fuentes futuras que no tengan sede.

## Goals / Non-Goals

**Goals:**
- Que la ejecución, la vista previa y la descarga respeten las sedes del usuario con la misma semántica que `SedeConsulta.visible`. El comportamiento está en los specs de `tienda/fuentes-reporte` y `plataforma/acceso-sedes`.
- Que una fuente nueva no pueda quedar sin filtrar por olvido.
- Que con acceso total el SQL generado sea idéntico al de hoy.

**Non-Goals:**
- Un parámetro `sedeId` en la ejecución, la vista previa o la descarga. Hoy se filtra por sede con el campo `sede`. Agregar el parámetro es una mejora aparte.
- Agregar el campo visible `sede` a `KARDEX`. Sería un campo nuevo del catálogo, fuera del issue.
- Indicar en el PDF o en la auditoría `REPORTES.REPORTE_EXPORTADO` que el reporte se limitó a las sedes del usuario.
- Cambiar el catálogo de fuentes, los permisos o la lista de reportes guardados. Un reporte guardado sigue siendo de la empresa y cada usuario lo ve con sus sedes.

## Decisions

### D1. Columna `sede_id` oculta en cada vista

Cada módulo dueño de vistas agrega una migración con `CREATE OR REPLACE VIEW`. Copia la definición vigente (ver la tabla) y agrega `sede_id` como **última** columna: PostgreSQL permite agregar columnas al final sin `DROP`, así que no se rompen las columnas existentes.

- Una migración por módulo: ventas, inventario, compras, caja y finanzas. Usan las siguientes versiones libres de `db/empresa`, hoy V1_59 a V1_63. Se confirman al implementar, por si otro cambio en curso toma alguna.
- La columna **no** se declara como `Campo`. Por eso no aparece en el catálogo y `ValidadorDefinicion` rechaza usarla en columnas, filtros, orden o agrupación.
- *Alternativa descartada:* filtrar por el nombre de la sede (`sede = ANY(nombres)`). Los nombres pueden repetirse o cambiar, y `KARDEX` no tiene el campo.
- *Alternativa descartada:* un `JOIN` con la tabla base dentro del motor de reportes. El motor tendría que conocer las tablas internas de cada módulo, contra el diseño de las fuentes.

### D2. La fuente declara su columna de sede

`FuenteReporte` agrega el método abstracto `String columnaSede()`. Devuelve la columna de la vista, o `null` si la fuente es de toda la empresa.

- El record `Simple` agrega el componente `columnaSede` después de `campoFecha`. Las 13 declaraciones de `FuentesReporte*` pasan `"sede_id"`.
- **Sin valor por defecto:** un método `default` que devuelva `null` haría que una fuente nueva quedara sin filtrar por olvido, que es el defecto de este issue.
- `CatalogoFuentes.verificar` valida que la columna, si no es nula, sea un identificador simple (`[a-z_][a-z0-9_]*`), igual que la vista y las columnas. Así el SQL nunca recibe otra cosa.
- Una prueba de integración fija el inventario: todas las fuentes registradas declaran columna de sede. Si alguien agrega una fuente de toda la empresa, la prueba falla hasta que se agregue a una lista explícita de excepciones.

### D3. La condición de sedes vive en `ConstructorConsulta`

`ConstructorConsulta.armar` recibe un argumento nuevo: `Set<UUID> sedes`, donde `null` significa sin límite.

- Si la fuente tiene `columnaSede()` y `sedes` no es nulo, agrega como **primera** condición del `WHERE`:
  - `(<columnaSede> IS NULL OR <columnaSede> = ANY(?))`;
  - el parámetro es `Lista("uuid", sedes)`.
- Los filtros del usuario se suman con `AND`. El `WHERE` es común a las consultas de datos, conteo, totales y `ROLLUP`, así que los subtotales, el conteo, los totales y el gráfico quedan limitados sin tocarlos uno por uno.
- `IS NULL OR` aplica la regla de `SedeConsulta.visible`: los registros de toda la empresa entran. Con la opción B de la decisión pendiente, la condición sería solo `= ANY(?)`.
- `armar` sigue siendo puro y se prueba en `MotorReportesTest` sin base de datos.

### D4. `EjecucionReportes` resuelve las sedes

`EjecucionReportes.correr` recibe `SedeConsulta` por constructor y pasa `sedes.accesibles().orElse(null)` a `armar`.

- Es el único punto por el que pasan la ejecución, la vista previa y la descarga. Un llamador futuro también queda filtrado.
- La resolución corre dentro de la transacción de solo lectura, antes de abrir el `statement_timeout`.
- *Alternativa descartada:* resolver en `ReportesServicio`. Habría que repetirlo en `ejecutar`, `vistaPrevia` y `paraExportar`, y un llamador nuevo de `EjecucionReportes` podría olvidarlo.
- *Alternativa descartada:* un filtro de seguridad a nivel de fila (RLS) en PostgreSQL. Es más robusto, pero obliga a pasar el usuario a la sesión de base de datos en todo el sistema. Es un cambio de arquitectura fuera de este issue.

### D5. Filtro por una sede ajena: vacío, no 403

Un filtro sobre el campo `sede`, guardado o adicional, se suma al límite. Si nombra una sede ajena, el resultado sale vacío con 200. Razones:

- En el resto del sistema, el 403 `SEDE_NO_PERMITIDA` responde al **parámetro** `sedeId`. Los reportes no tienen ese parámetro, y `sede` es un texto de la fuente.
- El texto admite `CONTIENE`, `EMPIEZA`, `DISTINTO`, `VACIO`… y no se puede traducir con seguridad a ids de sede.
- Para responder 403 habría que resolver nombres contra la tabla de sedes, y la respuesta confirmaría que existe una sede con ese nombre.
- Los reportes son de la empresa: uno guardado por el dueño con "sede = CENTRO" no debe fallar para un encargado de NORTE. Solo le muestra su parte, que es vacía.

### D6. Fuentes y filas sin sede

Se implementa la recomendación (opción A) como **supuesto**, a confirmar por el dueño:

- las filas con `sede_id` nulo se muestran a quien pueda usar la fuente;
- una fuente futura con `columnaSede() == null` no se filtra.

Si el dueño elige B, cambian D3 (sin `IS NULL OR`), D2 (una fuente de toda la empresa exige acceso total en `CatalogoFuentes.usable`), el requisito "Registros de toda la empresa en las fuentes" y las tareas 1.2, 3.1 y 3.2.

### D7. Anulación de una venta de otra sede: 403 (issue #9)

`VentasServicio.anular` llama a `sedes.resolverParaEscribir(v.getSedeId())` justo después de `ventas.bloquear(id)`, antes de cualquier efecto, igual que `DevolucionesServicio.devolver`.
- Es una escritura sobre un registro de una sede, así que aplica "Sede de una operación": 403 `SEDE_NO_PERMITIDA`. Con la sede inactiva responde 409 `SEDE_INACTIVA`, también como la devolución.
- Va dentro de la transacción y antes de revertir stock, cobros, caja o finanzas, así que un rechazo no deja nada a medias.
- No responde 404: quien anula llegó a la venta desde un listado o una búsqueda que ya filtra por sede. Para el caso raro de un id conocido de otra sede, revelar que la venta existe es un costo bajo, y el 403 es coherente con la devolución.

### D8. Detalle por id de otra sede: 404 (issue #9)

`VentasServicio.consultar` y `ReportesDiariosServicio.consultar` cargan el registro y, si `sedes.tieneAcceso(sedeId)` es falso, responden el mismo 404 "no encontrada" que para un id inexistente.
- Es la regla del detalle de un almacén y del kárdex en `filtrar-almacenes-por-sede`: una lectura por id no confirma que exista algo de otra sede.
- Un reporte diario o una venta sin sede no existen hoy. Si aparecieran, se verían, por la regla de registros de toda la empresa.

### D9. Uso de promociones sin `sedeId`: solo las sedes del usuario (issue #9)

Sin `sedeId`, `ReportePromocionesServicio.reporte` pasa `sedes.accesibles()` a las dos consultas `resumen`.
- Las consultas cambian de `sede_id = ?` opcional a `(:todas OR sede_id IN :sedes)`.
- Con acceso total, `accesibles()` está vacío, `:todas` es verdadero y el SQL equivale al de hoy.
- Con `sedeId` sigue como hoy: `sedes.resolver(sedeId)` ya exige el acceso y responde 403.

## Decisión del dueño

El dueño eligió la **opción A** el 2026-12-23. Se conserva abajo el análisis.

Hoy ninguna fuente carece de sede. Solo `GASTOS` tiene filas sin sede: los gastos fijos de toda la empresa, como el contador o el software. La decisión define qué ve un usuario limitado en esas filas y en las fuentes futuras sin sede.

**Opción A — documentarlas como de toda la empresa.** Las ve todo usuario que pueda usar la fuente.
- *Pros:*
  - Es la regla de `plataforma/acceso-sedes` ("Los registros de toda la empresa (sin sede) SHALL seguir visibles para quien tenga el permiso de su módulo") y la de `GET /api/v1/gastos-fijos`. El reporte muestra lo mismo que la pantalla.
  - Un encargado de sede ve los gastos comunes que también le tocan.
  - No hace falta tocar el catálogo.
- *Contras:*
  - Un usuario limitado ve montos de toda la empresa, como el sueldo del contador. Ya los ve hoy en la pantalla de gastos fijos.
  - Una fuente futura de datos sensibles sin sede quedaría visible para todos los que tengan su permiso. Lo mitiga D2: declararla de toda la empresa es una decisión explícita, que la prueba de inventario obliga a revisar.

**Opción B — limitarlas a usuarios con acceso total.**
- *Pros:*
  - Es el criterio más restrictivo: un usuario limitado nunca ve nada que no sea de sus sedes.
- *Contras:*
  - Es incoherente con la pantalla de gastos fijos y con el spec de `acceso-sedes`: el mismo gasto se ve en la pantalla y no en el reporte.
  - Para que sea coherente habría que cambiar también `GastosFijosServicio`, y eso amplía el alcance.
  - Una fuente futura sin sede desaparecería del catálogo para los usuarios limitados, aunque sea de datos comunes como el catálogo de productos.

**Recomendación: A** (elegida). Es coherente con el resto del sistema, y D2 ya evita el riesgo de una fuente nueva sin filtrar por olvido.

## Risks / Trade-offs

- **[Definición de la vista desactualizada]** Si la migración copia una versión vieja de la vista, `CREATE OR REPLACE` revierte columnas o cálculos posteriores. → Copiar de la última migración de la tabla (V1_56 para tres vistas de ventas). Las pruebas `FuentesVentasTest`, `FuentesOperacionTest` y `ReportesExtremoAExtremoTest` verifican los montos.
- **[`CREATE OR REPLACE` rechazado]** PostgreSQL rechaza el reemplazo si cambian el nombre, el tipo o el orden de una columna existente. → Solo se agrega `sede_id` al final. Si falla, la migración no corre y la suite lo detecta al arrancar.
- **[Choque de versión de migración]** Otro cambio en curso puede tomar V1_59 o las siguientes. → Confirmar la versión libre al implementar (tarea 2.1).
- **[Devoluciones entre sedes]** Una devolución registrada en "NORTE" de una venta de "CENTRO" aparece en `VENTAS_DEVOLUCIONES` para el usuario de "NORTE", pero su fila `DEVOLUCION` en `VENTAS_LINEAS` es de "CENTRO". → Es coherente con el campo `sede` que muestra cada fuente. Se anota en el README.
- **[Reporte vacío sin aviso]** Un usuario limitado puede pensar que un reporte vacío o parcial es de toda la empresa. → Fuera de alcance (Non-Goals). Se puede agregar después una marca "Sedes: …" en la respuesta y el PDF sin cambiar este spec.
- **[Rendimiento]** La condición agrega un `= ANY(?)` sobre una columna de la vista. → PostgreSQL empuja el predicado a la tabla base, que ya tiene índices por `sede_id` en venta, compra, caja y almacén. Con acceso total no se agrega condición.
- **[Prueba que redefine `rpt_kardex`]** `EjecucionReportesTest` renombra la vista y la recrea con `SELECT r.*`. → `r.*` incluye `sede_id`, así que sigue funcionando.

## Migration Plan

- Despliegue con el jar: Flyway aplica las migraciones nuevas de `db/empresa` a la base de cada empresa, como las demás. No tocan tablas ni datos.
- Para volver atrás, se despliega la versión anterior. La columna extra en las vistas no molesta al código viejo, que solo selecciona columnas declaradas. Si hace falta, una migración posterior puede volver a crear las vistas sin `sede_id`.
