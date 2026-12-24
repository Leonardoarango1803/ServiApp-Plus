# Tasks

## 1. Migraciones y acceso por sede

- [x] 1.1 Escribir la migración de control `V1_20`: los permisos `CONFIGURACION:TODAS_LAS_SEDES`, `INVENTARIO:TRASLADAR` e `INVENTARIO:RECIBIR`, con TODAS_LAS_SEDES en el rol Administrador. Verificar que una empresa nueva y una existente (tras sincronizar módulos) dan ese permiso a su Administrador.
- [x] 1.2 Escribir la migración de empresa `V1_49`:
  - `sede.telefono`;
  - `usuario_sede`, con índice único parcial de la sede por defecto;
  - carga inicial desde `usuario_rol` a todas las sedes activas, con la principal por defecto.

  Agregar un `EsquemaAnterior` y verificar con una prueba de migración que una base con dos sedes y tres usuarios queda con todas las asignaciones.
- [x] 1.3 Implementar en `SedesServicio` y `SedeConsulta`:
  - las asignaciones con caché;
  - `resolver` con sede por defecto y 403 `SEDE_NO_PERMITIDA`;
  - `resolverParaEscribir` con 409 `SEDE_INACTIVA`;
  - `accesibles()` y `paraConsulta(sedeId)`;
  - el acceso total por permiso o por soporte.

  Verificar con pruebas al usuario de una sede, al supervisor de dos, al administrador, al soporte y a un proceso sin usuario.
- [x] 1.4 Implementar `GET|PUT /api/v1/usuarios/{usuarioId}/sedes`, que valida la membresía (`CuentasApi`), la sede por defecto incluida y las sedes activas (400). Implementar también `GET /api/v1/sedes` con las sedes del usuario y `?todas=true` para CONFIGURACION:SEDES. Verificar con pruebas cada caso del spec acceso-sedes.
- [x] 1.5 Publicar `MiembroIncorporado` desde `auth` al invitar o agregar un usuario y asignarlo a la sede principal en `plataforma`, de forma idempotente. Verificar con una prueba que un usuario invitado opera en la principal y recibe 403 en otra sede, y con `ArquitecturaModulosTest`.
- [x] 1.6 Documentar en `backend/README.md` el acceso por sede, la sede por defecto, TODAS_LAS_SEDES y el cambio de comportamiento sin `sedeId`.

## 2. Administración de sedes

- [x] 2.1 Implementar `PUT /api/v1/sedes/{sedeId}` (nombre, dirección, teléfono; el código no cambia) y el cambio de sede principal en una sola transacción (409 `SEDE_INACTIVA`). Verificar con pruebas la edición, la nueva principal y el intento con una sede inactiva.
- [x] 2.2 Agregar los puertos `CajaConsulta.sesionesAbiertas`, `InventarioConsulta.stockEnSede` e `InventarioConsulta.trasladosPendientes`. Implementar `PATCH /api/v1/sedes/{sedeId}/estado` con 409 `SEDE_CON_PENDIENTES` y sus motivos (PRINCIPAL, CAJA_ABIERTA, STOCK, TRASLADOS). Verificar con pruebas cada motivo y una desactivación limpia.
- [x] 2.3 Publicar `SedeDesactivada` y atenderlo en tres módulos:
  - `almacenes` desactiva sus almacenes;
  - `tiendaweb` desactiva el recojo y las zonas de la sede;
  - `plataforma` quita la sede a sus usuarios y les da otra sede por defecto o la principal.

  Verificar con una prueba de punta a punta del cierre de un local.
- [x] 2.4 Implementar la reactivación con el límite SEDES del plan (422 `LIMITE_PLAN`), con los almacenes inactivos y sin usuarios asignados. Verificar con pruebas el cupo disponible y el agotado.

## 3. Sede en las operaciones y las consultas de los módulos

- [x] 3.1 Revisar cada llamada a `resolver(` (`rg "resolver\("`) y pasar a `resolverParaEscribir` las de escritura en ventas, caja, fondo, compras, pedidos, recepciones, personal, asistencia, planilla, cuentas de dinero, préstamos, gastos fijos, alquileres y parámetros. Verificar con una prueba por módulo que una sede inactiva da 409 y una sede ajena da 403.
- [x] 3.2 Limitar a `accesibles()` los listados que ya filtran por sede (ventas, caja, compras, recepciones, personal, asistencia, planilla, pedidos web). Verificar con pruebas que un usuario de una sede no ve datos de otra sin filtrar.
- [x] 3.3 Agregar `sedeId` y el límite de sedes a las consultas que hoy no lo tienen:
  - reportes diarios de ventas;
  - cuentas por cobrar;
  - gastos fijos, sus vencimientos y su resumen;
  - alquileres;
  - cuentas de dinero (las de toda la empresa siguen visibles);
  - rentabilidad.

  Verificar con pruebas por consulta, incluida la cuenta bancaria de toda la empresa.
- [x] 3.4 Validar en `almacenes` la sede activa al crear, reactivar o mover un almacén, y rechazar el cambio de sede de un almacén con stock. Hacer que el stock bajo mínimo acepte `sedeId` y se limite a las sedes del usuario. Verificar con pruebas los escenarios del delta de almacenes-ubicaciones.
- [x] 3.5 Actualizar el README con las consultas que ahora filtran por sede.

