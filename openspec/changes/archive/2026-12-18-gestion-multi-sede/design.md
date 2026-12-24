# Design

## Context

Estado actual (ver proposal.md, Why):

- La tabla `sede` vive en la base de cada empresa (`V1_2__plataforma.sql`): código, nombre, dirección, principal y activo. Su único servicio es `SedesServicio`, que crea, lista y resuelve sedes.
- Los módulos reciben un `sedeId` opcional y llaman a `SedeConsulta.resolver(sedeId)`. Esa llamada devuelve la sede principal cuando no se indica ninguna.
- Ningún módulo valida si el usuario puede operar en la sede.
- Los usuarios y sus membresías están en el esquema `auth` de la base de control. Los roles (`usuario_rol`) están en la base de la empresa. El JWT lleva los permisos y la empresa, no la sede.
- `plataforma` depende de `auth` y de `compartido`; `auth` no depende de `plataforma` (Spring Modulith, `ArquitecturaModulosTest`).
- Ventas, caja, compras, personal y tienda web ya guardan `sede_id`. Cuentas por cobrar, gastos fijos y alquileres lo guardan pero sus listados no filtran por sede.
- Las transferencias (`MovimientosServicio.transferir`) son un movimiento atómico entre dos almacenes cualesquiera.
- El costo promedio es por producto, para toda la empresa. Un ingreso con costo lo recalcula.
- Los precios están en `producto.precio`; las variantes son productos con precio propio.

## Goals / Non-Goals

**Goals:**

- Un único punto de decisión de la sede, usado por todos los módulos sin que cada uno reimplemente el control de acceso.
- Compatibilidad: tras migrar, nadie pierde acceso y las solicitudes sin `sedeId` siguen cayendo en la principal, porque esa es la sede por defecto inicial.
- Traslados que mantengan el invariante "el stock solo cambia por movimientos" y no alteren el costo promedio.

**Non-Goals:**

- Sede en el JWT o una "sede activa" de sesión: la sede viaja en cada solicitud, como hoy.
- Costo promedio por sede.
- Mesa de ayuda por sede.
- Claves foráneas a `sede` en las tablas existentes.

## Decisions

### 1. Asignaciones en la base de la empresa, no en el token

Tabla `usuario_sede (usuario_id, sede_id, por_defecto)`:

- vive en la base de la empresa, en una migración de `plataforma`, junto a `sede`;
- tiene un índice único parcial que permite una sola sede por defecto por usuario.

`SedesServicio` la lee con una caché Caffeine por `empresa|usuario` (expira en 5 minutos). La caché se invalida al cambiar la asignación o desactivar una sede.

- **Alternativa descartada: claim `sedes` en el JWT.** Evitaría una consulta, pero `EmisorTokens` está en `auth`, que no puede leer `sede` sin depender de `plataforma`. Además, un cambio de asignación tardaría hasta la renovación del token.
- **Ventaja de la consulta con caché:** es barata y el cambio rige casi al instante.

### 2. `SedeConsulta` decide con el usuario actual

`resolver(sedeId)` cambia de semántica:

| Caso | Resultado |
|---|---|
| Sin usuario (proceso programado, tienda pública) | Igual que hoy |
| Con usuario y sin `sedeId` | Sede por defecto del usuario |
| Con usuario y `sedeId` sin acceso | 403 `SEDE_NO_PERMITIDA` |
| Sede inactiva en una operación de escritura | 409 `SEDE_INACTIVA` |

Se agregan dos métodos:

- **`accesibles()`:** devuelve un `Optional<Set<UUID>>`, vacío cuando el usuario tiene acceso a todas las sedes. Así los repositorios aplican `sede_id IN (...)` solo cuando hace falta.
- **`paraConsulta(sedeId)`:** valida un filtro y devuelve el conjunto a usar.

El acceso a todas se decide por el permiso `CONFIGURACION:TODAS_LAS_SEDES`, que ya viaja en el JWT, o por un token de soporte (`UsuarioActual.accesoSoporte()`).

