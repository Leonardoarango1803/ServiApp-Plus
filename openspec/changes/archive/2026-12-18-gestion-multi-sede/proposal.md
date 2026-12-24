## Why

Hasta ahora, en el sistema, la sede solo sirve para agrupar parámetros, almacenes, cajas y la numeración de algunos documentos. Una empresa con varios locales no puede administrar bien sus sedes, por estos motivos:

- **Acceso sin límites por sede.** Cualquier usuario opera en cualquier sede. Si omite la sede, el sistema usa la principal sin avisar, así que la venta de un cajero de otra sede queda registrada en la principal.
- **Precio único.** El precio es el mismo para toda la empresa.
- **Traslados sin seguimiento.** Llevar mercadería de una sede a otra descuenta y suma el stock en un solo instante, sin envío, tránsito ni confirmación de recepción.
- **Avisos sin sede.** Los avisos no distinguen sedes.
- **Sin comparación.** No hay forma de comparar el desempeño de las sedes.

La hoja de ruta lo recogió como "gestión multi-sede completa". Ahora que los módulos de operación ya existen, conviene hacerlo antes de la auditoría y la observabilidad, que necesitarán saber en qué sede ocurrió cada acción.

## What Changes

- **Administración de sedes.** Se podrán editar los datos de una sede, cambiar cuál es la principal y desactivarla o reactivarla. La desactivación solo procede si la sede no tiene caja abierta, traslados pendientes ni stock en sus almacenes. Hoy solo se pueden crear y listar sedes.
- **Acceso por sede:**
  - Cada usuario de la empresa tiene sedes asignadas y una sede por defecto.
  - Solo puede operar y consultar datos de sus sedes. El permiso `CONFIGURACION:TODAS_LAS_SEDES` da acceso a todas.
  - Cuando una operación no indica sede, se usa la sede por defecto del usuario, no la principal. **BREAKING**
  - Indicar una sede sin acceso se rechaza con 403 `SEDE_NO_PERMITIDA`.
  - Las consultas que hoy no filtran por sede aceptarán `sedeId` y devolverán solo datos de las sedes del usuario: reportes diarios, cuentas por cobrar, gastos fijos, alquileres, cuentas de dinero y stock bajo mínimo.
- **Usuarios ya existentes.** Al migrar, cada usuario de una empresa queda asignado a todas sus sedes activas, con la principal por defecto. Un usuario nuevo queda asignado a la sede principal hasta que el administrador cambie su asignación.
- **Precio por sede.** Opcional: si la sede no lo fija, rige el precio de la empresa. Tiene historial y se puede programar y cambiar en lote para una sede. Lo usan las ventas, las promociones, la tienda web (según la sede de su opción de entrega) y la rentabilidad.
- **Traslados entre sedes:**
  - La sede de origen despacha y el stock queda "en tránsito".
  - La sede de destino confirma lo recibido y la diferencia queda registrada con su motivo.
  - Una sede puede solicitar mercadería a otra.
  - Una transferencia directa entre almacenes de sedes distintas se rechaza con 409 `TRASLADO_REQUERIDO`. **BREAKING**
- **Avisos por sede.** Cada usuario ve los avisos de sus sedes. Los avisos de toda la empresa (sin sede) los ve quien tiene acceso a todas las sedes. La mesa de ayuda sigue siendo de toda la empresa.
- **Comparativo de sedes.** Para un rango de fechas, muestra por sede ventas, ticket promedio, margen bruto, diferencias de caja, valor del stock y traslados.

## Capabilities

### New Capabilities

- `plataforma/sedes`: administración de las sedes de una empresa (crear, editar, cambiar la principal, desactivar y reactivar con sus validaciones) y límite del plan.
- `plataforma/acceso-sedes`: asignación de usuarios a sedes, sede por defecto, acceso a todas las sedes, resolución de la sede de cada operación y filtrado de las consultas por las sedes del usuario.
- `tienda/traslados-sedes`: solicitudes, despacho, tránsito, recepción, diferencias y anulación de traslados de mercadería entre sedes.
- `tienda/comparativo-sedes`: comparativo de indicadores por sede en un rango de fechas.

### Modified Capabilities

- `tienda/precios`: precio propio opcional por sede, con historial, programación y lotes por sede; es el precio que usan las operaciones de esa sede.
- `tienda/movimientos-inventario`: las transferencias directas quedan limitadas a almacenes de la misma sede; entre sedes se usa un traslado.
- `tienda/almacenes-ubicaciones`: la alerta de stock mínimo se calcula por sede y no se crean almacenes en una sede inactiva.
- `tienda/notificaciones`: la visibilidad de los avisos depende también de las sedes del usuario.

## Impact

- **Base de cada empresa** (migraciones nuevas en `db/empresa`):
  - tablas `usuario_sede`, `precio_sede` con su historial, `traslado`, `traslado_linea` y `solicitud_traslado`;
  - columna `sede_id` en los avisos;
  - asignación inicial de usuarios a partir de `usuario_rol`.
- **Base de control:** el permiso `CONFIGURACION:TODAS_LAS_SEDES`, que el rol Administrador recibe por defecto, y los permisos `INVENTARIO:TRASLADAR` e `INVENTARIO:RECIBIR`.
- **Código:**
  - `SedesServicio`/`SedeConsulta`: la resolución de la sede pasa a considerar al usuario. Todos los módulos que llaman a `resolver(sedeId)` heredan el cambio.
  - Se agrega una consulta de las sedes accesibles para filtrar listados.
  - Ajustes en ventas, caja, compras, personal, finanzas, precios, inventario, tienda web, rentabilidad y notificaciones.
- **API:**
  - nuevos `PUT /api/v1/sedes/{sedeId}`, `PATCH /api/v1/sedes/{sedeId}/estado`, `GET|PUT /api/v1/usuarios/{usuarioId}/sedes`, `/api/v1/traslados`, `/api/v1/solicitudes-traslado`, `GET /api/v1/sedes/comparativo` y `/api/v1/productos/{productoId}/precios-sede`;
  - `GET /api/v1/sedes` pasa a devolver solo las sedes del usuario, salvo `?todas=true` para administradores;
  - parámetro `sedeId` en las consultas que no lo tenían.
- **Compatibilidad:**
  - Clientes que omitían `sedeId` esperando la sede principal pasan a usar la sede por defecto del usuario, que tras la migración es la principal.
  - Las transferencias directas entre sedes dejan de aceptarse.
- **Fuera de alcance:**
  - numeración de pedidos web por sede (se mantiene el correlativo único de la tienda);
  - mesa de ayuda por sede;
  - claves foráneas a `sede` en tablas existentes (las sedes no se borran, solo se desactivan);
  - selección automática de la sede más cercana en la tienda web.