## 4. Traslados entre sedes

- [x] 4.1 Escribir la migración de empresa `V1_50`: `traslado`, `traslado_linea` (cantidades, costo, motivo de diferencia) y `solicitud_traslado` con sus líneas, con índices por sede de origen, destino y estado. Verificar con las pruebas de migración.
- [x] 4.2 Agregar a `MotorInventario` el ingreso sin recálculo de costo para los motivos de traslado. Rechazar con 409 `TRASLADO_REQUERIDO` las transferencias entre almacenes de sedes distintas. Verificar con pruebas que el costo promedio no cambia y que la transferencia entre sedes falla.
- [x] 4.3 Implementar el despacho con su numeración por sede, el stock suficiente (409 `STOCK_INSUFICIENTE`), la misma sede (400) y el acceso a la sede de origen. Verificar con pruebas los escenarios de despacho.
- [x] 4.4 Implementar la recepción con `FOR UPDATE`: almacén de destino, no superar lo despachado, diferencias con motivo y costo, y estados RECIBIDO y RECIBIDO_CON_DIFERENCIAS. Implementar también la anulación (409 si ya se recibió). Verificar con pruebas la recepción completa, con daños, sin motivo, la doble recepción simultánea y la anulación.
- [x] 4.5 Mostrar en la disponibilidad el stock en tránsito con su destino. Excluir el tránsito del stock de los almacenes y de la tienda web, y mostrar los movimientos de traslado en el kárdex. Verificar con pruebas la consulta en tránsito y el kárdex de origen y destino.
- [x] 4.6 Implementar las solicitudes (pedir, atender con traslado, rechazar, cancelar), la consulta de traslados y solicitudes por las sedes del usuario y la pérdida de traslados por fecha y sede. Verificar con pruebas los escenarios de solicitudes y de consulta, y el módulo INVENTARIO inactivo.
- [x] 4.7 Documentar los traslados en el README, incluida la indicación de recibir o anular los traslados en tránsito antes de revertir una versión.

## 5. Precio por sede

- [x] 5.1 Escribir la migración de empresa `V1_51`: `precio_sede`, `sede_id` en el historial de precios y en los cambios programados y en lote. Verificar con las pruebas de migración.
- [x] 5.2 Implementar fijar, cambiar y quitar el precio de sede en `/api/v1/productos/{productoId}/precios-sede`, con historial filtrable por sede y permisos PRECIOS:VER y PRECIOS:CAMBIAR. Verificar con pruebas los escenarios de precio y de historial.
- [x] 5.3 Aplicar la sede opcional a los cambios programados y a los lotes, partiendo del precio vigente en la sede. Verificar con una prueba de lote +10 % en una sede que no toca el precio base.
- [x] 5.4 Exponer `PreciosConsulta.precioEn` y usarlo en cinco lugares:
  - el precio propuesto de la venta;
  - el cálculo de promociones;
  - la tienda web, según la sede de la opción de entrega;
  - los márgenes por sede;
  - la rentabilidad.

  Verificar con pruebas la promoción sobre precio de sede, el recojo en una sede de la tienda web y el pedido que conserva su precio.
- [x] 5.5 Documentar el precio por sede en el README.

## 6. Avisos por sede

- [x] 6.1 Agregar `sedeId` a `FuenteVencimientos.Vencimiento` y `aviso.sede_id` (migración de empresa `V1_52`). Hacer que lo informen las fuentes de cuentas por cobrar, cuentas por pagar, gastos fijos, alquileres y préstamos. Verificar con pruebas de cada fuente.
- [x] 6.2 Filtrar `AvisosServicio.visibles` por las sedes del usuario, con los avisos sin sede solo para quien tiene acceso a todas, y aplicarlo a la bandeja, los totales y los resúmenes. Verificar con pruebas los escenarios del delta de notificaciones y que `ResumenesTest` sigue pasando.

## 7. Comparativo de sedes

- [x] 7.1 Agregar los puertos `CajaResumen.diferencias`, `InventarioResumen.valorStock` e `InventarioResumen.traslados`. Implementar `GET /api/v1/sedes/comparativo` en `ventas`: rango de hasta 366 días, fila por sede y total, `sedeId` repetido, indicadores no disponibles sin su módulo y sedes inactivas con movimiento. Verificar con pruebas los escenarios de comparativo-sedes.
- [x] 7.2 Documentar el comparativo en el README.

## 8. Integración

- [x] 8.1 Escribir una prueba de punta a punta con dos locales:
  - la cajera de una sede vende sin indicar sede;
  - el supervisor no ve la otra sede;
  - la sede central despacha un traslado y la sucursal lo recibe con daños;
  - el precio de la sucursal se aplica en la venta;
  - el aviso de cobro aparece solo en la sede correcta;
  - el dueño ve el comparativo.

  Verificar que pasa.
- [x] 8.2 Correr la suite completa (`mvn -o test` desde `backend`), incluida la cobertura OpenAPI de `ExtremoAExtremoTest` con las rutas nuevas y `ArquitecturaModulosTest`, y verificar BUILD SUCCESS.

## Workflow follow-up

- Archivar el cambio cuando el usuario lo apruebe.