Hoy `resolver` se usa tanto para escribir como para leer. Para no tocar cada llamada con una bandera, se agrega `resolverParaEscribir(sedeId)`. Esa variante exige además que la sede esté activa, y se cambian a ella las llamadas de las operaciones que registran datos.

- **Alternativa descartada: un filtro HTTP que valide `sedeId`.** El parámetro llega por cuerpo, ruta o query según el módulo, y las reglas (sede por defecto, consultas) solo las conoce el servicio.

### 3. Asignación al unirse un usuario

`auth` publica un evento `MiembroIncorporado(empresaId, usuarioId)` al invitar o agregar un usuario. `plataforma` lo escucha y crea la asignación a la sede principal. Usa `@ApplicationModuleListener`, en su propia transacción y dentro del contexto de la empresa. El resultado es idempotente: si ya existe una asignación, no hace nada.

`GET|PUT /api/v1/usuarios/{usuarioId}/sedes` se publican desde `plataforma`. La ruta `/usuarios` ya existe en `auth`, pero la subruta `/sedes` no choca con ella. Antes de guardar se valida que el usuario sea miembro de la empresa, con `CuentasApi`.

### 4. Migración de los usuarios existentes

La migración de la base de la empresa inserta en `usuario_sede` el producto de `SELECT DISTINCT usuario_id FROM usuario_rol` por las sedes activas, marcando la principal como sede por defecto. Todos los miembros tienen al menos un rol, así que ninguno queda fuera.

El permiso `CONFIGURACION:TODAS_LAS_SEDES` se agrega en la migración de control al catálogo de permisos y al rol de sistema Administrador. El mismo patrón se usó para `CONFIGURACION:EXPORTAR_DATOS`.

### 5. Traslados sin almacén virtual

El tránsito no es un almacén: es la suma de las líneas de traslados `EN_TRANSITO` (`traslado_linea.cantidad_enviada`).

| Paso | Movimiento |
|---|---|
| Despacho | Salida del almacén de origen, motivo `TRASLADO_ENVIO` |
| Recepción | Ingreso al almacén de destino, motivo `TRASLADO_RECEPCION`, por la cantidad recibida |
| Anulación | Ingreso de vuelta al almacén de origen, motivo `TRASLADO_ANULACION` |
| Diferencia | No crea movimiento: ya salió en el despacho y no llega a ningún almacén. Queda en `traslado_linea` con su motivo y costo |

Los ingresos de traslado usan el costo promedio guardado en la línea al despachar y **no recalculan** el costo promedio. Se agrega a `MotorInventario` un ingreso sin recálculo, reservado a estos motivos.

- **Alternativa descartada: almacén técnico de tránsito.** Habría que excluirlo de cada consulta de stock, de las vistas `rpt_*`, de la tienda web y de la disponibilidad. Un olvido mostraría stock inexistente.
- **Costo de la alternativa elegida:** el "stock total de la empresa" debe sumar el tránsito explícitamente, pero solo en la disponibilidad y en el comparativo.

**Numeración:** usa la tabla de correlativos por sede del inventario, con la clave `TRASLADO:<sede>` y el mismo patrón de ventas y compras.

**Bloqueo:** el despacho, la recepción y la anulación toman `FOR UPDATE` sobre el traslado, para que dos usuarios no reciban el mismo traslado dos veces.

**Transferencia directa:** `transferir` compara las sedes de los dos almacenes y responde 409 `TRASLADO_REQUERIDO` si son distintas.

### 6. Precio de sede

Tabla `precio_sede (producto_id, sede_id, precio)` en el módulo de precios, con llave `(producto_id, sede_id)`. El historial de precios (`precio_historial`) recibe una columna `sede_id`, vacía para el precio base.

Se expone `PreciosConsulta.precioEn(productoId, sedeId)` en `compartido`. Responde `precio_sede` si existe y, si no, el precio base. Sin el módulo PRECIOS no hay precios de sede.

Lo consumen:
- el precio propuesto de una venta y el motor de promociones (`CalculoServicio` y ventas);
- la tienda web, con la sede de su opción de entrega;
- la rentabilidad y los márgenes por sede.

Los cambios programados y los lotes llevan un `sede_id` opcional en su tabla.

- **Alternativa descartada: listas de precios con nombre, asignables a sedes.** Son más flexibles, pero el pedido es un precio opcional por sede, y una lista agrega una pantalla y reglas de prioridad que nadie pidió.

### 7. Avisos con sede

`FuenteVencimientos.Vencimiento` gana `sedeId`, nulo si el origen es de toda la empresa. La tabla `aviso` gana la columna `sede_id`.

`AvisosServicio.visibles` filtra con la misma regla: sedes del usuario, y avisos sin sede solo para quien tiene acceso a todas. Los resúmenes ya pasan por `visibles`.

Las fuentes con sede la informan: cuentas por cobrar, cuentas por pagar, gastos fijos y alquileres con sede, y préstamos. Los tickets de atención y los tributos van sin sede. La regla de "sin sede, solo con acceso a todas" no se aplica a los tickets: siguen solo los permisos de la mesa de ayuda, que es de toda la empresa.

### 8. Comparativo

`GET /api/v1/sedes/comparativo` vive en `ventas`, que ya es dueño de VENTAS:REPORTE. Arma cada indicador con un puerto de `compartido` que implementa cada módulo:
- `CajaResumen.diferencias`;
- `InventarioResumen.valorStock` y `traslados`.

Si el módulo no está activo, ese puerto no se consulta y el indicador sale como "no disponible". Cada consulta agrega con `GROUP BY sede_id` sobre las sedes accesibles. No se usan las vistas `rpt_*`, porque en ellas la sede es texto y el comparativo agrupa por id.

### 9. Desactivación de una sede

`SedesServicio` reúne los motivos que impiden desactivar con puertos de `compartido`:
- `CajaConsulta.sesionesAbiertas(sede)`;
- `InventarioConsulta.stockEnSede(sede)` y `trasladosPendientes(sede)`.

Si hay motivos, responde 409 con la lista. Si no, desactiva la sede y publica `SedeDesactivada`. Con ese evento, `almacenes` desactiva los almacenes de la sede, `tiendaweb` desactiva su recojo y sus zonas, y `plataforma` reasigna a los usuarios.

## Risks / Trade-offs

- [Un módulo que liste por sede sin usar `accesibles()`] → Pruebas de integración por módulo con un usuario de una sola sede. Además, `rg "resolver\("` en las tareas, para revisar cada llamada.
- [Caché de asignaciones vieja hasta 5 minutos en otra instancia] → Con una sola instancia la invalidación es inmediata. Si se escala, se pasa a invalidar por evento.
- [Cambio de comportamiento: sin `sedeId` ya no siempre es la principal] → Tras la migración la sede por defecto es la principal, así que el cambio solo se nota cuando el administrador asigna otra sede. Se documenta en el README.
- [Transferencias entre sedes que hoy funcionan pasarán a 409] → Se documenta en el README. La prueba de movimientos cubre el nuevo error.
- [Costo de la diferencia en traslados] → Se usa el costo promedio del despacho, guardado en la línea. Si el costo cambia antes de recibir, no se recalcula.
- [Consultas con `IN (...)` largos] → Las empresas tienen pocas sedes (límite del plan de 2 a 5).

## Migration Plan

1. Migración de control con los permisos nuevos y su asignación al rol Administrador de cada empresa (por la sincronización de módulos ya existente).
2. Migración de empresa:
   - `sede.telefono`;
   - `usuario_sede` con la carga inicial desde `usuario_rol`;
   - `precio_sede`, `precio_historial.sede_id` y `sede_id` en programación y lotes;
   - `traslado`, `traslado_linea` y `solicitud_traslado`;
   - `aviso.sede_id`.
3. Despliegue normal: `MigradorEmpresas` migra todas las empresas al arrancar.
4. Reversión: las tablas nuevas pueden quedar. Volver a la versión anterior del código ignora `usuario_sede` y los precios de sede. Los traslados `EN_TRANSITO` deben recibirse o anularse antes de revertir, porque el código anterior no los conoce. Así lo indicará el README.

## Open Questions

- Texto exacto de los motivos de diferencia de traslado mostrados al usuario. Puede afinarse con la interfaz sin cambiar el contrato.
